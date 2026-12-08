# Veyra Client

*Play without limits.* A free, open-source Minecraft launcher and client. Every cosmetic is unlocked for everyone.

| Path | What |
|---|---|
| `launcher/` | Desktop launcher (Rust, Freya). Fork of OneLauncher, GPL-3.0 |
| `backend/` | `veyra-api`: auth, cosmetics, launcher metadata (Rust, axum, SQLite). AGPL-3.0 |
| `client/` | In-game `veyra` mod (Fabric/Ornithe, Stonecutter). GPL-3.0 |

The backend runs at `https://89.144.42.173/veyra/` (plain IP, no domain).

## Build

- **Launcher:** `cd launcher && cargo build --release -p veyra_app`.
  - Optional build-time env vars: `VEYRA_MSA_CLIENT_ID` (required for Microsoft sign-in), `VEYRA_CURSEFORGE_API_KEY`, `VEYRA_DISCORD_CLIENT_ID`, `VEYRA_SENTRY_DSN`, `VEYRA_UPDATER_PUBKEY` (enables signed self-updates).
- **Backend:** `cd backend && cargo build --release`.
  - Configure with `VEYRA_BIND`, `VEYRA_DATA_DIR`, `VEYRA_STATIC_DIR` and `VEYRA_PUBLIC_URL`.
  - Static content lives in `backend/static/`.
  - Regenerate the capes with `java tools/GenerateCosmetics.java static`.
- **Client mod:** `cd client && ./gradlew chiseledBuild`.

Licensing: GPL-3.0 (`LICENSE`) for the launcher and client mod, AGPL-3.0 (`backend/LICENSE`) for the backend.

See `PROGRESS.md` for status and `UPSTREAM.md` for provenance and licenses.
