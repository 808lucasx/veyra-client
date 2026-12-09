//! PolyPlus-compatible cosmetics API, mounted at `/plus`.
//!
//! Veyra's in-game cosmetics are a fork of PolyPlus (GPL-3.0). Its client talks to this module
//! with the same requests and websocket packets it sends to Polyfrost's backend, restricted to
//! cosmetics and emotes. The catalog and its files are mirrored onto the server by
//! `deploy/veyra-import-plus.py` (Polyfrost allowed a friends-only client to use them), live in
//! the data dir only, and are served to signed-in players only. Every signed-in player owns
//! every cosmetic and emote.

use std::collections::{BTreeMap, HashMap, HashSet};
use std::path::{Component, Path, PathBuf};
use std::sync::Mutex;
use std::time::Duration;

use axum::Json;
use axum::Router;
use axum::body::Body;
use axum::extract::ws::{Message, WebSocket, WebSocketUpgrade};
use axum::extract::{Path as AxPath, Query, State as AxState};
use axum::http::{StatusCode, header};
use axum::response::{IntoResponse, Response};
use axum::routing::{get, post};
use serde::Deserialize;
use serde_json::{Value, json};
use tokio::sync::mpsc;

use crate::State;
use crate::auth::{self, AuthUser};
use crate::error::{ApiError, ApiResult};

const MAX_PLAYERS_PER_REQUEST: usize = 512;
const MAX_SUBSCRIPTIONS: usize = 4096;
const OUTBOX: usize = 512;
const EMOTE_TTL_MS: i64 = 10 * 60 * 1000;
const IDLE_TIMEOUT: Duration = Duration::from_secs(90);

/// Routes that go through the per-IP rate limiter.
pub fn limited() -> Router<State> {
    Router::new()
        .route("/plus/account/login", post(login))
        .route("/plus/account/refresh", post(refresh))
        .route("/plus/account/status", get(status).put(status))
        .route("/plus/cosmetics", get(catalog))
        .route("/plus/cosmetics/definitions", get(definitions))
        .route("/plus/cosmetics/player", get(player).put(set_player))
}

/// Asset downloads (a wardrobe opens hundreds of covers) and the long-lived websocket.
pub fn unlimited() -> Router<State> {
    Router::new()
        .route("/plus/files/{*path}", get(file))
        .route("/plus/websocket", get(websocket))
}

// ---------------------------------------------------------------------------------------------
// Catalog

struct Variant {
    slots: Vec<String>,
    emote: Option<Value>,
}

#[derive(Default)]
pub struct Catalog {
    raw: Vec<u8>,
    groups: Vec<Value>,
    variants: HashMap<i64, Variant>,
    emotes: Vec<Value>,
    files: PathBuf,
}

impl Catalog {
    pub fn load(data_dir: &Path) -> anyhow::Result<Self> {
        let root = data_dir.join("plus");
        let files = root.join("files");
        let raw = match std::fs::read(root.join("cosmetics.json")) {
            Ok(raw) => raw,
            Err(err) if err.kind() == std::io::ErrorKind::NotFound => {
                tracing::warn!("no PolyPlus catalog imported yet (run veyra-import-plus.py)");
                return Ok(Self { raw: br#"{"cosmetics":[]}"#.to_vec(), files, ..Self::default() });
            }
            Err(err) => return Err(err.into()),
        };
        let doc: Value = serde_json::from_slice(&raw)?;
        let groups = doc["cosmetics"].as_array().cloned().unwrap_or_default();
        let mut variants = HashMap::new();
        let mut emotes = Vec::new();
        for group in &groups {
            let is_emote = group["type"] == "emote";
            let grouped = group["grouped"].as_bool().unwrap_or(false);
            let group_slots = strings(&group["allowed_slots"]);
            for v in group["variants"].as_array().into_iter().flatten() {
                let Some(id) = v["id"].as_i64() else { continue };
                let own = strings(&v["allowed_slots"]);
                let emote = is_emote.then(|| {
                    let name = if grouped { &v["name"] } else { &group["name"] };
                    json!({ "id": id, "name": name, "url": v["url"], "hash": v["hash"] })
                });
                if let Some(def) = &emote {
                    emotes.push(def.clone());
                }
                let slots = if own.is_empty() { group_slots.clone() } else { own };
                variants.insert(id, Variant { slots, emote });
            }
        }
        Ok(Self { raw, groups, variants, emotes, files })
    }

    pub fn len(&self) -> usize {
        self.variants.len()
    }

    fn wearable(&self, slot: &str, id: i64) -> bool {
        self.variants.get(&id).is_some_and(|v| v.emote.is_none() && v.slots.iter().any(|s| s == slot))
    }

    fn emote(&self, id: i64) -> Option<&Value> {
        self.variants.get(&id).and_then(|v| v.emote.as_ref())
    }

    fn cosmetic_groups(&self) -> impl Iterator<Item = &Value> {
        self.groups.iter().filter(|g| g["type"] != "emote")
    }
}

fn strings(v: &Value) -> Vec<String> {
    v.as_array().into_iter().flatten().filter_map(|s| s.as_str().map(str::to_owned)).collect()
}

// ---------------------------------------------------------------------------------------------
// HTTP

#[derive(Deserialize)]
struct LoginQuery {
    server_id: String,
    username: String,
}

/// PolyPlus sign-in: the client joined a server id it chose at Mojang; we check `hasJoined`.
async fn login(AxState(state): AxState<State>, Query(q): Query<LoginQuery>) -> ApiResult<Json<Value>> {
    auth::check_username(&q.username)?;
    let id_ok = (8..=64).contains(&q.server_id.len())
        && q.server_id.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'-');
    if !id_ok {
        return Err(ApiError::BadRequest("invalid server id"));
    }
    state.challenges.claim_once(&q.server_id)?;
    let (uuid, name) = auth::has_joined(&state, &q.username, &q.server_id).await?;
    let (token, _) = auth::new_session(&state, &uuid, &name).await?;
    tracing::info!(%name, "plus sign-in");
    Ok(Json(json!({ "token": token })))
}

/// Veyra sessions already last 30 days, so a refresh hands back the same, still valid token.
async fn refresh(_user: AuthUser, headers: axum::http::HeaderMap) -> ApiResult<Json<Value>> {
    let token = headers
        .get(header::AUTHORIZATION)
        .and_then(|v| v.to_str().ok())
        .and_then(|v| v.strip_prefix("Bearer "))
        .ok_or(ApiError::Unauthorized)?;
    Ok(Json(json!({ "token": token })))
}

async fn status(_user: AuthUser) -> Json<Value> {
    Json(json!({ "status": "online" }))
}

async fn catalog(AxState(state): AxState<State>, _user: AuthUser) -> Response {
    ([(header::CONTENT_TYPE, "application/json")], state.plus.raw.clone()).into_response()
}

#[derive(Deserialize)]
struct IdsQuery {
    #[serde(default)]
    ids: String,
}

async fn definitions(
    AxState(state): AxState<State>,
    _user: AuthUser,
    Query(q): Query<IdsQuery>,
) -> Json<Value> {
    let wanted: HashSet<i64> = q.ids.split(',').filter_map(|s| s.trim().parse().ok()).take(256).collect();
    let groups: Vec<Value> = state
        .plus
        .groups
        .iter()
        .filter_map(|g| {
            let kept: Vec<Value> = g["variants"]
                .as_array()?
                .iter()
                .filter(|v| v["id"].as_i64().is_some_and(|id| wanted.contains(&id)))
                .cloned()
                .collect();
            if kept.is_empty() {
                return None;
            }
            let mut g = g.clone();
            g["variants"] = Value::Array(kept);
            Some(g)
        })
        .collect();
    Json(json!({ "cosmetics": groups }))
}

#[derive(Deserialize)]
struct PlayerQuery {
    player: Option<String>,
}

async fn player(
    AxState(state): AxState<State>,
    user: AuthUser,
    Query(q): Query<PlayerQuery>,
) -> ApiResult<Json<Value>> {
    let target = match q.player.as_deref() {
        Some(p) => auth::normalize_uuid(p).ok_or(ApiError::BadRequest("invalid player"))?,
        None => user.uuid.clone(),
    };
    let equipped = equipped_of(&state, std::slice::from_ref(&target)).await?.remove(&target).unwrap_or_default();
    if target != user.uuid {
        return Ok(Json(json!({ "cosmetics": [], "emotes": [], "equipped": equipped })));
    }
    let owned: Vec<&Value> = state.plus.cosmetic_groups().collect();
    Ok(Json(json!({
        "cosmetics": owned,
        "emotes": state.plus.emotes,
        "equipped": equipped,
        "particle_color": null,
    })))
}

#[derive(Deserialize)]
struct EquipBody {
    equipped: HashMap<String, Option<i64>>,
}

async fn set_player(
    AxState(state): AxState<State>,
    user: AuthUser,
    Json(body): Json<EquipBody>,
) -> ApiResult<StatusCode> {
    if body.equipped.len() > 32 {
        return Err(ApiError::BadRequest("too many slots"));
    }
    for (slot, id) in &body.equipped {
        if let Some(id) = id {
            if !state.plus.wearable(slot, *id) {
                return Err(ApiError::BadRequest("cosmetic does not fit that slot"));
            }
        } else if slot.len() > 32 {
            return Err(ApiError::BadRequest("invalid slot"));
        }
    }
    for (slot, id) in body.equipped {
        equip(&state, &user.uuid, &slot, id).await?;
    }
    Ok(StatusCode::NO_CONTENT)
}

async fn equip(state: &State, uuid: &str, slot: &str, id: Option<i64>) -> ApiResult<()> {
    match id {
        Some(id) => {
            sqlx::query(
                "INSERT INTO plus_equipped (uuid, slot, cosmetic_id) VALUES (?, ?, ?) \
                 ON CONFLICT (uuid, slot) DO UPDATE SET cosmetic_id = excluded.cosmetic_id",
            )
            .bind(uuid)
            .bind(slot)
            .bind(id)
            .execute(&state.db)
            .await?;
        }
        None => {
            sqlx::query("DELETE FROM plus_equipped WHERE uuid = ? AND slot = ?")
                .bind(uuid)
                .bind(slot)
                .execute(&state.db)
                .await?;
        }
    }
    let player = dashed(uuid);
    state.plus_live.broadcast(
        &player,
        None,
        &json!({ "type": "PlayerCosmeticEquipped", "player": player, "slot": slot, "cosmetic_id": id }),
    );
    Ok(())
}

/// Equipped cosmetics per player (undashed uuid -> slot -> id), only those still in the catalog.
async fn equipped_of(state: &State, uuids: &[String]) -> ApiResult<HashMap<String, BTreeMap<String, i64>>> {
    let rows: Vec<(String, String, i64)> = sqlx::query_as(
        "SELECT uuid, slot, cosmetic_id FROM plus_equipped WHERE uuid IN (SELECT value FROM json_each(?))",
    )
    .bind(serde_json::to_string(uuids)?)
    .fetch_all(&state.db)
    .await?;
    let mut out: HashMap<String, BTreeMap<String, i64>> = HashMap::new();
    for (uuid, slot, id) in rows {
        if state.plus.wearable(&slot, id) {
            out.entry(uuid).or_default().insert(slot, id);
        }
    }
    Ok(out)
}

async fn file(AxState(state): AxState<State>, _user: AuthUser, AxPath(path): AxPath<String>) -> Response {
    let rel = Path::new(&path);
    if path.contains('\\') || !rel.components().all(|c| matches!(c, Component::Normal(_))) {
        return StatusCode::NOT_FOUND.into_response();
    }
    let full = state.plus.files.join(rel);
    let Ok(data) = tokio::fs::read(&full).await else {
        return StatusCode::NOT_FOUND.into_response();
    };
    let kind = match full.extension().and_then(|e| e.to_str()) {
        Some("png") => "image/png",
        Some("json") => "application/json",
        Some("zip") => "application/zip",
        _ => "application/octet-stream",
    };
    (
        [(header::CONTENT_TYPE, kind), (header::CACHE_CONTROL, "private, max-age=86400")],
        Body::from(data),
    )
        .into_response()
}

// ---------------------------------------------------------------------------------------------
// Websocket: subscriptions, equipment changes and live emotes

struct Conn {
    player: String,
    tx: mpsc::Sender<String>,
    subs: HashSet<String>,
}

#[derive(Default)]
struct Inner {
    next: u64,
    conns: HashMap<u64, Conn>,
    /// dashed uuid -> (emote id, start ms)
    emotes: HashMap<String, (i64, i64)>,
}

#[derive(Default)]
pub struct Live(Mutex<Inner>);

impl Live {
    fn lock(&self) -> std::sync::MutexGuard<'_, Inner> {
        self.0.lock().unwrap_or_else(|p| p.into_inner())
    }

    fn broadcast(&self, player: &str, skip: Option<u64>, packet: &Value) {
        let text = packet.to_string();
        let inner = self.lock();
        for (id, conn) in &inner.conns {
            if Some(*id) != skip && (conn.subs.contains(player) || conn.player == player) {
                let _ = conn.tx.try_send(text.clone());
            }
        }
    }

    pub fn prune(&self) {
        let cutoff = now_ms() - EMOTE_TTL_MS;
        self.lock().emotes.retain(|_, (_, start)| *start > cutoff);
    }
}

async fn websocket(AxState(state): AxState<State>, user: AuthUser, ws: WebSocketUpgrade) -> Response {
    ws.on_upgrade(move |socket| session(state, socket, user.uuid))
}

async fn session(state: State, mut socket: WebSocket, uuid: String) {
    let player = dashed(&uuid);
    let (tx, mut rx) = mpsc::channel::<String>(OUTBOX);
    let id = {
        let mut inner = state.plus_live.lock();
        inner.next += 1;
        let id = inner.next;
        inner.conns.insert(id, Conn { player: player.clone(), tx, subs: HashSet::new() });
        id
    };
    loop {
        tokio::select! {
            msg = tokio::time::timeout(IDLE_TIMEOUT, socket.recv()) => {
                let text = match msg {
                    Ok(Some(Ok(Message::Text(text)))) => text,
                    Ok(Some(Ok(Message::Close(_)) | Err(_)) | None) | Err(_) => break,
                    Ok(Some(Ok(_))) => continue,
                };
                let reply = match handle(&state, id, &player, text.as_str()).await {
                    Ok(reply) => reply,
                    Err(message) => Some(json!({ "type": "Error", "error_code": "bad_request", "message": message })),
                };
                if let Some(reply) = reply {
                    if socket.send(Message::Text(reply.to_string().into())).await.is_err() {
                        break;
                    }
                }
            }
            out = rx.recv() => match out {
                Some(text) => if socket.send(Message::Text(text.into())).await.is_err() { break },
                None => break,
            },
        }
    }
    let last = {
        let mut inner = state.plus_live.lock();
        inner.conns.remove(&id);
        let last = !inner.conns.values().any(|c| c.player == player);
        if last {
            inner.emotes.remove(&player);
        }
        last
    };
    if last {
        state.plus_live.broadcast(&player, None, &json!({ "type": "PlayerEmoteStopped", "player": player }));
    }
}

fn players(v: &Value) -> Result<Vec<String>, &'static str> {
    let list = v["players"].as_array().ok_or("players missing")?;
    if list.len() > MAX_PLAYERS_PER_REQUEST {
        return Err("too many players");
    }
    Ok(list.iter().filter_map(|p| p.as_str().and_then(auth::normalize_uuid)).collect())
}

async fn handle(state: &State, conn: u64, player: &str, text: &str) -> Result<Option<Value>, &'static str> {
    let packet: Value = serde_json::from_str(text).map_err(|_| "malformed packet")?;
    let request_id = packet.get("request_id").cloned().unwrap_or(Value::Null);
    match packet["type"].as_str().unwrap_or("") {
        "GetActiveCosmetics" => {
            let uuids = players(&packet)?;
            let equipped = equipped_of(state, &uuids).await.map_err(|_| "database error")?;
            let all: HashMap<String, Vec<i64>> =
                equipped.into_iter().map(|(u, slots)| (dashed(&u), slots.into_values().collect())).collect();
            Ok(Some(json!({ "type": "CosmeticsInfo", "cosmetics": all })))
        }
        "SubscribePlayers" => {
            let uuids = players(&packet)?;
            let equipped = equipped_of(state, &uuids).await.map_err(|_| "database error")?;
            let mut snapshot_equipped = serde_json::Map::new();
            let (mut active, mut starts, mut defs) = (serde_json::Map::new(), serde_json::Map::new(), serde_json::Map::new());
            let mut users = Vec::new();
            {
                let mut inner = state.plus_live.lock();
                let online: HashSet<&String> = inner.conns.values().map(|c| &c.player).collect();
                for u in &uuids {
                    let d = dashed(u);
                    if let Some(slots) = equipped.get(u) {
                        snapshot_equipped.insert(d.clone(), json!(slots));
                    }
                    if online.contains(&d) || equipped.contains_key(u) {
                        users.push(d.clone());
                    }
                    if let Some((emote, start)) = inner.emotes.get(&d) {
                        active.insert(d.clone(), json!(emote));
                        starts.insert(d.clone(), json!(start));
                        if let Some(def) = state.plus.emote(*emote) {
                            defs.insert(emote.to_string(), def.clone());
                        }
                    }
                }
                if let Some(c) = inner.conns.get_mut(&conn) {
                    for u in &uuids {
                        if c.subs.len() >= MAX_SUBSCRIPTIONS {
                            break;
                        }
                        c.subs.insert(dashed(u));
                    }
                }
            }
            Ok(Some(json!({
                "type": "SubscriptionSnapshot",
                "equipped": snapshot_equipped,
                "active_emotes": active,
                "active_emote_starts": starts,
                "emote_definitions": defs,
                "users": users,
                "request_id": request_id,
                "server_time": now_ms(),
            })))
        }
        "UnsubscribePlayers" => {
            let uuids = players(&packet)?;
            if let Some(c) = state.plus_live.lock().conns.get_mut(&conn) {
                for u in uuids {
                    c.subs.remove(&dashed(&u));
                }
            }
            Ok(None)
        }
        "SetEquippedCosmetic" => {
            let slot = packet["slot"].as_str().ok_or("slot missing")?;
            let id = packet["cosmetic_id"].as_i64();
            if id.is_some_and(|id| !state.plus.wearable(slot, id)) || slot.len() > 32 {
                return Err("cosmetic does not fit that slot");
            }
            equip(state, &player.replace('-', ""), slot, id).await.map_err(|_| "database error")?;
            Ok(None)
        }
        "PlayEmote" => {
            let emote = packet["emote_id"].as_i64().ok_or("emote_id missing")?;
            let def = state.plus.emote(emote).ok_or("unknown emote")?.clone();
            let start = now_ms();
            state.plus_live.lock().emotes.insert(player.to_owned(), (emote, start));
            let anchor = packet.get("anchor").cloned().unwrap_or(Value::Null);
            state.plus_live.broadcast(
                player,
                Some(conn),
                &json!({ "type": "PlayerEmoteStarted", "player": player, "emote_id": emote,
                         "start_time": start, "anchor": anchor, "emote": def }),
            );
            Ok((!request_id.is_null()).then(|| {
                json!({ "type": "PlayerEmoteStarted", "player": player, "emote_id": emote,
                        "start_time": start, "anchor": anchor, "request_id": request_id })
            }))
        }
        "StopEmote" => {
            let wanted = packet["emote_id"].as_i64();
            let started = packet["start_time"].as_i64();
            let stopped = {
                let mut inner = state.plus_live.lock();
                let matches = inner.emotes.get(player).is_some_and(|(id, start)| {
                    wanted.is_none_or(|w| w == *id) && started.is_none_or(|s| s == *start)
                });
                matches && inner.emotes.remove(player).is_some()
            };
            if stopped {
                state.plus_live.broadcast(player, Some(conn), &json!({ "type": "PlayerEmoteStopped", "player": player }));
            }
            Ok(None)
        }
        // Social, party, colours, pets and the rest of PolyPlus are not part of Veyra.
        _ => Ok(None),
    }
}

fn dashed(uuid: &str) -> String {
    uuid::Uuid::try_parse(uuid).map(|u| u.hyphenated().to_string()).unwrap_or_else(|_| uuid.to_owned())
}

fn now_ms() -> i64 {
    chrono::Utc::now().timestamp_millis()
}
