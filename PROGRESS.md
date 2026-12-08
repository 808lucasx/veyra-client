# Veyra Client — progress

## Current objective
Port everything in-game from OneClient/PolyPlus that the spec allows (user, 2026-12-08: "do not stop before you have implemented everything").

**PIVOT (user, 2026-12-08):** "authentic remake just renamed to Veyra; take ALL cosmetics that are in oneclient, don't generate own ones". User says Polyfrost agreed on condition the client stays between friends. No manual allowlist (user, 2026-12-08): every account that signs in through the launcher/client automatically gets all cosmetics and emotes. GitHub repo stays public (user's call), so imported Polyfrost assets must NEVER be committed or put in public releases — server data only, served only to signed-in players.

New plan (supersedes A–G below where they conflict):
- [x] P1. Backend (deployed 2026-12-08: src/plus.rs at /veyra/plus, importer ran: 107 groups / 546 files in /var/lib/veyra-api/plus, Apache ws ProxyPass added, gating verified): imported assets served only to signed-in sessions (no list); importer that mirrors plus.polyfrost.org `/cosmetics` (107 groups, ~273 files: capes, hats, wings, backpacks, boots, gloves, auras, pets, shoulder, emotes) into server data; implement the PolyPlus client API subset: `account/login` (Mojang hasJoined, same as ours), `account/status`, `cosmetics`, `cosmetics/definitions`, `cosmetics/player` GET/PUT, `players/resolve`, `websocket` (cosmetic/emote sync). Asset URLs point at an authenticated veyra route.
- [ ] P2. Client: fork OneClient + PolyPlus (GPL-3.0) as-is, renamed (gg.veyra, Veyra branding/logos), API URL -> Veyra backend; social/party/chat/store features switched off (outside scope). Replaces my own client code (Mc/gui/engine wrappers).
- [ ] P3. Remove generated cosmetics (GenerateCosmetics output, catalog items) and the old capes if the user wants only OneClient's.
- [ ] P4. Launcher wardrobe reads the same catalog (authenticated). Docs + attribution. Commit (no imported assets).

Old plan (A–E built and verified in-game on 26.3/1.21.10 on 2026-12-08, now being replaced by the fork):
- [x] A. Assets: original Bedrock bundles (plusrenderer zip format: manifest.json, models/*.geo.json, textures/*.png, animations/*.animation.json) for hat, glasses, wings, backpack, shoulder, aura, boots, left/right hand, pet + emotes. Generator `backend/tools/GenerateCosmetics.java` (needs plusrenderer jar on the classpath to validate and render previews).
- [ ] B. Backend: catalog v2 (kind, bundle path+sha1), emote wheel slots `emote_1..8`, live emote endpoints. Deploy.
- [ ] C. Client engine: plusrenderer 1.3.2 (GPL-3.0, repo.polyfrost.org) jar-in-jar; per-wearer Renderer (player slot 0 hidden, cosmetics slots 1..n), vanilla part poses via setGamePart, mesh drawn in a player render layer. All 7 versions.
- [ ] D. Emotes: loadEmote on slot 0, partDelta added to vanilla parts after setupAnim; emote wheel; sync via backend.
- [ ] E. In-game screens: Veyra main menu (OneClient feature, vanilla toggle), cosmetics screen (equip, preview, visibility), pause-menu button; in-game auth via Mojang session join.
- [ ] F. Launcher Wardrobe: categories, emote wheel slots, previews.
- [ ] G. Docs (UPSTREAM, RENDERING, COMPATIBILITY), commit.
Excluded by spec: OneConfig ClickGUI/HUD/mods, social, parties, lobby, voice, world hosting.

## Done
- **Launcher** (`launcher/`, OneLauncher v2.14.1 fork; crates renamed `oneclient_*` → `veyra_*`):
  - Removed all PolyPlus, social, chat, party, invite, cloud-sync and share-code code, plus the dead modules, dependencies, i18n keys and the feedback stub.
  - Rebranded: app dirs `Veyra/VeyraClient[-dev]`, URL scheme `veyra[-dev]`, IPC pipe `gg.veyra.VeyraClient`, packager metadata, desktop template, wordmark, icons, background, DMG art, Veyra Dark/Light themes, en_us strings.
  - Every endpoint points at the Veyra backend: metadata, dist, ToS, translations manifest, status (`/health`), changelog and updater.
  - The updater only runs when `VEYRA_UPDATER_PUBKEY` is set at build time.
  - Third-party keys come only from build env vars (MSA, CurseForge, Discord, Sentry).
  - Wardrobe (`veyra_app/src/view/app/wardrobe.rs`) and `veyra_services` (session-join auth, catalog, loadout).
  - Local export only (`hooks/actions/export.rs`).
  - `cargo check --workspace --all-targets` is clean. Lib tests pass: app 320, common 26, net 256, content 405, services 25.
  - Debug build starts with no warnings or errors.
- **Backend** (`backend/`, veyra-api): deployed and verified over HTTPS.
  - Health, catalog, assets (SHA1 matches), challenge, 401 on unauthenticated writes, Fabric/Ornithe meta, launcher data, legal pages.
  - Runs as a hardened systemd unit with MemoryMax 256M and CPUQuota 50%.
  - Static launcher data: `backend/static/launcher/` (versions without Mojang art, empty bad-mods and bundles, ToS v1), `legal/`, `translations/manifest.json` (empty), `cosmetics/` (8 original capes).

- **Client mod** (`client/`, Java, Stonecutter 0.9.7, Loom 1.19, Ploceus for 1.8.9; GPL-3.0):
  - Targets: 1.8.9-ornithe, 1.21.1, 1.21.10, 1.21.11, 26.1, 26.2, 26.3. All jars build.
  - `Cosmetics` (catalog, batched public equipped lookups, SHA1-verified downloads on one daemon thread), `CapeTextures` (render-thread upload) and `AbstractClientPlayerMixin` (cape and elytra swap).
  - Dev runs verified on 26.3 and 1.8.9. See `docs/COMPATIBILITY.md`.
  - Build: `JAVA_HOME=<jdk25> ./gradlew buildAndCollect`.
  - Publish: `java tools/MakeBundles.java build/libs/<ver> ../backend/static https://89.144.42.173/veyra`, then redeploy `static/` (see CLAUDE.md).
  - Bundles are live at `/veyra/dist/launcher/bundles/{stable,nightly}/`.
- Docs: `docs/RENDERING.md` (PolyCompose foundation) and `docs/COMPATIBILITY.md`.

## Decisions
- No domain: plain IP. Namespace `gg.veyra` is provisional.
- OneConfig is not shipped (it contains a ClickGUI and HUD editor). PolyCompose (LGPL, standalone) is the rendering foundation, pulled from Modrinth. It has no 1.21.10 build.
- Capes reuse vanilla cape and elytra rendering: the mod swaps the texture, so there is no extra renderer.

## Blockers (user input)
- `VEYRA_MSA_CLIENT_ID`: an Azure app id approved for the Minecraft API. Without it, Microsoft sign-in reports "not configured".
- Optional: CurseForge, Discord and Sentry keys, plus a minisign key pair for updates.

## Next
1. With an MSA client id: sign in via the launcher, install a bundle, equip a cape in the Wardrobe, and verify in game (F5) on 1.8.9, 1.21.x and 26.x.
2. Optional: in-game equip UI (would need PolyCompose; out of scope unless requested). More cosmetic slots need models.
3. Release packaging: `cargo packager` for the launcher once signing and updater keys exist.

## Status 2026-12-08 (evening) — resume here
- DONE P1 backend subset (/veyra/plus, src/plus.rs, + account/refresh) deployed; importer ran (546 files, server only).
- DONE client = Veyra fork of PolyPlus in `client/` (commit 66e6491). Verified in-game 26.3: onboarding, main menu/lobby, wardrobe, catalog from Veyra backend, cape + 3D wings equip, saved server-side. Old custom client archived at .tmp/old-client-src.tgz.
  - Uncommitted: "ONECLIENT" wordmark texts -> "VEYRA", brand/veyra.svg text-only. Commit after build.
  - Background build of all versions: `client/` `buildAndCollect` -> .tmp/veyra-all.log, jars in client/build/libs/1.0.0.
  - TODO: port fork to 1.21.10 (PolyPlus lacks it); accent colour (still OneConfig blue); status.polyfrost.org + Polyfrost blog feed still referenced.
- DONE bundle sync rewrite (backend/deploy/veyra-sync-bundles.py, commit 3bbce39): mirrors OneClient data + all per-version bundles (30 stable/30 nightly), PolyPlus entry -> Veyra jar. Dry-run OK, NOT yet live. Before going live: put fork jars on server (change LOCAL_JARS to /var/lib/veyra-api/jars, upload), remove old veyra-0.1.0 jars/mrpacks from backend/static/launcher, install script as /opt/veyra-api/veyra-sync-bundles.py, run.
- Dev test session for uuid 5f1c2a3b0d4e4f6a9b8c7d6e5f4a3b2c (name VeyraDev) exists in veyra.db, expires ~6h; delete it plus its plus_equipped rows.
- NEXT launcher re-fork (100% OneLauncher): restore wardrobe/player_model/cosmetic_bundle, veyra_polyplus crate (replaces veyra_services; plus_api_url = veyra_api!("/plus")), chat, lobby, invites, share, cloud_sync, settings_files, feedback, export_files.
  - Rename rule for restoring upstream files (matches 463/468 existing files): `s#/oneclient/#/launcher/#g; s/oneclient_/veyra_/g` only; keep OneClient identifiers.
  - Keep Veyra changes: veyra_common constants/consent/paths, net config URL, msa ensure_configured, discord Option id, reporting Sentry opt-in, status.rs, app constants (updater key, repo URLs), ipc pipe names, Veyra.jpg background, platform HELP/REPORT URLs, avatar/skin (no Mojang skins bundled), Cargo packaging metadata, icons/themes/distribution, launch.rs VEYRA_MSA_CLIENT_ID env.
  - Diff workspace: .tmp/ldiff (summary.txt lists per-file removed/added lines).
- NEXT backend: those features need Polyfrost's real plus-backend (AGPL, upstream/plus-backend): Postgres + MinIO on localhost, port != 8080 (taken), PayNow placeholders, role with EQUIP_ANY_COSMETIC auto-granted to every user, catalog seeded from /var/lib/veyra-api/plus, catalog/files gated to signed-in.
- Push still needs `gh auth refresh -h github.com -s workflow`.

## Status 2026-12-08 (night) — supersedes the "evening" block
- Scope for now (user): 1.8.9 and 26.3 only.
- Client jars 1.0.0 for 1.8.9 + 26.3 built, on server in /var/lib/veyra-api/jars; bundle sync LIVE (timer), 1.8.9 4 packs, 26.3 5 packs incl. SkyBlock, PolyPlus entry -> Veyra jar; other versions drop PolyPlus until a jar exists. Sync never ships <1.0.0 jars and keeps Veyra's tos.json (static/) over Polyfrost's; funfacts filtered.
- Launcher re-forked on upstream OneLauncher (commit cbcd705): wardrobe, chat, lobby/party, invites, share, cloud sync, export, feedback restored; veyra_polyplus crate replaces veyra_services. Rename rule: `s#/oneclient/#/launcher/#; s/oneclient_/veyra_/`. Invite flow never installs PolyPlus from Modrinth. Asset links carry `?token=` (image loaders can't send headers).
- REAL BACKEND LIVE: `plus-backend/` = fork of Polyfrost plus-backend (AGPL). Server: veyra-plus.service on 127.0.0.1:8796 (/opt/veyra-plus), Postgres 16 db veyra_plus (localhost), Garage S3 veyra-garage.service (127.0.0.1:3900 s3, :3902 web; buckets veyra-plus, veyra-sync). Config /etc/veyra-plus/*.env (secrets, never print). Build: /opt/veyra-plus-build/{src,target}, toolchain 1.97.
  - veyra/setup.sql: role "Veyra" with EQUIP_ANY_COSMETIC + trigger auto-assigning it to every user.
  - veyra/seed-catalog.py: seeded 273 cosmetics/emotes via /cosmetics/manage/create (temp api token, revoked after).
  - src/api/veyra_gate.rs: everything requires a player token except login/refresh/oidc/paynow webhooks.
  - Apache: /veyra/plus/ -> 8796 (+websocket), /veyra/plus-files/ -> Garage web (unguessable UUIDv7 object names, no listing). Old veyra-api /plus routes are now unused.
- Client: news (static/news/rss.xml), status (static/status/index.json), help links -> Veyra. Remaining Polyfrost logo icons replaced (launcher icon-logo + pixel variant, client modicons/veyra.svg).
- DONE onboarding screenshots retaken in Veyra; jars rebuilt + live. TODO: end-to-end test needs the user to sign in with Microsoft in the launcher; EOS P2P world hosting needs an own Epic (EOS) app — not available; push needs `gh auth refresh -h github.com -s workflow`.

## Status 2026-12-08 (late)
- Accent: Veyra violet #7C3AED replaces OneConfig blue once (`VeyraAccent`, flag `veyraAccentApplied`); menu glows recoloured.
- Store: plus-backend `is_sold()` no longer needs a storefront product, so the whole catalogue lists. Deployed to veyra-plus.
- Host World / party voice: Polyfrost Epic credentials removed. Enabled only with Veyra's own EOS app via `veyra.eos.*` / `VEYRA_EOS_*`; all Host buttons hidden otherwise.
- New 1.8.9 and 26.3 jars uploaded to /var/lib/veyra-api/jars; bundles resynced (sha verified).
- Push blocked: needs `gh auth refresh -h github.com -s workflow`.
