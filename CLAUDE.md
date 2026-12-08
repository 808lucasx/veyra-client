# Claude instructions — Veyra Client

- Follow `AGENTS.md` (permanent rules; no subagents) and `MASTER_PROMPT.md` (full requirements).
- Read `PROGRESS.md` first after a context reset; update it at milestones.
- **Backend:** plain IP only (`https://89.144.42.173/veyra`). There is no domain.
- **SSH:** `~/Desktop/statlens_vps` as root. Never print or copy the key.
- **Server layout:**
  - Service: `veyra-api.service` on `127.0.0.1:8795`.
  - Binary and static files: `/opt/veyra-api`.
  - Build cache: `/opt/veyra-build` (`src/` plus `target/`).
  - Data: `/var/lib/veyra-api`.
  - Apache route: `/veyra/` in `/etc/apache2/sites-enabled/blacklist-ip-ssl.conf`. Backups are in `/root/apache-backups/`.
- **Redeploy:**
  1. Upload `backend/` (excluding `target` and `data`) to `/opt/veyra-build/src`.
  2. Run `cargo build --release --locked -j 2` with `CARGO_TARGET_DIR=/opt/veyra-build/target`.
  3. `install` the binary to `/opt/veyra-api/` and copy `static/` there.
  4. `systemctl restart veyra-api`.
- **Client bundle sync:** `veyra-sync-bundles.{service,timer}` and `/opt/veyra-api/veyra-sync-bundles.py` (from `backend/deploy/`). See `docs/RELEASING.md`.
- The launcher's dev target dir is large (~7 GB). Keep it as a cache, and avoid `--all-targets` test builds unless needed.
