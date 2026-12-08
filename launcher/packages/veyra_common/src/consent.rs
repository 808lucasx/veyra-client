use std::sync::atomic::{AtomicBool, Ordering};

use crate::constants::VEYRA_API_URL;

/// Crash-reporting hosts, off limits for someone who didn't accept the terms.
const GATED_DOMAINS: &[&str] = &["sentry.io"];

/// Veyra account services (sign-in, cosmetics sync). Metadata and static
/// distribution under the same host stay reachable without consent.
const GATED_API_PREFIX: &str = "/v1/";

static DECLINED: AtomicBool = AtomicBool::new(false);

pub fn init(declined: bool) {
    DECLINED.store(declined, Ordering::SeqCst);
}

pub fn decline() {
    DECLINED.store(true, Ordering::SeqCst);
}

#[must_use]
pub fn declined() -> bool {
    DECLINED.load(Ordering::Relaxed)
}

#[must_use]
pub fn blocks_url(url: &str) -> bool {
    declined() && is_gated_url(url)
}

#[must_use]
pub fn is_gated_url(url: &str) -> bool {
    if let Some(rest) = url.strip_prefix(VEYRA_API_URL) {
        return rest.starts_with(GATED_API_PREFIX);
    }
    url::Url::parse(url)
        .ok()
        .and_then(|parsed| parsed.host_str().map(is_gated_host))
        .unwrap_or(true)
}

#[must_use]
pub fn is_gated_host(host: &str) -> bool {
    let host = host.trim_end_matches('.').to_ascii_lowercase();
    GATED_DOMAINS
        .iter()
        .any(|domain| host == *domain || host.ends_with(&format!(".{domain}")))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn gates_account_services_but_not_distribution() {
        assert!(is_gated_url(&format!("{VEYRA_API_URL}/v1/me/cosmetics")));
        assert!(is_gated_url("https://o1.ingest.sentry.io/api"));
        assert!(!is_gated_url(&format!("{VEYRA_API_URL}/meta/fabric/v0/manifest.json")));
        assert!(!is_gated_url(&format!("{VEYRA_API_URL}/dist/cosmetics/catalog.json")));
        assert!(!is_gated_url("https://api.modrinth.com/v2/search"));
        assert!(!is_gated_host("notsentry.io"));
    }
}
