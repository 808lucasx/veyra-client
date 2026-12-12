//! DNS with a fallback for networks whose resolver cannot be trusted
//!
//! The system resolver is always tried first so VPNs split DNS and corporate
//! setups keep working. Only when it fails does a lookup go out over HTTPS to
//! a public resolver addressed by IP which a broken or filtering DNS server
//! cannot interfere with. Answers are cached so one bad resolver does not turn
//! every one of thousands of asset downloads into a slow double lookup.

use std::collections::HashMap;
use std::net::{IpAddr, SocketAddr};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use reqwest::dns::{Addrs, Name, Resolve, Resolving};
use serde::Deserialize;

const SYSTEM_TIMEOUT: Duration = Duration::from_secs(5);
const DOH_TIMEOUT: Duration = Duration::from_secs(5);
const MIN_TTL: Duration = Duration::from_secs(60);
const MAX_TTL: Duration = Duration::from_secs(600);

/// Addressed by IP so resolving them needs no DNS. Both certificates carry IP
/// subject alternative names. Cloudflare takes the JSON `Accept` header on its
/// `/dns-query` path and Google serves the same format at `/resolve`
const DOH_ENDPOINTS: &[&str] = &["https://1.1.1.1/dns-query", "https://8.8.8.8/resolve"];

const RECORD_A: u16 = 1;
const RECORD_AAAA: u16 = 28;

#[derive(Deserialize)]
struct DohResponse {
    #[serde(rename = "Status")]
    status: u32,
    #[serde(rename = "Answer", default)]
    answer: Vec<DohAnswer>,
}

#[derive(Deserialize)]
struct DohAnswer {
    #[serde(rename = "type")]
    kind: u16,
    #[serde(rename = "TTL", default)]
    ttl: u64,
    data: String,
}

struct Cached {
    addrs: Vec<IpAddr>,
    expires: Instant,
}

struct Inner {
    doh: reqwest::Client,
    cache: Mutex<HashMap<String, Cached>>,
}

/// Cheap to clone so a lookup future can own a handle to the shared cache
#[derive(Clone)]
pub(crate) struct FallbackResolver(Arc<Inner>);

impl FallbackResolver {
    pub(crate) fn new() -> Result<Self, reqwest::Error> {
        let doh = reqwest::ClientBuilder::new()
            .connect_timeout(DOH_TIMEOUT)
            .timeout(DOH_TIMEOUT)
            .tls_backend_rustls()
            .no_hickory_dns()
            .build()?;
        Ok(Self(Arc::new(Inner {
            doh,
            cache: Mutex::new(HashMap::new()),
        })))
    }
}

impl Inner {
    fn cached(&self, host: &str) -> Option<Vec<IpAddr>> {
        let mut cache = self.cache.lock().ok()?;
        match cache.get(host) {
            Some(entry) if entry.expires > Instant::now() => Some(entry.addrs.clone()),
            Some(_) => {
                cache.remove(host);
                None
            }
            None => None,
        }
    }

    fn remember(&self, host: &str, addrs: &[IpAddr], ttl: Duration) {
        if let Ok(mut cache) = self.cache.lock() {
            cache.insert(
                host.to_owned(),
                Cached {
                    addrs: addrs.to_vec(),
                    expires: Instant::now() + ttl.clamp(MIN_TTL, MAX_TTL),
                },
            );
        }
    }

    async fn query(&self, endpoint: &str, host: &str, record: u16) -> Option<(Vec<IpAddr>, u64)> {
        let kind = if record == RECORD_AAAA { "AAAA" } else { "A" };
        let mut url = url::Url::parse(endpoint).ok()?;
        url.query_pairs_mut()
            .append_pair("name", host)
            .append_pair("type", kind);
        let response = self
            .doh
            .get(url)
            .header(reqwest::header::ACCEPT, "application/dns-json")
            .send()
            .await
            .ok()?
            .error_for_status()
            .ok()?
            .json::<DohResponse>()
            .await
            .ok()?;
        if response.status != 0 {
            return None;
        }
        let ttl = response
            .answer
            .iter()
            .map(|answer| answer.ttl)
            .min()
            .unwrap_or(0);
        let addrs: Vec<IpAddr> = response
            .answer
            .iter()
            .filter(|answer| answer.kind == record)
            .filter_map(|answer| answer.data.parse().ok())
            .collect();
        (!addrs.is_empty()).then_some((addrs, ttl))
    }

    async fn over_https(&self, host: &str) -> Option<Vec<IpAddr>> {
        for endpoint in DOH_ENDPOINTS {
            let (v4, v6) = tokio::join!(
                self.query(endpoint, host, RECORD_A),
                self.query(endpoint, host, RECORD_AAAA)
            );
            let ttl = [&v4, &v6]
                .iter()
                .filter_map(|found| found.as_ref().map(|(_, ttl)| *ttl))
                .min()
                .unwrap_or(0);
            let mut addrs: Vec<IpAddr> = Vec::new();
            addrs.extend(v4.into_iter().flat_map(|(addrs, _)| addrs));
            addrs.extend(v6.into_iter().flat_map(|(addrs, _)| addrs));
            if !addrs.is_empty() {
                tracing::warn!(
                    host,
                    endpoint,
                    count = addrs.len(),
                    "system DNS failed; resolved over HTTPS instead"
                );
                self.remember(host, &addrs, Duration::from_secs(ttl));
                return Some(addrs);
            }
        }
        None
    }

    async fn lookup(&self, host: &str) -> Result<Vec<IpAddr>, String> {
        // A host that already needed the fallback goes straight to it rather
        // than waiting out the system resolver again on every request
        if let Some(addrs) = self.cached(host) {
            return Ok(addrs);
        }

        let system = tokio::time::timeout(SYSTEM_TIMEOUT, tokio::net::lookup_host((host, 0))).await;
        let reason = match system {
            Ok(Ok(found)) => {
                let addrs: Vec<IpAddr> = found.map(|addr| addr.ip()).collect();
                if !addrs.is_empty() {
                    return Ok(addrs);
                }
                "no addresses returned".to_owned()
            }
            Ok(Err(err)) => err.to_string(),
            Err(_) => "lookup timed out".to_owned(),
        };

        self.over_https(host)
            .await
            .ok_or_else(|| format!("failed to lookup address information for {host}: {reason}"))
    }
}

impl Resolve for FallbackResolver {
    fn resolve(&self, name: Name) -> Resolving {
        let host = name.as_str().to_owned();
        let inner = self.0.clone();
        Box::pin(async move {
            let addrs = inner.lookup(&host).await?;
            let addrs: Addrs = Box::new(
                addrs
                    .into_iter()
                    .map(|ip| SocketAddr::new(ip, 0))
                    .collect::<Vec<_>>()
                    .into_iter(),
            );
            Ok(addrs)
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn doh_json_answers_are_parsed() {
        let body = r#"{"Status":0,"Answer":[{"name":"x.","type":5,"TTL":30,"data":"y."},{"name":"y.","type":1,"TTL":60,"data":"203.0.113.7"}]}"#;
        let parsed: DohResponse = serde_json::from_str(body).unwrap();
        assert_eq!(parsed.status, 0);
        let a: Vec<IpAddr> = parsed
            .answer
            .iter()
            .filter(|answer| answer.kind == RECORD_A)
            .filter_map(|answer| answer.data.parse().ok())
            .collect();
        assert_eq!(a, vec!["203.0.113.7".parse::<IpAddr>().unwrap()]);
    }

    #[tokio::test]
    #[ignore = "needs internet access"]
    async fn the_https_fallback_resolves_a_real_host() {
        let resolver = FallbackResolver::new().unwrap();
        let addrs = resolver
            .0
            .over_https("resources.download.minecraft.net")
            .await
            .expect("no DoH endpoint answered");
        assert!(!addrs.is_empty());
        assert!(resolver.0.cached("resources.download.minecraft.net").is_some());
    }
}
