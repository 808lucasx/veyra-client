//! Veyra: the whole API is for signed-in players only. The catalogue, assets and
//! social features are never served to anonymous requests; only the routes that
//! hand out a session (or are called by machines with their own secrets) stay open.

use axum::{
	extract::{FromRequestParts, Request, State},
	middleware::Next,
	response::{IntoResponse, Response},
};

use crate::api::{
	ApiState,
	api_tokens::TOKEN_HEADER,
	v0::account::AuthenticationExtractor,
};

const OPEN_PREFIXES: &[&str] = &[
	"/account/login",
	"/account/refresh",
	"/.well-known/",
	"/oidc/",
	"/v1/paynow/",
];

fn is_open(path: &str) -> bool {
	OPEN_PREFIXES.iter().any(|prefix| path.starts_with(prefix))
}

pub(crate) async fn require_player(
	State(state): State<ApiState>,
	request: Request,
	next: Next,
) -> Response {
	if is_open(request.uri().path()) || request.headers().contains_key(TOKEN_HEADER) {
		return next.run(request).await;
	}

	let (mut parts, body) = request.into_parts();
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
		assert!(is_open("/account/login"));
		assert!(is_open("/.well-known/jwks.json"));
		assert!(is_open("/v1/paynow/webhook"));
		assert!(!is_open("/cosmetics"));
		assert!(!is_open("/asset/12"));
		assert!(is_open("/account/refresh"));
		assert!(!is_open("/v1/social/friends"));
	}
}
