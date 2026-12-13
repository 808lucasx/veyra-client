# Veyra Launcher

The launcher signs you in, installs the files for your Minecraft version and starts the game with Veyra.

If you just want to play, [download the launcher](https://github.com/808lucasx/veyra-client/releases/tag/launcher-v0.2.2). For changes to the menus you see inside Minecraft, see the [client mod](../client/).

## Run locally

Use Rust 1.97 or newer. From the `launcher` directory, run the app with Cargo.

```sh
cargo run -p veyra_app
```

Set `VEYRA_MSA_CLIENT_ID` before building if you need Microsoft sign-in. The other build settings depend on which integrations you want to test.

| Build variable | Purpose |
| --- | --- |
| `VEYRA_CURSEFORGE_API_KEY` | Access the CurseForge API |
| `VEYRA_DISCORD_CLIENT_ID` | Connect to Discord |
| `VEYRA_SENTRY_DSN` | Send crash reports to your Sentry project |
| `VEYRA_UPDATER_PUBKEY` | Verify signed updates |

## Build an installer

The [workspace manifest](Cargo.toml) sets the launcher version. The [app manifest](packages/veyra_app/Cargo.toml) contains the packaging settings.

```sh
cargo install cargo-packager --locked
cargo build --release -p veyra_app
cargo packager --release -p veyra_app --formats nsis
```

Use `nsis` on Windows. On Linux, replace it with `deb,appimage`. The [release workflow](../.github/workflows/launcher-release.yml) shows how the published builds are made.

## Artwork

Run `java tools/GenerateIcons.java` from this directory to regenerate the app icons, client artwork and website marks. Review the generated files before committing them.

Veyra Launcher is based on [OneLauncher](https://github.com/Polyfrost/OneLauncher). See the [GPL v3 license](LICENSE) and [third-party notices](ATTRIBUTION.md).
