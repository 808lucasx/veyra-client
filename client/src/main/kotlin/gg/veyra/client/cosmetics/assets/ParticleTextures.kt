package gg.veyra.client.cosmetics.assets

import net.minecraft.resources.Identifier
import gg.veyra.VeyraConstants
import gg.veyra.client.lunar.LunarParticles
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.io.path.isRegularFile

/** The textures of Lunar's particles, which come with the bundles that play them or from the game itself. */
internal object ParticleTextures {
    /** Where bundles keep them. Older clients take the first texture of a bundle, so this sorts after the others. */
    const val FOLDER = "veyra_particles/"
    private const val GAME = "minecraft:"
    private const val MAX_SIZE = 4096
    private const val MAX_BYTES = 8L * 1024 * 1024
    /** What Lunar's cutout shader drops. */
    private const val CUTOUT_ALPHA = 0.1 * 255

    private val logger = LoggerFactory.getLogger("${VeyraConstants.ID}/particles")

    /** In the order of [LunarParticles.TEXTURES]. */
    val ids: List<Identifier> = LunarParticles.TEXTURES.map { texture ->
        if (texture.name.startsWith(GAME)) game(texture.name.removePrefix(GAME))
        else Identifier.fromNamespaceAndPath(VeyraConstants.ID, "particles/${file(texture.name)}_${if (texture.cutout) "cutout" else "blend"}")
    }

    fun ready(index: Int): Boolean = LunarParticles.TEXTURES[index].name.startsWith(GAME) || RemoteTextures.isRegistered(ids[index])

    /** Loads those that the bundle in [dir] has and that no other bundle brought before. */
    fun load(dir: Path) {
        for ((index, texture) in LunarParticles.TEXTURES.withIndex()) {
            if (texture.name.startsWith(GAME)) continue
            val path = dir.resolve(FOLDER + file(texture.name) + ".png")
            if (!path.isRegularFile() || ready(index)) continue
            try {
                require(Files.size(path) <= MAX_BYTES) { "too large" }
                val image = Files.newInputStream(path).use(ImageIO::read) ?: error("not an image")
                require(image.width <= MAX_SIZE && image.height <= MAX_SIZE) { "too large" }
                val pixels = ByteArray(image.width * image.height * 4)
                for (i in 0 until image.width * image.height) {
                    val argb = image.getRGB(i % image.width, i / image.width)
                    val alpha = argb ushr 24
                    pixels[i * 4] = (argb shr 16).toByte()
                    pixels[i * 4 + 1] = (argb shr 8).toByte()
                    pixels[i * 4 + 2] = argb.toByte()
                    pixels[i * 4 + 3] = (if (!texture.cutout) alpha else if (alpha > CUTOUT_ALPHA) 255 else 0).toByte()
                }
                RemoteTextures.registerPixels(ids[index], image.width, image.height, pixels, keepOnReset = true)
            } catch (ex: Exception) {
                logger.warn("Could not load the particle texture {}", path, ex)
            }
        }
    }

    /** lunar:particles/textures/around.webp is around, and what has no extension is Lunar's copy of the game's old particle sheet. */
    private fun file(name: String): String {
        val file = name.substringAfterLast('/')
        return if (name.contains(':')) file.substringBeforeLast('.') else "default_$file"
    }

    private fun game(path: String): Identifier {
        //? if > 1.8.9 {
        val now = path.replace("textures/blocks/", "textures/block/").replace("textures/items/", "textures/item/")
            .replace("/grass_", "/grass_block_")
        return Identifier.fromNamespaceAndPath("minecraft", now)
        //?} else {
        /*return Identifier.fromNamespaceAndPath("minecraft", path)
        *///?}
    }
}
