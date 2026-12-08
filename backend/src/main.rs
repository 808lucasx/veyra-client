//! Veyra API: the single backend service for Veyra Client.
//!
//! Responsibilities (kept in one process on purpose):
//! - `/meta/**`   loader metadata generated from the public Fabric/Ornithe metas ([`meta`]).
//! - `/dist/**`   static distribution: cosmetics assets, bundles, client jars, update manifests.
//!                Released client bundles synced into `<data>/dist` take precedence over `static/`.
//! - `/v1/auth/*` Minecraft-ownership login through Mojang's session server ([`auth`]).
//! - `/v1/...`    cosmetics catalog and equipment sync; every cosmetic is free ([`cosmetics`]).
//!                Live emotes: `/v1/me/emote` starts or stops one, `/v1/emotes/active` reads them.

mod auth;
mod cosmetics;
mod error;
mod meta;
mod plus;
mod ratelimit;

use std::net::SocketAddr;
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;

use axum::Router;
use axum::routing::{get, post};
use sqlx::sqlite::{SqliteConnectOptions, SqliteJournalMode, SqlitePoolOptions};
use tower_http::services::ServeDir;

pub struct Config {
    pub bind: SocketAddr,
    /// Mutable state: database and generated metadata.
    pub data_dir: PathBuf,
    /// Deployed read-only content: catalog, cosmetic assets, bundles, jars.
    pub static_dir: PathBuf,
    /// Externally visible base URL, e.g. `https://89.144.42.173/veyra`.
    pub public_url: String,
}

impl Config {
    fn from_env() -> anyhow::Result<Self> {
        let var = |k: &str, d: &str| std::env::var(k).unwrap_or_else(|_| d.to_owned());
        Ok(Self {
            bind: var("VEYRA_BIND", "127.0.0.1:8795").parse()?,
            data_dir: var("VEYRA_DATA_DIR", "./data").into(),
            static_dir: var("VEYRA_STATIC_DIR", "./static").into(),
            public_url: var("VEYRA_PUBLIC_URL", "http://127.0.0.1:8795")
                .trim_end_matches('/')
                .to_owned(),
        })
    }
}

pub struct AppState {
    pub config: Config,
    pub db: sqlx::SqlitePool,
    pub http: reqwest::Client,
    pub catalog: cosmetics::Catalog,
    pub challenges: auth::Challenges,
    pub emotes: cosmetics::LiveEmotes,
    pub plus: plus::Catalog,
    pub plus_live: plus::Live,
    pub limiter: ratelimit::Limiter,
}

pub type State = Arc<AppState>;

#[tokio::main]
async fn main() -> anyhow::Result<()> {
    tracing_subscriber::fmt()
        .with_env_filter(
            tracing_subscriber::EnvFilter::try_from_default_env()
                .unwrap_or_else(|_| "info,sqlx=warn".into()),
        )
        .init();

    let config = Config::from_env()?;
    tokio::fs::create_dir_all(config.data_dir.join("meta")).await?;

    let db = SqlitePoolOptions::new()
        .max_connections(4)
        .connect_with(
            SqliteConnectOptions::new()
                .filename(config.data_dir.join("veyra.db"))
                .create_if_missing(true)
                .journal_mode(SqliteJournalMode::Wal),
        )
        .await?;
    sqlx::migrate!("./migrations").run(&db).await?;

    let http = reqwest::Client::builder()
        .user_agent(concat!("veyra-api/", env!("CARGO_PKG_VERSION")))
        .timeout(Duration::from_secs(30))
        .build()?;

    let catalog = cosmetics::Catalog::load(&config.static_dir.join("cosmetics/catalog.json"))?;
    tracing::info!(count = catalog.len(), "cosmetics catalog loaded");
    let plus = plus::Catalog::load(&config.data_dir)?;
    tracing::info!(count = plus.len(), "plus catalog loaded");

    let state: State = Arc::new(AppState {
        config,
        db,
        http,
        catalog,
        challenges: auth::Challenges::default(),
        emotes: cosmetics::LiveEmotes::default(),
        plus,
        plus_live: plus::Live::default(),
        limiter: ratelimit::Limiter::new(120, Duration::from_secs(60)),
    });

    tokio::spawn(meta::refresh_loop(state.clone()));
    tokio::spawn(housekeeping(state.clone()));

    let app = Router::new()
        .route("/health", get(|| async { "ok" }))
        .route("/v1/auth/challenge", post(auth::challenge))
        .route("/v1/auth/verify", post(auth::verify))
        .route("/v1/cosmetics", get(cosmetics::catalog))
        .route("/v1/cosmetics/equipped", post(cosmetics::equipped_batch))
        .route("/v1/players/{uuid}/cosmetics", get(cosmetics::equipped_one))
        .route("/v1/me/cosmetics", get(cosmetics::my_equipped).put(cosmetics::set_equipped))
        .route("/v1/me/emote", post(cosmetics::play_emote))
        .route("/v1/emotes/active", post(cosmetics::active_emotes))
        .merge(plus::limited())
        .layer(axum::middleware::from_fn_with_state(state.clone(), ratelimit::layer))
        .merge(plus::unlimited())
        .nest_service("/meta", ServeDir::new(state.config.data_dir.join("meta")))
        .nest_service(
            "/dist",
            ServeDir::new(state.config.data_dir.join("dist"))
                .fallback(ServeDir::new(&state.config.static_dir)),
        )
        .with_state(state.clone());

    let listener = tokio::net::TcpListener::bind(state.config.bind).await?;
    tracing::info!(bind = %state.config.bind, "veyra-api listening");
    axum::serve(listener, app.into_make_service_with_connect_info::<SocketAddr>())
        .with_graceful_shutdown(shutdown_signal())
        .await?;
    state.db.close().await;
    Ok(())
}

async fn shutdown_signal() {
    #[cfg(unix)]
    {
        let mut term = tokio::signal::unix::signal(tokio::signal::unix::SignalKind::terminate())
            .expect("install SIGTERM handler");
        tokio::select! {
            _ = tokio::signal::ctrl_c() => {}
            _ = term.recv() => {}
        }
    }
    #[cfg(not(unix))]
    let _ = tokio::signal::ctrl_c().await;
}

/// Expires sessions, challenges and rate-limit windows so nothing grows unbounded.
async fn housekeeping(state: State) {
    let mut tick = tokio::time::interval(Duration::from_secs(300));
    loop {
        tick.tick().await;
        state.challenges.prune();
        state.limiter.prune();
        state.plus_live.prune();
        if let Err(err) = sqlx::query("DELETE FROM sessions WHERE expires_at < ?")
            .bind(chrono::Utc::now().timestamp())
            .execute(&state.db)
            .await
        {
            tracing::warn!(%err, "session cleanup failed");
        }
    }
}
