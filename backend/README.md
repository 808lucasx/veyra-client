# Veyra launcher API

The launcher uses this Rust service for authentication, version information and downloads. It uses axum and SQLite. The [social and cosmetics service](../plus-backend/) runs separately.

## Build and configure

Run `cargo build --release` from the `backend` directory. Configure the service with environment variables before starting it.

| Variable | What to set |
| --- | --- |
| `VEYRA_BIND` | Address and port to listen on |
| `VEYRA_DATA_DIR` | Writable directory for persistent data |
| `VEYRA_STATIC_DIR` | Directory containing the [static files](static/) |
| `VEYRA_PUBLIC_URL` | Public base URL clients use to reach the service |

See [deployment scripts](deploy/) for how the service picks up published bundles.

[AGPL v3 license](LICENSE) · [Project credits](../CREDITS.md)
