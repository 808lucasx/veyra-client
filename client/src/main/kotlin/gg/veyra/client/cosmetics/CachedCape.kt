package gg.veyra.client.cosmetics

import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import org.apache.logging.log4j.LogManager
import gg.veyra.VeyraConstants
import gg.veyra.client.CosmeticMotion
import gg.veyra.client.VeyraCosmeticsConfig
import gg.veyra.client.cosmetics.render.CapeShader
import java.awt.image.BufferedImage

//? if > 1.8.9 {
import net.minecraft.client.renderer.texture.DynamicTexture
import gg.veyra.client.render.NativeImage
import gg.veyra.client.utils.copyFrameInto
import gg.veyra.client.utils.uploadCorner
//?} else {
/*import net.minecraft.client.render.texture.DynamicTexture
import gg.veyra.client.utils.readArgb
import gg.veyra.client.utils.uploadCorner
*///?}

internal const val DEFAULT_MILLIS_PER_FRAME = 100L

internal const val MIN_MILLIS_PER_FRAME = 50L
internal const val MAX_MILLIS_PER_FRAME = 5_000L

private val LOGGER = LogManager.getLogger()

class CachedCape(
    private val id: Int,
    sheet: BufferedImage,
    private val frames: Int,
    private val millisPerFrame: Long = DEFAULT_MILLIS_PER_FRAME,
    val isTranslucent: Boolean = false,
    glow: BufferedImage? = null,
    private val name: String = id.toString(),
    private val timeline: CapeTimeline? = null,
    /** The frames hold only the cape's own corner of the 64x32 layout, as Lunar's textures do. */
    private val cropped: Boolean = false,
    /** Draws the cape instead of its texture wherever that is possible, reading [samplers]. */
    val shader: CapeShader? = null,
    samplers: List<BufferedImage> = emptyList(),
) {
    private val samplerLayers = samplers.mapIndexed { i, image -> CachedCape(id, image, 1, name = "${id}_sampler$i") }
    private val glowLayer: CachedCape? = glow?.let { CachedCape(id, it, 1, name = "${id}_glow") }

    // a static cape is uploaded once, so its decoded copy is dropped after that
    private var sheet: BufferedImage? = sheet
    private val width = sheet.width
    private val frameHeight = sheet.height / frames
    //? if > 1.8.9 {
    private var pixels: NativeImage? = null
    /** What the texture was made from, when it is larger than a frame. */
    private var layout: NativeImage? = null
    //?}
    private var frameBuffer: IntArray? = null
    private var texture: DynamicTexture? = null
    @Volatile
    private var location: Identifier? = null
    private var shownFrame = -1
    private var registerFailed = false

    val isAnimated: Boolean get() = frames > 1

    private fun register() {
        if (registerFailed || sheet == null) return
        //? if > 1.8.9 {
        var image: NativeImage? = null
        var whole: NativeImage? = null
        //?}
        val fullWidth = if (cropped) capeLayoutWidth(width) else width
        val fullHeight = if (cropped) capeLayoutHeight(frameHeight) else frameHeight
        runCatching {
            //? if > 1.8.9 {
            val frame = NativeImage(width, frameHeight, true).also { image = it }
            if (cropped) whole = NativeImage(fullWidth, fullHeight, true)
            val dynamic = DynamicTexture(
                //?if >= 1.21.5 {
                 { "veyra:cape/$name" },
                //?}
                whole ?: frame,
            )
            Minecraft.getInstance().textureManager.register(texturePath(), dynamic)
            pixels = frame
            layout = whole
            //?} else {
            /*val dynamic = DynamicTexture(fullWidth, fullHeight)
            Minecraft.getInstance().textureManager.register(texturePath(), dynamic)
            *///?}
            texture = dynamic
            location = Identifier.fromNamespaceAndPath(
                VeyraConstants.ID,
                "cape/$name",
            )
        }.onFailure {
            registerFailed = true
            //? if > 1.8.9 {
            runCatching { image?.close() }
            runCatching { whole?.close() }
            //?}
            LOGGER.error("Failed to register cape texture for cosmetic {}", id, it)
            return
        }
        drawFrame(0)
    }

    /** The registered textures of the [shader], or null if one is missing. */
    fun samplerTextures(): List<Identifier>? =
        if (samplerLayers.isEmpty()) listOf(texturePath()) else samplerLayers.map { if (it.asResource() == null) return null else it.texturePath() }

    fun release() {
        glowLayer?.release()
        samplerLayers.forEach(CachedCape::release)
        if (texture == null) return
        //? if > 1.8.9 {
        Minecraft.getInstance().textureManager.release(texturePath())
        // the texture closes the image it was made from
        if (layout != null) pixels?.close()
        pixels = null
        layout = null
        //?} else {
        /*Minecraft.getInstance().textureManager.close(texturePath())
        *///?}
        frameBuffer = null
        texture = null
        location = null
        shownFrame = -1
    }

    fun asResource(): Identifier? {
        if (location == null) {
            //? if > 1.8.9 {
            if (!Minecraft.getInstance().isSameThread) return null
            //?} else {
            /*if (!Minecraft.getInstance().isOnSameThread) return null
            *///?}
            register()
        }
        if (frames > 1) {
            val frame = if (VeyraCosmeticsConfig.cosmeticMotion == CosmeticMotion.OFF) {
                0
            } else {
                val millis = System.nanoTime() / 1_000_000L
                timeline?.frameAt(millis) ?: capeFrameIndex(millis, frames, millisPerFrame)
            }
            drawFrame(frame)
        }
        return location
    }

    /** The registered texture of the full-bright overlay, or null when the cape has none. */
    fun glowTexture(): Identifier? {
        val glow = glowLayer ?: return null
        return if (glow.asResource() != null) glow.texturePath() else null
    }

    private fun drawFrame(frame: Int) {
        //? if > 1.8.9 {
        if (!Minecraft.getInstance().isSameThread) return
        if (frame == shownFrame) return
        val source = sheet ?: return
        val target = pixels ?: return
        val dynamic = texture ?: return
        if (frames > 1 && frameBuffer == null) frameBuffer = IntArray(width * frameHeight)
        source.copyFrameInto(target, capeFrameOffset(frameHeight, frame), frameBuffer)
        if (layout != null) dynamic.uploadCorner(target) else dynamic.upload()
        //?} else {
        /*if (!Minecraft.getInstance().isOnSameThread) return
        if (frame == shownFrame) return
        val source = sheet ?: return
        val dynamic = texture ?: return
        if (cropped) {
            val buffer = frameBuffer ?: IntArray(width * frameHeight).also { frameBuffer = it }
            source.readArgb(capeFrameOffset(frameHeight, frame), frameHeight, buffer)
            dynamic.uploadCorner(buffer, width, frameHeight)
        } else {
            source.readArgb(capeFrameOffset(frameHeight, frame), frameHeight, dynamic.pixels)
            dynamic.upload()
        }
        *///?}
        shownFrame = frame
        if (frames == 1) {
            sheet = null
            frameBuffer = null
        }
    }

    private fun texturePath(): Identifier {
        //? if >= 1.21.10 {
        return Identifier.fromNamespaceAndPath(
            VeyraConstants.ID,
            "textures/cape/$name.png",
        )
        //?} else {
        /*return Identifier.fromNamespaceAndPath(
            VeyraConstants.ID,
            "cape/$name",
        )
        *///?}
    }
}

// a cape is 22x17 of the 64x32 layout the cape model reads
internal fun capeLayoutWidth(width: Int): Int = Math.round(width * 64 / 22f)
internal fun capeLayoutHeight(height: Int): Int = Math.round(height * 32 / 17f)

internal fun capeFrameIndex(millis: Long, frames: Int, millisPerFrame: Long = DEFAULT_MILLIS_PER_FRAME): Int =
    if (frames <= 1) {
        0
    } else {
        Math.floorMod(Math.floorDiv(millis, millisPerFrame.coerceAtLeast(1L)), frames.toLong()).toInt()
    }

internal fun capeMillisPerFrameFromName(fileName: String): Long {
    val asked = CAPE_PACE_IN_NAME.find(fileName)?.groupValues?.get(1)?.toLongOrNull()
        ?: return DEFAULT_MILLIS_PER_FRAME
    return if (asked in MIN_MILLIS_PER_FRAME..MAX_MILLIS_PER_FRAME) asked else DEFAULT_MILLIS_PER_FRAME
}

private val CAPE_PACE_IN_NAME = Regex("""\.(\d{1,6})ms\.sheet$""", RegexOption.IGNORE_CASE)

internal fun hasPartialAlpha(image: BufferedImage): Boolean {
    if (!image.colorModel.hasAlpha()) return false
    val row = IntArray(image.width)
    for (y in 0 until image.height) {
        image.getRGB(0, y, image.width, 1, row, 0, image.width)
        for (argb in row) if ((argb ushr 24) in 1..254) return true
    }
    return false
}

/**
 * Folds alpha into the colour and makes every pixel opaque, for additive blends that ignore source alpha.
 * Only safe where fog fades the glow to black: fog that mixes toward its colour would light up the clear pixels.
 */
internal fun premultipliedOpaque(image: BufferedImage): BufferedImage {
    val out = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_ARGB)
    val row = IntArray(image.width)
    for (y in 0 until image.height) {
        image.getRGB(0, y, image.width, 1, row, 0, image.width)
        for (x in row.indices) {
            val argb = row[x]
            val a = argb ushr 24
            val r = (argb shr 16 and 0xFF) * a / 255
            val g = (argb shr 8 and 0xFF) * a / 255
            val b = (argb and 0xFF) * a / 255
            row[x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        out.setRGB(0, y, image.width, 1, row, 0, image.width)
    }
    return out
}

internal fun capeFrameOffset(frameHeight: Int, frame: Int): Int = frameHeight * frame
