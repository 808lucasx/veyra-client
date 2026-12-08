# Releasing

Veyra ships updates the same way OneClient does: the launcher updates itself from signed
GitHub releases, and the client mod reaches every Minecraft version through launcher bundles.

## Launcher (self-update)

1. Describe the change: `knope document-change` in `launcher/` (or edit `launcher/CHANGELOG.md`
   and bump `version` in `launcher/Cargo.toml` by hand).
2. Run **Actions → Launcher Release** (`publish` ticked to ship immediately, otherwise it stays a draft).
   - `prepare` consumes the change files, commits the version bump and opens the `launcher-vX.Y.Z` release
     with the changelog section as its notes.
   - `package` builds Windows (NSIS), Linux (deb, AppImage) and macOS (app, dmg) with cargo-packager.
     The updater artifacts are signed with the release minisign key.
   - `manifest` assembles `latest.json` (version, signatures, per-platform URLs) and `changelog.json`.
3. Installed launchers poll `releases/latest/download/latest.json`, check the signature against
   `UPDATER_PUBKEY` (`launcher/packages/veyra_app/src/constants.rs`) and install the update.
   The changelog page reads `changelog.json` from the same release.

The launcher release must stay GitHub's **latest** release: never mark a client mod release as latest.

Secrets (Settings → Secrets → Actions):

| Secret | Purpose |
| --- | --- |
| `CARGO_PACKAGER_SIGN_PRIVATE_KEY`, `..._PASSWORD` | Updater signing key (set). The local copy lives outside the repo. |
| `VEYRA_MSA_CLIENT_ID` | Azure app id for Microsoft sign-in. Without it the build has sign-in disabled. |
| `VEYRA_CURSEFORGE_API_KEY`, `VEYRA_DISCORD_CLIENT_ID`, `VEYRA_SENTRY_DSN` | Optional. |

Windows/macOS code signing (SignPath, Apple notarization in upstream) is not configured, so the
installers are unsigned and SmartScreen/Gatekeeper will warn on first install.

## Client mod (per Minecraft version)

1. Bump `mod.version` in `client/stonecutter.properties.toml`.
2. Run **Actions → Client Mod Release** (`publish` ticked to roll out).
   It builds every Stonecutter version, runs `client/tools/MakeBundles.java` and attaches
   `veyra-bundles.zip` (one `.mrpack` per version, `metadata.json`, jars) to `client-vX.Y.Z`.
3. On the server, `veyra-sync-bundles.timer` checks every 10 minutes, verifies the zip's sha256 and swaps it into
   `/var/lib/veyra-api/dist/launcher`, which `/dist` serves ahead of the shipped `static/`.
4. Launchers see the new bundle (new sha1 and version id), and on their next bundle check they
   replace the installed Veyra mod in every instance of that version.

New Minecraft version: add it to `client/stonecutter.properties.toml` and `settings.gradle.kts`, add
`backend/static/launcher/versions` data, then release the client mod.
