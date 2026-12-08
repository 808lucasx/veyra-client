//! Cosmetics catalog and equipment sync.
//!
//! Every cosmetic in the catalog is available to every player: there are no entitlements,
//! purchases or tiers. The only rule enforced is that an equipped id exists and fits its slot.

use std::collections::{BTreeMap, HashMap};
use std::path::Path;

use axum::Json;
use axum::extract::{Path as UrlPath, State as AxState};
use axum::http::header;
use axum::response::IntoResponse;
use serde::{Deserialize, Serialize};

use crate::State;
use crate::auth::{AuthUser, normalize_uuid};
use crate::error::{ApiError, ApiResult};

const MAX_BATCH: usize = 200;

#[derive(Deserialize)]
struct CatalogFile {
    revision: u64,
    cosmetics: Vec<CosmeticDef>,
}

#[derive(Deserialize)]
struct CosmeticDef {
    id: String,
    slot: String,
}

pub struct Catalog {
    /// id -> slot
    slots: HashMap<String, String>,
    /// The catalog served verbatim; clients cache it by `revision`.
    raw: axum::body::Bytes,
}

impl Catalog {
    pub fn load(path: &Path) -> anyhow::Result<Self> {
        let raw = std::fs::read(path)
            .map_err(|e| anyhow::anyhow!("reading {}: {e}", path.display()))?;
        let file: CatalogFile = serde_json::from_slice(&raw)?;
        let mut slots = HashMap::with_capacity(file.cosmetics.len());
        for c in file.cosmetics {
            anyhow::ensure!(valid_key(&c.id) && valid_key(&c.slot), "invalid cosmetic {:?}", c.id);
            anyhow::ensure!(slots.insert(c.id.clone(), c.slot).is_none(), "duplicate id {}", c.id);
        }
        tracing::debug!(revision = file.revision, "catalog parsed");
        Ok(Self { slots, raw: raw.into() })
    }

    pub fn len(&self) -> usize {
        self.slots.len()
    }

    fn fits(&self, slot: &str, id: &str) -> bool {
        self.slots.get(id).is_some_and(|s| s == slot)
    }
}

fn valid_key(s: &str) -> bool {
    (1..=64).contains(&s.len())
        && s.bytes().all(|b| b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'_')
}

pub async fn catalog(AxState(state): AxState<State>) -> impl IntoResponse {
    (
        [
            (header::CONTENT_TYPE, "application/json"),
            (header::CACHE_CONTROL, "public, max-age=300"),
        ],
        state.catalog.raw.clone(),
    )
}

/// slot -> cosmetic id
type Loadout = BTreeMap<String, String>;

async fn load(state: &State, uuids: &[String]) -> ApiResult<HashMap<String, Loadout>> {
    let mut out: HashMap<String, Loadout> = HashMap::with_capacity(uuids.len());
    if uuids.is_empty() {
        return Ok(out);
    }
    let placeholders = vec!["?"; uuids.len()].join(",");
    let sql = format!("SELECT uuid, slot, cosmetic_id FROM equipped WHERE uuid IN ({placeholders})");
    let mut query = sqlx::query_as::<_, (String, String, String)>(sqlx::AssertSqlSafe(sql));
    for u in uuids {
        query = query.bind(u);
    }
    for (uuid, slot, id) in query.fetch_all(&state.db).await? {
        // Drop ids a catalog update has since removed rather than sending dangling refs.
        if state.catalog.fits(&slot, &id) {
            out.entry(uuid).or_default().insert(slot, id);
        }
    }
    Ok(out)
}

#[derive(Deserialize)]
pub struct BatchRequest {
    uuids: Vec<String>,
}

/// Loadouts of the given players (players with nothing equipped are omitted).
pub async fn equipped_batch(
    AxState(state): AxState<State>,
    Json(req): Json<BatchRequest>,
) -> ApiResult<Json<HashMap<String, Loadout>>> {
    if req.uuids.len() > MAX_BATCH {
        return Err(ApiError::BadRequest("too many uuids"));
    }
    let mut uuids: Vec<String> = req.uuids.iter().filter_map(|u| normalize_uuid(u)).collect();
    uuids.sort_unstable();
    uuids.dedup();
    Ok(Json(load(&state, &uuids).await?))
}

pub async fn equipped_one(
    AxState(state): AxState<State>,
    UrlPath(uuid): UrlPath<String>,
) -> ApiResult<Json<Loadout>> {
    let uuid = normalize_uuid(&uuid).ok_or(ApiError::BadRequest("invalid uuid"))?;
    Ok(Json(load(&state, &[uuid.clone()]).await?.remove(&uuid).unwrap_or_default()))
}

pub async fn my_equipped(AxState(state): AxState<State>, user: AuthUser) -> ApiResult<Json<Loadout>> {
    Ok(Json(load(&state, &[user.uuid.clone()]).await?.remove(&user.uuid).unwrap_or_default()))
}

/// Partial update: `{"cape": "veyra_aurora", "hat": null}` equips the cape and clears the hat.
#[derive(Deserialize, Serialize)]
pub struct LoadoutUpdate(BTreeMap<String, Option<String>>);

pub async fn set_equipped(
    AxState(state): AxState<State>,
    user: AuthUser,
    Json(LoadoutUpdate(changes)): Json<LoadoutUpdate>,
) -> ApiResult<Json<Loadout>> {
    if changes.len() > 32 {
        return Err(ApiError::BadRequest("too many slots"));
    }
    for (slot, id) in &changes {
        if let Some(id) = id
            && !state.catalog.fits(slot, id)
        {
            return Err(ApiError::BadRequest("unknown cosmetic for slot"));
        }
    }

    let now = chrono::Utc::now().timestamp();
    let mut tx = state.db.begin().await?;
    for (slot, id) in &changes {
        match id {
            Some(id) => {
                sqlx::query(
                    "INSERT INTO equipped (uuid, slot, cosmetic_id, updated_at) VALUES (?, ?, ?, ?)
                     ON CONFLICT (uuid, slot) DO UPDATE SET cosmetic_id = excluded.cosmetic_id,
                     updated_at = excluded.updated_at",
                )
                .bind(&user.uuid)
                .bind(slot)
                .bind(id)
                .bind(now)
                .execute(&mut *tx)
                .await?;
            }
            None => {
                sqlx::query("DELETE FROM equipped WHERE uuid = ? AND slot = ?")
                    .bind(&user.uuid)
                    .bind(slot)
                    .execute(&mut *tx)
                    .await?;
            }
        }
    }
    tx.commit().await?;
    my_equipped(AxState(state), user).await
}
