//! Mod-loader metadata in the format the launcher reads (interfrost/daedalus "modded manifest").
//!
//! Generated from the official public Fabric and Ornithe metadata services. Loader profiles are
//! immutable per loader version, so each is fetched once and kept on disk (Ornithe ones are
//! rebuilt when Ornithe's library upgrades change); only the small loader lists are re-fetched
//! on every refresh. Vanilla metadata is read by the launcher straight from
//! Mojang and is not mirrored here.

use std::path::{Path, PathBuf};
use std::time::Duration;

use anyhow::Context;
use serde::Deserialize;
use serde_json::{Value, json};

use crate::State;

const REFRESH_EVERY: Duration = Duration::from_secs(6 * 3600);
const PLACEHOLDER: &str = "${interfrost.gameVersion}";
const FABRIC_META: &str = "https://meta.fabricmc.net/v2";
const ORNITHE_META: &str = "https://meta.ornithemc.net/v3/versions/gen2/fabric-loader";
const ORNITHE_LIBRARIES: &str = "https://meta.ornithemc.net/v3/versions/gen2/libraries";
/// Any game version works as the template: Fabric profiles only differ in the game id.
const FABRIC_TEMPLATE_GAME: &str = "1.21.11";
/// Newest loader versions to publish. Bundles pin a recent loader; ancient ones are noise.
const MAX_LOADERS: usize = 60;
/// Ornithe game versions Veyra supports.
const ORNITHE_GAMES: &[&str] = &["1.8.9"];

pub async fn refresh_loop(state: State) {
    let mut tick = tokio::time::interval(REFRESH_EVERY);
    loop {
        tick.tick().await;
        let root = state.config.data_dir.join("meta");
        if let Err(err) = refresh_fabric(&state, &root).await {
            tracing::error!(error = %format!("{err:#}"), "fabric metadata refresh failed");
        }
        if let Err(err) = refresh_ornithe(&state, &root).await {
            tracing::error!(error = %format!("{err:#}"), "ornithe metadata refresh failed");
        }
    }
}

#[derive(Deserialize)]
struct FabricLoader {
    version: String,
    stable: bool,
}

#[derive(Deserialize)]
struct FabricGame {
    version: String,
    stable: bool,
}

async fn fetch_json<T: serde::de::DeserializeOwned>(state: &State, url: &str) -> anyhow::Result<T> {
    let resp = state.http.get(url).send().await?.error_for_status()?;
    resp.json().await.with_context(|| format!("decoding {url}"))
}

async fn refresh_fabric(state: &State, root: &Path) -> anyhow::Result<()> {
    let base = root.join("fabric/v0");
    let loaders: Vec<FabricLoader> = fetch_json(state, &format!("{FABRIC_META}/versions/loader")).await?;
    let games: Vec<FabricGame> = fetch_json(state, &format!("{FABRIC_META}/versions/game")).await?;

    let mut entries = Vec::new();
    for loader in loaders.iter().take(MAX_LOADERS) {
        let file = base.join(format!("versions/{}.json", loader.version));
        if !file.exists() {
            let url = format!(
                "{FABRIC_META}/versions/loader/{FABRIC_TEMPLATE_GAME}/{}/profile/json",
                loader.version
            );
            let text = state.http.get(&url).send().await?.error_for_status()?.text().await?;
            let mut profile: Value =
                serde_json::from_str(&text.replace(FABRIC_TEMPLATE_GAME, PLACEHOLDER))?;
            normalize_times(&mut profile)?;
            write_json(&file, &profile).await?;
        }
        entries.push(loader_entry(state, &format!("fabric/v0/versions/{}.json", loader.version), &loader.version, loader.stable));
    }

    let mut game_versions = vec![json!({ "id": PLACEHOLDER, "stable": true, "loaders": entries })];
    game_versions.extend(games.iter().map(|g| json!({ "id": g.version, "stable": g.stable, "loaders": [] })));
    write_json(&base.join("manifest.json"), &json!({ "gameVersions": game_versions })).await?;
    tracing::info!(loaders = loaders.len().min(MAX_LOADERS), "fabric metadata refreshed");
    Ok(())
}

#[derive(Deserialize)]
struct OrnitheEntry {
    loader: FabricLoader,
}

async fn refresh_ornithe(state: &State, root: &Path) -> anyhow::Result<()> {
    let base = root.join("ornithe/v1");
    let mut game_versions = Vec::new();
    for game in ORNITHE_GAMES {
        let list: Vec<OrnitheEntry> = fetch_json(state, &format!("{ORNITHE_META}/{game}")).await?;
        // Ornithe's library upgrades (log4j 2.19 + log4j-patch, slf4j, gson, ...): the stock
        // profile leaves them out, but mods such as Async Logger need them on 1.8.9.
        let upgrades: Vec<Value> = fetch_json(state, &format!("{ORNITHE_LIBRARIES}/{game}")).await?;
        let mut entries = Vec::new();
        for OrnitheEntry { loader } in list.iter().take(MAX_LOADERS) {
            let rel = format!("ornithe/v1/versions/{game}/{}.json", loader.version);
            let file = root.join(&rel);
            if !file.exists() || !has_libraries(&file, &upgrades).await {
                let url = format!("{ORNITHE_META}/{game}/{}/profile/json", loader.version);
                let mut profile: Value = fetch_json(state, &url).await?;
                normalize_times(&mut profile)?;
                patch_legacy_profile(&mut profile, game, &upgrades);
                write_json(&file, &profile).await?;
            }
            entries.push(loader_entry(state, &rel, &loader.version, loader.stable));
        }
        game_versions.push(json!({ "id": game, "stable": true, "loaders": entries }));
    }
    write_json(&base.join("manifest.json"), &json!({ "gameVersions": game_versions })).await?;
    tracing::info!("ornithe metadata refreshed");
    Ok(())
}

fn loader_entry(state: &State, rel: &str, id: &str, stable: bool) -> Value {
    json!({ "id": id, "url": format!("{}/meta/{rel}", state.config.public_url), "stable": stable })
}

/// Fabric/Ornithe metas emit `+0000` offsets; the launcher expects RFC 3339.
fn normalize_times(profile: &mut Value) -> anyhow::Result<()> {
    for key in ["time", "releaseTime"] {
        if let Some(Value::String(s)) = profile.get_mut(key) {
            let t = chrono::DateTime::parse_from_str(s, "%Y-%m-%dT%H:%M:%S%z")
                .or_else(|_| chrono::DateTime::parse_from_rfc3339(s))
                .with_context(|| format!("bad {key}: {s}"))?;
            *s = t.with_timezone(&chrono::Utc).to_rfc3339_opts(chrono::SecondsFormat::Secs, true);
        }
    }
    Ok(())
}

/// Makes a legacy (LWJGL 2) Ornithe profile run on a modern JVM, which PolyCompose and the
/// Veyra client require: Java 25 runtime, LegacyFabric's maintained LWJGL 2 build, and the
/// JVM flags the stock LWJGL 2 needs on macOS. Mirrors what the upstream OneClient meta serves.
fn patch_legacy_profile(profile: &mut Value, game: &str, upgrades: &[Value]) {
    profile["inheritsFrom"] = json!(game);
    profile["javaVersion"] = json!({ "component": "java-runtime-epsilon", "majorVersion": 25 });

    if let Some(jvm) = profile.pointer_mut("/arguments/jvm").and_then(Value::as_array_mut) {
        for os in ["osx", "osx-arm64"] {
            jvm.push(json!({ "rules": [{ "action": "allow", "os": { "name": os } }], "value": "-XstartOnFirstThread" }));
        }
        jvm.push(json!("-XX:-UseBASE64Intrinsics"));
    }

    if let Some(libs) = profile.get_mut("libraries").and_then(Value::as_array_mut) {
        libs.extend(upgrades.iter().cloned());
        libs.extend(legacyfabric_lwjgl());
    }
}

/// Whether a stored profile already lists every library in `wanted` (by Maven coordinate).
async fn has_libraries(file: &Path, wanted: &[Value]) -> bool {
    let Ok(bytes) = tokio::fs::read(file).await else { return false };
    let Ok(profile) = serde_json::from_slice::<Value>(&bytes) else { return false };
    let names: Vec<&str> = profile["libraries"]
        .as_array()
        .map(|libs| libs.iter().filter_map(|lib| lib["name"].as_str()).collect())
        .unwrap_or_default();
    wanted.iter().filter_map(|lib| lib["name"].as_str()).all(|name| names.contains(&name))
}

fn legacyfabric_lwjgl() -> [Value; 3] {
    const V: &str = "2.9.4+legacyfabric.18";
    const MAVEN: &str = "https://maven.legacyfabric.net/";
    let artifact = |name: &str, sha1: &str, size: u64| {
        let path = format!("org/lwjgl/lwjgl/{name}/{V}/{name}-{V}.jar");
        json!({
            "name": format!("org.lwjgl.lwjgl:{name}:{V}"),
            "downloads": { "artifact": { "path": path, "sha1": sha1, "size": size, "url": format!("{MAVEN}{path}") } },
        })
    };
    let native = |classifier: &str, sha1: &str, size: u64| {
        let path = format!("org/lwjgl/lwjgl/lwjgl-platform/{V}/lwjgl-platform-{V}-{classifier}.jar");
        (classifier.to_owned(), json!({ "path": path, "sha1": sha1, "size": size, "url": format!("{MAVEN}{path}") }))
    };
    let classifiers: serde_json::Map<String, Value> = [
        native("natives-windows", "e8d2adfd584efeb837f61e2914c979fd2c40e880", 2_491_157),
        native("natives-linux", "6ed724df87dac7e24441d4f4d5a3ae4d2f4d3835", 4_354_380),
        native("natives-osx", "c033470fce6c1faf2fae0b44415c503bf6a54eaf", 1_600_188),
    ]
    .into_iter()
    .collect();
    [
        artifact("lwjgl", "79f6fff1b28e0299326dc310b994a5e93779b38e", 1_081_488),
        artifact("lwjgl_util", "867f59f4e94163e420fac1336799cf137ea8e9c0", 180_575),
        json!({
            "name": format!("org.lwjgl.lwjgl:lwjgl-platform:{V}"),
            "downloads": { "classifiers": classifiers },
            "extract": { "exclude": ["META-INF/"] },
            "natives": {
                "windows": "natives-windows", "windows-arm64": "natives-windows",
                "linux": "natives-linux", "linux-arm64": "natives-linux", "linux-arm32": "natives-linux",
                "osx": "natives-osx", "osx-arm64": "natives-osx"
            },
        }),
    ]
}

/// Write-then-rename so readers never observe a half-written file.
async fn write_json(path: &PathBuf, value: &Value) -> anyhow::Result<()> {
    if let Some(dir) = path.parent() {
        tokio::fs::create_dir_all(dir).await?;
    }
    let tmp = path.with_extension("json.tmp");
    tokio::fs::write(&tmp, serde_json::to_vec(value)?).await?;
    tokio::fs::rename(&tmp, path).await?;
    Ok(())
}
