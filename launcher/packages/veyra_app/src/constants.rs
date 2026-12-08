pub const WINDOW_APP_ID: &str = "veyra_app";
pub const WINDOW_TITLE: &str = veyra_common::constants::PRODUCT_NAME;

/// Minisign public key for signed Veyra releases, supplied at build time.
/// Builds without it never self-update.
pub const UPDATER_PUBKEY: Option<&str> = option_env!("VEYRA_UPDATER_PUBKEY");
pub const UPDATER_ENDPOINT: &str =
    concat!("https://89.144.42.173/veyra/dist", "/launcher/updates/latest.json");
pub const RELEASES_URL: &str = "https://89.144.42.173/veyra/dist/launcher/updates/";
