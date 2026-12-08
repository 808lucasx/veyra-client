# Rendering foundation

Veyra ships no ClickGUI, HUD editor or mods. Its rendering foundation for your own screens, HUDs and overlays is **PolyCompose** (LGPL-3.0, Polyfrost). PolyCompose runs Compose Multiplatform inside Minecraft with one API across every version it supports. It is used unmodified from Modrinth (project `eHe8QhtD`). Its full API docs are in the upstream repo under `docs/`: screens, HUD layers, Minecraft content and images, controllers and host hooks.

## Why PolyCompose and not OneConfig
OneConfig v1 bundles its own ClickGUI, HUD editor and mods page, so shipping it would break the project's no-ClickGUI rule. PolyCompose has no OneConfig dependency and contains only rendering, input and lifecycle infrastructure.

## Supported versions
PolyCompose supports 1.8.9 (Ornithe, with OSL and Pylon), 1.21.1, 1.21.11 and 26.1–26.3 (Fabric, with Fabric API and Fabric Language Kotlin). **1.21.10 has no PolyCompose build**, so UI built on it can't target that version.

## Using it from the Veyra client mod
PolyCompose is opt-in, so it costs nothing until you build UI with it.

1. In `client/build.gradle.kts`, add the Kotlin `jvm` and `plugin.compose` plugins (Kotlin 2.5.0, matching PolyCompose). Then add:
   ```kotlin
   repositories { maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } } }
   dependencies { "modImplementation"("maven.modrinth:polycompose:<version>+<mc>") }
   ```
2. Add `"polycompose": ">=3.0.0"` to `depends` in `fabric.mod.json`.
3. In `tools/MakeBundles.java`, add PolyCompose and its dependencies to the bundle as Modrinth CDN files. The launcher installs CDN entries as managed Modrinth content.

## Minimal screen (26.3 names)
```kotlin
class VeyraScreen : ComposeScreen() {
    @Composable
    override fun compose() {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("Veyra")
            Button(onClick = { onClose() }) { Text("Done") }
        }
    }
}
// Can be called from any thread; it hops to the render thread itself.
McScreens.display(VeyraScreen())
```
Screens redraw only when their state changes; pass `RenderMode.CONTINUOUS` for per-frame drawing. For HUD layers, see the upstream `docs/hud.md`. Launching with `-Dpolycompose.ui.disable` turns every PolyCompose UI off, so keep features working without it.

## Cosmetics rendering
Capes don't add a renderer. The mod uploads the verified PNG once as a `DynamicTexture`, then swaps it into the player's skin data. Vanilla's cape and elytra layers then draw it with their normal batching (`client/src/main/java/gg/veyra/client/`).
