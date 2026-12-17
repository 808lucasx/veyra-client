package gg.veyra.client.cosmetics

import kotlinx.coroutines.launch
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import org.apache.logging.log4j.LogManager
import org.polyfrost.oneconfig.api.event.v1.eventHandler
import org.polyfrost.oneconfig.api.event.v1.events.TickEvent
import gg.veyra.VeyraConstants
import gg.veyra.client.VeyraClient
import gg.veyra.client.gui.pausescreen.PausePlatform
import gg.veyra.client.utils.ClientPlatform
import gg.veyra.client.VeyraScreensConfig
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import gg.veyra.client.gui.preview.PlayerPreviewRenderer
import gg.veyra.client.gui.preview.PlayerPreviewSource
import gg.veyra.client.gui.preview.PreviewEmote
import gg.veyra.client.gui.wardrobe.PreviewFraming
import gg.veyra.client.gui.wardrobe.cosmeticPreviewFraming
import gg.veyra.client.gui.wardrobe.fit
import gg.veyra.client.gui.wardrobe.needsLivePreview
import gg.veyra.client.gui.wardrobe.outfitPreviewSource
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

//? if > 1.8.9 {
import net.minecraft.client.KeyMapping
import net.minecraft.client.Screenshot
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState
import gg.veyra.client.lobby.LobbyCompat
//?} else {
/*import net.minecraft.client.Screenshot
import net.minecraft.client.options.KeyBinding
import net.minecraft.world.WorldSettings
import net.minecraft.world.gen.WorldGeneratorType
*///?}

/**
 * Runs a scripted look at dev bundles in a world and saves screenshots, so every Minecraft version can be compared
 * the same way. Only in a dev environment started with `-Dveyra.cosmeticCheck=<script>`; see docs/COSMETICS.md.
 */
object DevCosmeticCheck {
    private const val SCRIPT_PROPERTY = "veyra.cosmeticCheck"
    private const val SETTLE_TICKS = 100
    private val LOGGER = LogManager.getLogger("veyra/cosmetic-check")

    private var steps: List<List<String>> = emptyList()
    private var next = 0
    private var wait = SETTLE_TICKS
    private var loading = false
    private var entering = false
    private val gameDir: File get() = FabricLoader.getInstance().gameDir.toFile()
    private val held = LinkedHashSet<String>()
    private var facing: FloatArray? = null


    fun register() {
        if (!VeyraConstants.IS_DEV_ENV) return
        val script = System.getProperty(SCRIPT_PROPERTY)?.takeIf(String::isNotBlank) ?: return
        steps = File(script).readLines().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }.map { it.split(Regex("\\s+")) }
        LOGGER.info("Running {} steps from {}", steps.size, script)
        eventHandler<TickEvent.End> { tick() }
    }

    private fun tick() {
        val player = Minecraft.getInstance().player
        if (player == null) {
            if (inMenu()) step() else enterWorld()
            return
        }
        for (name in held) press(name, true)
        // every tick, so a moved mouse can't turn the camera
        facing?.let { (yaw, pitch) ->
            //? if > 1.8.9 {
            player.yRot = yaw
            player.xRot = pitch
            //?} else {
            /*player.yaw = yaw
            player.pitch = pitch
            *///?}
        }
        step()
    }

    /** Whether the steps before "world" are still running, which happens on the title screen. */
    private fun inMenu(): Boolean {
        val world = steps.indexOfFirst { it[0] == "world" }
        return next <= world
    }

    private fun step() {
        if (loading || next >= steps.size) return
        if (wait > 0) {
            wait--
            previewing?.invoke()
            return
        }
        val step = steps[next++]
        LOGGER.info("Step {}", step.joinToString(" "))
        when (step[0]) {
            "load" -> load(step[1], step.getOrNull(2), step.getOrNull(3))
            "local" -> loadLocal(step[1].toInt())
            "cmd" -> command(step.drop(1).joinToString(" "))
            "clear" -> DevBundles.clear()
            "emote" -> LOGGER.info("EMOTE {} {}", step[1], DevBundles.get(step[1])?.let { DevBundles.playEmote(it.definition.id, null) })

            "wait" -> wait = step[1].toInt()
            "view" -> PausePlatform.cameraMode = step[1].toInt()
            "hold" -> held += step[1]
            "release" -> if (held.remove(step[1])) press(step[1], false)
            "look" -> facing = floatArrayOf(step[1].toFloat(), step[2].toFloat())
            "shot" -> shoot(step[1])
            "preview" -> preview(step[1], step[2].toFloat(), step.getOrNull(3))
            "card" -> card(step[1], step.getOrNull(2) == "panel")
            "world" -> wait = SETTLE_TICKS
            "quit" -> Minecraft.getInstance().stop()
            else -> LOGGER.error("Unknown step {}", step[0])
        }
    }

    /** A flat creative world made once per run directory, so nothing but the player is in shot. */
    private fun enterWorld() {
        if (entering || wait-- > 0) return
        val mc = Minecraft.getInstance()
        //? if > 1.8.9 {
        val screen = ClientPlatform.currentScreen()
        if (screen !is CreateWorldScreen) {
            wait = SETTLE_TICKS
            VeyraScreensConfig.customWorlds = false
            //? if >= 1.21.11 {
            CreateWorldScreen.openFresh(mc) {}
            //?} else {
            /*CreateWorldScreen.openFresh(mc, null)
            *///?}
            return
        }
        entering = true
        val state = CreateWorldScreen::class.java.getDeclaredField("uiState").apply { isAccessible = true }.get(screen) as WorldCreationUiState
        state.setName("cosmetic-check")
        state.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE)
        state.setAllowCommands(true)
        state.normalPresetList.firstOrNull { it.describePreset().string == "Superflat" }?.let { state.setWorldType(it) }
        CreateWorldScreen::class.java.getDeclaredMethod("onCreate").apply { isAccessible = true }.invoke(screen)
        wait = SETTLE_TICKS
        //?} else {
        /*entering = true
        val settings = WorldSettings(1L, WorldSettings.GameMode.CREATIVE, false, false, WorldGeneratorType.FLAT).enableCommands()
        mc.startGame("cosmetic-check", "cosmetic-check", settings)
        wait = SETTLE_TICKS
        *///?}
    }

    private fun command(line: String) {
        val player = Minecraft.getInstance().player ?: return
        //? if > 1.8.9 {
        player.connection.sendCommand(line)
        //?} else {
        /*player.sendChat("/$line")
        *///?}
    }

    private fun loadLocal(id: Int) {
        loading = true
        VeyraClient.SCOPE.launch {
            runCatching {
                val definition = LocalWardrobe.definitions.getValue(id)
                CosmeticCatalog.addLocal(definition, null)
                CosmeticService.equip(id).getOrThrow()
                LOGGER.info("LOADED {} in {}", definition.name, definition.preferredSlot())
            }.onFailure { LOGGER.error("NOT LOADED {}", id, it) }
            loading = false
        }
    }

    private fun load(name: String, slot: String?, variant: String?) {
        loading = true
        VeyraClient.SCOPE.launch {
            val result = DevBundles.load(name, slot, variant)
            val loaded = result.getOrNull()
            if (loaded?.installed == true) LOGGER.info("LOADED {} in {}", name, loaded.slot)
            else LOGGER.error("NOT LOADED {}", name, result.exceptionOrNull())
            loading = false
        }
    }

    private fun press(name: String, down: Boolean) {
        val options = Minecraft.getInstance().options
        //? if > 1.8.9 {
        val key: KeyMapping = when (name) {
            "sneak" -> options.keyShift
            "sprint" -> options.keySprint
            "jump" -> options.keyJump
            "use" -> options.keyUse
            else -> options.keyUp
        }
        key.isDown = down
        //?} else {
        /*val key = when (name) {
            "sneak" -> options.sneakKey
            "sprint" -> options.sprintKey
            "jump" -> options.jumpKey
            "use" -> options.useKey
            else -> options.forwardKey
        }
        KeyBinding.set(key.keyCode, down)
        *///?}
    }

    private fun shoot(name: String) {
        val mc = Minecraft.getInstance()
        val before = shots()
        //? if > 1.8.9 {
        Screenshot.grab(gameDir, LobbyCompat.mainTarget(mc.gameRenderer)) {
            val file = (shots() - before).firstOrNull()
            LOGGER.info("SHOT {} {}", name, file?.name)
        }
        //?} else {
        /*Screenshot.take(gameDir, "$name.png", mc.width, mc.height, mc.renderTarget)
        LOGGER.info("SHOT {} {}", name, (shots() - before).firstOrNull()?.name)
        *///?}
        wait = maxOf(wait, SHOT_TICKS)
    }

    private var previewing: (() -> Unit)? = null

    /** Saves the player as the wardrobe previews it, turned by [yaw] and playing the [emote] bundle for [PREVIEW_TICKS]. */
    private fun preview(name: String, yaw: Float, emote: String?) {
        val played = emote?.let { DevBundles.get(it) }?.let { PreviewEmote(it.definition.id) }
        take(name, (outfit() as PlayerPreviewSource.Override).copy(emote = played), yaw, 0.4f, 0.5f)
    }

    /** Saves the last bundle as its card in the wardrobe shows it, or as the large preview does. */
    private fun card(name: String, panel: Boolean) {
        val type = DevBundles.loadedNames().lastOrNull()?.let(DevBundles::get)?.definition?.type ?: return
        val source = outfit()
        val began = System.nanoTime()
        val card = cosmeticPreviewFraming(type, source)
        val took = (System.nanoTime() - began) / 1_000_000f
        val framing = if (panel) PreviewFraming(card.yawDeg, 0.5f, 0.5f).fit(source, player = true) else card
        LOGGER.info("CARD {} live {}, framed in {} ms", name, needsLivePreview(type, source), took)
        take(name, source, framing.yawDeg, framing.modelScale, framing.verticalAnchor)
    }

    private fun outfit(): PlayerPreviewSource {
        val worn = DevBundles.loadedNames().mapNotNull(DevBundles::get).mapNotNull { bundle -> bundle.slot?.let { it to bundle.definition.id } }
        return outfitPreviewSource(worn.toMap(), null)
    }

    private fun take(name: String, source: PlayerPreviewSource, yaw: Float, scale: Float, anchor: Float) {
        PlayerPreviewRenderer.retain(name)
        wait = PREVIEW_TICKS
        previewing = {
            val image = PlayerPreviewRenderer.capture(source, yaw, 0f, PREVIEW_SIZE, PREVIEW_SIZE, scale, anchor, name)
            if (wait == 0) {
                previewing = null
                PlayerPreviewRenderer.release(name)
                if (image == null) {
                    LOGGER.error("NO PREVIEW {}", name)
                } else {
                    val pixels = image.toPixelMap()
                    val out = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_ARGB)
                    for (y in 0 until image.height) for (x in 0 until image.width) out.setRGB(x, y, pixels[x, y].toArgb())
                    val file = File(gameDir, "screenshots/preview_$name.png")
                    file.parentFile.mkdirs()
                    ImageIO.write(out, "png", file)
                    LOGGER.info("SHOT {} {}", name, file.name)
                }
            }
        }
    }

    private const val PREVIEW_TICKS = 40
    private const val PREVIEW_SIZE = 512
    private const val SHOT_TICKS = 25

    private fun shots(): Set<File> = File(gameDir, "screenshots").listFiles()?.toSet().orEmpty()
}
