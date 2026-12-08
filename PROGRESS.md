# Veyra Client — progress

## Current objective
The client mod and bundles are done and deployed. Remaining work needs user input (MSA client id) or is polish. See Next.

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
