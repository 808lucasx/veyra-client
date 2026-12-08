//! Login by proving Minecraft account ownership, the same way a multiplayer server does:
//! the client "joins" a server id we hand out at Mojang's session server, then we ask
//! Mojang whether that happened. No passwords or Microsoft tokens ever reach Veyra.

use std::collections::HashMap;
use std::sync::Mutex;
use std::time::{Duration, Instant};

use axum::Json;
use axum::extract::{FromRequestParts, State as AxState};
use axum::http::request::Parts;
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};

use crate::State;
use crate::error::{ApiError, ApiResult};

const CHALLENGE_TTL: Duration = Duration::from_secs(120);
const SESSION_TTL_SECS: i64 = 30 * 24 * 3600;
const MAX_PENDING_CHALLENGES: usize = 50_000;
const HAS_JOINED_URL: &str = "https://sessionserver.mojang.com/session/minecraft/hasJoined";

#[derive(Default)]
pub struct Challenges(Mutex<HashMap<String, Instant>>);

impl Challenges {
    fn issue(&self) -> ApiResult<String> {
        let mut map = self.0.lock().unwrap_or_else(|p| p.into_inner());
        if map.len() >= MAX_PENDING_CHALLENGES {
            return Err(ApiError::TooManyRequests);
        }
        // 32 hex chars from a CSPRNG-backed v4 UUID; valid as a Mojang serverId.
        let id = uuid::Uuid::new_v4().simple().to_string();
        map.insert(id.clone(), Instant::now() + CHALLENGE_TTL);
        Ok(id)
    }

    fn consume(&self, id: &str) -> bool {
        let mut map = self.0.lock().unwrap_or_else(|p| p.into_inner());
        map.remove(id).is_some_and(|exp| exp > Instant::now())
    }

    /// For client-chosen server ids (PolyPlus login): accepts each id once within the TTL.
    pub fn claim_once(&self, id: &str) -> ApiResult<()> {
        let mut map = self.0.lock().unwrap_or_else(|p| p.into_inner());
        if map.len() >= MAX_PENDING_CHALLENGES {
            return Err(ApiError::TooManyRequests);
        }
        let now = Instant::now();
        if map.get(id).is_some_and(|exp| *exp > now) {
            return Err(ApiError::Unauthorized);
        }
        map.insert(id.to_owned(), now + CHALLENGE_TTL);
        Ok(())
    }

    pub fn prune(&self) {
        let now = Instant::now();
        self.0.lock().unwrap_or_else(|p| p.into_inner()).retain(|_, exp| *exp > now);
    }
}

#[derive(Serialize)]
pub struct ChallengeResponse {
    server_id: String,
}

pub async fn challenge(AxState(state): AxState<State>) -> ApiResult<Json<ChallengeResponse>> {
    Ok(Json(ChallengeResponse { server_id: state.challenges.issue()? }))
}

#[derive(Deserialize)]
pub struct VerifyRequest {
    username: String,
    server_id: String,
}

#[derive(Serialize)]
pub struct VerifyResponse {
    token: String,
    uuid: String,
    name: String,
    expires_at: i64,
}

#[derive(Deserialize)]
struct MojangProfile {
    id: String,
    name: String,
}

pub async fn verify(
    AxState(state): AxState<State>,
    Json(req): Json<VerifyRequest>,
) -> ApiResult<Json<VerifyResponse>> {
    check_username(&req.username)?;
    if !state.challenges.consume(&req.server_id) {
        return Err(ApiError::Unauthorized);
    }
    let (uuid, name) = has_joined(&state, &req.username, &req.server_id).await?;
    let (token, expires_at) = new_session(&state, &uuid, &name).await?;
    Ok(Json(VerifyResponse { token, uuid, name, expires_at }))
}

pub fn check_username(name: &str) -> ApiResult<()> {
    let valid = (1..=16).contains(&name.len())
        && name.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_');
    if valid { Ok(()) } else { Err(ApiError::BadRequest("invalid username")) }
}

/// Asks Mojang whether `username` joined `server_id`; returns (undashed uuid, name).
pub async fn has_joined(state: &State, username: &str, server_id: &str) -> ApiResult<(String, String)> {
    let resp = state
        .http
        .get(HAS_JOINED_URL)
        .query(&[("username", username), ("serverId", server_id)])
        .send()
        .await
        .map_err(|_| ApiError::Upstream("session server unreachable"))?;
    if resp.status() == reqwest::StatusCode::NO_CONTENT {
        return Err(ApiError::Unauthorized);
    }
    if !resp.status().is_success() {
        return Err(ApiError::Upstream("session server error"));
    }
    let profile: MojangProfile =
        resp.json().await.map_err(|_| ApiError::Upstream("bad session server reply"))?;
    let uuid = normalize_uuid(&profile.id).ok_or(ApiError::Upstream("bad profile id"))?;
    Ok((uuid, profile.name))
}

/// Stores a new session and returns (token, expires_at).
pub async fn new_session(state: &State, uuid: &str, name: &str) -> ApiResult<(String, i64)> {
    let token = format!("{}{}", uuid::Uuid::new_v4().simple(), uuid::Uuid::new_v4().simple());
    let expires_at = chrono::Utc::now().timestamp() + SESSION_TTL_SECS;
    sqlx::query("INSERT INTO sessions (token_hash, uuid, name, expires_at) VALUES (?, ?, ?, ?)")
        .bind(hash_token(&token))
        .bind(uuid)
        .bind(name)
        .bind(expires_at)
        .execute(&state.db)
        .await?;
    Ok((token, expires_at))
}

/// Accepts dashed or undashed UUIDs; returns the canonical lowercase undashed form.
pub fn normalize_uuid(raw: &str) -> Option<String> {
    uuid::Uuid::try_parse(raw).ok().map(|u| u.simple().to_string())
}

fn hash_token(token: &str) -> Vec<u8> {
    Sha256::digest(token.as_bytes()).to_vec()
}

/// An authenticated player, extracted from `Authorization: Bearer <token>`.
pub struct AuthUser {
    pub uuid: String,
}

impl FromRequestParts<State> for AuthUser {
    type Rejection = ApiError;

    async fn from_request_parts(parts: &mut Parts, state: &State) -> ApiResult<Self> {
        let token = parts
            .headers
            .get(axum::http::header::AUTHORIZATION)
            .and_then(|v| v.to_str().ok())
            .and_then(|v| v.strip_prefix("Bearer "))
            .filter(|t| t.len() == 64)
            .ok_or(ApiError::Unauthorized)?;
        let uuid: Option<String> =
            sqlx::query_scalar("SELECT uuid FROM sessions WHERE token_hash = ? AND expires_at > ?")
                .bind(hash_token(token))
                .bind(chrono::Utc::now().timestamp())
                .fetch_optional(&state.db)
                .await?;
        uuid.map(|uuid| Self { uuid }).ok_or(ApiError::Unauthorized)
    }
}
