pub const WINDOW_APP_ID: &str = "veyra_app";
pub const WINDOW_TITLE: &str = veyra_common::constants::PRODUCT_NAME;

/// Minisign public key of the Veyra release key; the private half lives only in the
/// repository's Actions secrets. Every self-update must be signed with it.
pub const UPDATER_PUBKEY: &str = "dW50cnVzdGVkIGNvbW1lbnQ6IG1pbmlzaWduIHB1YmxpYyBrZXk6IDE2NDhERTc0RjdEMDcxRDcKUldUWGNkRDNkTjVJRnJ2eExQWUhzWkM5bWlNUTMrY3JMWmlBRzhMaXlhSU5WVWZnTVc2NkRScWMK";
pub const UPDATER_ENDPOINT: &str =
    "https://github.com/808lucasx/veyra-client/releases/latest/download/latest.json";
pub const RELEASES_URL: &str = "https://github.com/808lucasx/veyra-client/releases/latest";
