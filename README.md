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
- **Client mod:** `cd client && ./gradlew chiseledBuild`.

## Cosmetics and artwork

Signed-in players can find all five MINECON years in **Wardrobe → Capes → Veyra**. These are Veyra cosmetics. Equipping one leaves the Mojang profile unchanged.

To seed a new backend, set `VEYRA_PLUS_ADMIN_TOKEN` with cosmetic management access and run `python3 plus-backend/veyra/seed-catalog.py --minecon <directory>` on the server. Supply the five original 64×32 files named `MINECON_<year>_Cape*.png` outside the repository. The importer checks existing entries and uses the same cape slot and multiplayer updates as the rest of the catalog.

Run `java tools/GenerateIcons.java` from `launcher/` to regenerate the app icons, client artwork and website marks.

Licensing: GPL-3.0 (`LICENSE`) for the launcher and client mod, AGPL-3.0 (`backend/LICENSE`) for the backend.

See `PROGRESS.md` for status and `UPSTREAM.md` for provenance and licenses.
