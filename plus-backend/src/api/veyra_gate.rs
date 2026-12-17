//! Veyra: the whole API is for signed-in players only. The catalogue, assets and
//! social features are never served to anonymous requests; only the routes that
//! hand out a session (or are called by machines with their own secrets) stay open.

use std::net::IpAddr;

use axum::{
	extract::{FromRequestParts, Request, State},
	http::request::Parts,
	middleware::Next,
	response::{IntoResponse, Response},
};

use crate::api::{
	ApiState,
	api_tokens::TOKEN_HEADER,
	rate_limit::{ClientAddress, address_key},
	v0::account::AuthenticationExtractor,
};

const OPEN_PREFIXES: &[&str] = &[
	"/account/login",
	"/account/refresh",
	"/.well-known/",
	"/oidc/",
	"/v1/paynow/",
];

/// Connecting AI tools over MCP. These check their own OAuth tokens, but they are
/// only reachable once `MCP_CONSENT_URL` names a dashboard to approve them on.
const MCP_PATHS: &[&str] = &["/oidc/register", "/mcp"];

fn is_open(path: &str, mcp: bool) -> bool {
	if MCP_PATHS.contains(&path) {
		return mcp;
	}
	OPEN_PREFIXES.iter().any(|prefix| path.starts_with(prefix))
}

/// A token only opens the gate when it is live: routes that need no permission
/// never look at it again, so its mere presence must not be enough.
async fn has_live_token(state: &ApiState, parts: &mut Parts) -> bool {
	let Some(token) = parts
		.headers
		.get(TOKEN_HEADER)
		.and_then(|token| token.to_str().ok())
		.map(str::to_owned)
	else {
		return false;
	};
	let Ok(ClientAddress(ip)) = ClientAddress::from_request_parts(parts, state).await;
	let ip = address_key(ip.unwrap_or(IpAddr::from([0, 0, 0, 0])));
	state.api_tokens.resolve(&token, ip).await.is_some()
}

pub(crate) async fn require_player(
	State(state): State<ApiState>,
	request: Request,
	next: Next,
) -> Response {
	if is_open(request.uri().path(), state.oauth.mcp_enabled()) {
		return next.run(request).await;
	}

	let (mut parts, body) = request.into_parts();
	if has_live_token(&state, &mut parts).await {
		return next.run(Request::from_parts(parts, body)).await;
	}
	if let Err(rejection) = AuthenticationExtractor::from_request_parts(&mut parts, &state).await {
		return rejection.into_response();
	}
	next.run(Request::from_parts(parts, body)).await
}

#[cfg(test)]
mod tests {
	use super::is_open;

	#[test]
	fn only_session_and_machine_routes_are_open() {
		assert!(is_open("/account/login", false));
		assert!(is_open("/.well-known/jwks.json", false));
		assert!(is_open("/v1/paynow/webhook", false));
		assert!(!is_open("/cosmetics", false));
		assert!(!is_open("/asset/12", false));
		assert!(is_open("/account/refresh", false));
		assert!(!is_open("/v1/social/friends", false));
	}

	#[test]
	fn mcp_opens_only_when_set_up() {
		for path in ["/oidc/register", "/mcp"] {
			assert!(!is_open(path, false));
			assert!(is_open(path, true));
		}
		assert!(is_open("/oidc/authorize", false));
	}
}
