# Veyra client mod

This is the part of Veyra that runs inside Minecraft. It draws the main menu, lobby, pause screen and HUD, and handles the wardrobe, cosmetics and emotes.

## Build the mod

Use JDK 25 and the Gradle wrapper in this directory.

| Platform | Command |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat buildAndCollect` |
| Linux or macOS | `./gradlew buildAndCollect` |

Gradle collects the JARs in `build/libs/<mod version>/`. The [build settings](settings.gradle.kts) define the Minecraft targets.

| Loader | Minecraft versions |
| --- | --- |
| Ornithe | 1.8.9 |
| Fabric | 1.21.1, 1.21.11, 26.1, 26.2, 26.3, 26.4 |

## Test a wardrobe change

Sign in through the [launcher](../launcher/) so the client can load the catalog and assets. See [BackendAuth.kt](src/main/kotlin/gg/veyra/client/network/http/BackendAuth.kt) for how requests are authenticated.

Check the item in the wardrobe preview and in third person. Walk, jump and turn to check its position and animation. If you change how equipment syncs, have another Veyra player check what they see when you equip and remove it.

## Project background

Veyra’s mod is a fork of [PolyPlus](https://github.com/Polyfrost/PolyPlus) by Polyfrost. It uses the mod ID `veyra`, the package `gg.veyra` and Veyra’s own services. This build omits the Epic Online Services native libraries used upstream for voice and peer-to-peer hosting.

The launcher provides `VEYRA_MSA_CLIENT_ID` for Microsoft sign-in. Crash reporting requires `VEYRA_SENTRY_DSN`.

[GPL v3 license](LICENSE.md) · [Project credits](../CREDITS.md)
