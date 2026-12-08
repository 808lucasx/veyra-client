//! Client for the Veyra backend (`backend/` in this repository).
//!
//! Sign-in proves Minecraft account ownership through Mojang's session server, exactly like
//! joining a multiplayer server: the backend issues a server id, the launcher "joins" it with
//! the account's Minecraft token, and the backend confirms the join with Mojang. The Minecraft
//! token itself never leaves the Mojang round trip.
//!
//! All cosmetics in the catalog are free; there is no ownership or purchase API.

use std::collections::{BTreeMap, HashMap};
use std::sync::{Arc, OnceLock, RwLock};
use std::time::{Duration, Instant};

use reqwest::{Method, StatusCode};
use serde::{Deserialize, Serialize};
use tokio::sync::Mutex;
use uuid::Uuid;

use veyra_auth::MinecraftAccount;
use veyra_common::constants::VEYRA_API_URL;

const REQUEST_TIMEOUT: Duration = Duration::from_secs(20);
const HANDOFF_TIMEOUT: Duration = Duration::from_secs(8);
const CATALOG_TTL: Duration = Duration::from_secs(600);
/// Renew a little before the server-side expiry so a token never dies mid-session.
const TOKEN_MARGIN_SECS: i64 = 24 * 3600;
const MOJANG_JOIN_URL: &str = "https://sessionserver.mojang.com/session/minecraft/join";

/// Environment variables the game reads to reuse the launcher's Veyra session.
pub const TOKEN_ENV: &str = "VEYRA_TOKEN";
pub const TOKEN_PROFILE_ENV: &str = "VEYRA_TOKEN_PROFILE";

#[derive(Debug, thiserror::Error)]
pub enum ServicesError {
    #[error("Veyra services need a Microsoft account")]
    OfflineAccount,
    #[error("Veyra services are off because the terms were declined")]
    ConsentRequired,
    #[error("Mojang rejected the session join (HTTP {0})")]
    JoinRejected(u16),
    #[error("the Veyra backend answered HTTP {status}: {body}")]
    Api { status: u16, body: String },
    #[error(transparent)]
    Http(#[from] reqwest::Error),
}

pub type Result<T> = std::result::Result<T, ServicesError>;

static BASE_URL: RwLock<Option<String>> = RwLock::new(None);
static TOKENS: OnceLock<Mutex<HashMap<(String, Uuid), Token>>> = OnceLock::new();
static CATALOG: OnceLock<Mutex<Option<(Instant, Arc<Catalog>)>>> = OnceLock::new();

#[derive(Clone)]
struct Token {
    value: String,
    expires_at: i64,
}

/// Points the client at a different backend (developer setting). `None` restores the default.
pub fn set_base_url(url: Option<&str>) {
    let url = url.map(|u| u.trim_end_matches('/').to_owned()).filter(|u| !u.is_empty());
    *BASE_URL.write().unwrap_or_else(std::sync::PoisonError::into_inner) = url;
}

#[must_use]
pub fn base_url() -> String {
    BASE_URL
        .read()
        .unwrap_or_else(std::sync::PoisonError::into_inner)
        .clone()
        .unwrap_or_else(|| VEYRA_API_URL.to_owned())
}

fn http() -> &'static reqwest::Client {
    static CLIENT: OnceLock<reqwest::Client> = OnceLock::new();
    CLIENT.get_or_init(|| {
        reqwest::Client::builder()
            .user_agent(concat!("veyra-launcher/", env!("CARGO_PKG_VERSION")))
            .timeout(REQUEST_TIMEOUT)
            .build()
            .expect("static reqwest configuration is valid")
    })
}

async fn error_for(resp: reqwest::Response) -> ServicesError {
    let status = resp.status().as_u16();
    let body = resp.text().await.unwrap_or_default();
    ServicesError::Api { status, body }
}

// ---- Sign-in --------------------------------------------------------------------------------

#[derive(Deserialize)]
struct Challenge {
    server_id: String,
}

#[derive(Deserialize)]
struct Session {
    token: String,
    expires_at: i64,
}

async fn login(base: &str, account: &MinecraftAccount) -> Result<Token> {
    let challenge: Challenge = {
        let resp = http().post(format!("{base}/v1/auth/challenge")).send().await?;
        if !resp.status().is_success() {
            return Err(error_for(resp).await);
        }
        resp.json().await?
    };

    let join = http()
        .post(MOJANG_JOIN_URL)
        .json(&serde_json::json!({
            "accessToken": account.access_token,
            "selectedProfile": account.id.simple().to_string(),
            "serverId": challenge.server_id,
        }))
        .send()
        .await?;
    if !join.status().is_success() {
        return Err(ServicesError::JoinRejected(join.status().as_u16()));
    }

    let resp = http()
        .post(format!("{base}/v1/auth/verify"))
        .json(&serde_json::json!({ "username": account.username, "server_id": challenge.server_id }))
        .send()
        .await?;
    if !resp.status().is_success() {
        return Err(error_for(resp).await);
    }
    let session: Session = resp.json().await?;
    Ok(Token { value: session.token, expires_at: session.expires_at })
}

async fn token_for(account: &MinecraftAccount, stale: Option<&str>) -> Result<String> {
    if !account.is_microsoft() {
        return Err(ServicesError::OfflineAccount);
    }
    if veyra_common::consent::declined() {
        return Err(ServicesError::ConsentRequired);
    }
    let base = base_url();
    let mut tokens = TOKENS.get_or_init(Mutex::default).lock().await;
    let key = (base.clone(), account.id);
    let now = unix_now();
    if let Some(token) = tokens.get(&key)
        && Some(token.value.as_str()) != stale
        && token.expires_at - TOKEN_MARGIN_SECS > now
    {
        return Ok(token.value.clone());
    }
    let token = login(&base, account).await?;
    let value = token.value.clone();
    tokens.insert(key, token);
    Ok(value)
}

fn unix_now() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map_or(0, |d| d.as_secs() as i64)
}

/// Drops cached sessions of an account, e.g. after it signs out.
pub async fn forget(account: Uuid) {
    if let Some(tokens) = TOKENS.get() {
        tokens.lock().await.retain(|(_, owner), _| *owner != account);
    }
}

/// A session token for the game process, or `None` when Veyra services are unavailable.
/// Bounded by a short timeout so a slow backend never delays a launch noticeably.
pub async fn launch_token(account: &MinecraftAccount) -> Option<String> {
    match tokio::time::timeout(HANDOFF_TIMEOUT, token_for(account, None)).await {
        Ok(Ok(token)) => Some(token),
        Ok(Err(err)) => {
            tracing::debug!("[veyra] no session to hand to the game: {err}");
            None
        }
        Err(_) => {
            tracing::debug!("[veyra] session handoff timed out");
            None
        }
    }
}

/// Sends an authenticated request, signing in again once if the session was revoked.
async fn send_authorized(
    account: &MinecraftAccount,
    method: Method,
    path: &str,
    body: Option<&serde_json::Value>,
) -> Result<reqwest::Response> {
    let mut stale = None;
    loop {
        let token = token_for(account, stale.as_deref()).await?;
        let mut req = http().request(method.clone(), format!("{}{path}", base_url())).bearer_auth(&token);
        if let Some(body) = body {
            req = req.json(body);
        }
        let resp = req.send().await?;
        if resp.status() == StatusCode::UNAUTHORIZED && stale.is_none() {
            stale = Some(token);
            continue;
        }
        if !resp.status().is_success() {
            return Err(error_for(resp).await);
        }
        return Ok(resp);
    }
}

// ---- Cosmetics ------------------------------------------------------------------------------

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
pub struct Cosmetic {
    pub id: String,
    pub slot: String,
    pub name: String,
    /// Texture path under `/dist/`.
    pub asset: String,
    /// Flat preview image path under `/dist/`.
    pub preview: String,
    pub sha1: String,
}

impl Cosmetic {
    #[must_use]
    pub fn asset_url(&self) -> String {
        format!("{}/dist/{}", base_url(), self.asset)
    }

    #[must_use]
    pub fn preview_url(&self) -> String {
        format!("{}/dist/{}", base_url(), self.preview)
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
pub struct Catalog {
    pub revision: u64,
    pub cosmetics: Vec<Cosmetic>,
}

/// slot -> cosmetic id
pub type Loadout = BTreeMap<String, String>;

/// The cosmetics catalog, cached for a few minutes.
pub async fn catalog() -> Result<Arc<Catalog>> {
    let mut cache = CATALOG.get_or_init(Mutex::default).lock().await;
    if let Some((fetched, catalog)) = cache.as_ref()
        && fetched.elapsed() < CATALOG_TTL
    {
        return Ok(catalog.clone());
    }
    let resp = http().get(format!("{}/v1/cosmetics", base_url())).send().await?;
    if !resp.status().is_success() {
        return Err(error_for(resp).await);
    }
    let catalog = Arc::new(resp.json::<Catalog>().await?);
    *cache = Some((Instant::now(), catalog.clone()));
    Ok(catalog)
}

pub async fn loadout(account: &MinecraftAccount) -> Result<Loadout> {
    Ok(send_authorized(account, Method::GET, "/v1/me/cosmetics", None).await?.json().await?)
}

/// Equips `id` in `slot`, or clears the slot when `id` is `None`. Returns the new loadout.
pub async fn set_slot(account: &MinecraftAccount, slot: &str, id: Option<&str>) -> Result<Loadout> {
    let body = serde_json::json!({ slot: id });
    Ok(send_authorized(account, Method::PUT, "/v1/me/cosmetics", Some(&body)).await?.json().await?)
}
