package gg.veyra.client.gui.panorama

//? if >= 1.21.11 {
import net.minecraft.client.renderer.texture.MipmapStrategy
import net.minecraft.client.renderer.texture.TextureContents
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection
import net.minecraft.resources.Identifier
import net.minecraft.server.packs.resources.ResourceManager
import gg.veyra.client.render.NativeImage
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
//?}
//? if >= 26.4 {
/*import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.CubemapTextureProvider
*///?} else if >= 1.21.11 {
import net.minecraft.client.renderer.texture.CubeMapTexture
//?}

//? if >= 26.4 {
/*internal class DiskCubeMapTexture(private val dir: Path) : CubemapTextureProvider() {
    private var preloaded: TextureContents? = null

    /** Reads the faces now so a broken pack fails here instead of showing the missing texture. */
    fun preload() {
        preloaded?.close()
        preloaded = loadFaces(dir, Minecraft.getInstance().resourceManager)
    }

    override fun prepareState(resourceManager: ResourceManager, identifier: Identifier): TextureContents {
        preloaded?.let {
            preloaded = null
            return it
        }
        return loadFaces(dir, resourceManager)
    }
}
*///?} else if >= 1.21.11 {
internal class DiskCubeMapTexture(id: Identifier, private val dir: Path) : CubeMapTexture(id) {
    override fun loadContents(resourceManager: ResourceManager): TextureContents = loadFaces(dir, resourceManager)
}
//?} else {
/*internal class DiskCubeMapTexture
*///?}

//? if >= 1.21.11 {
private val FACE_ORDER = intArrayOf(1, 3, 5, 4, 0, 2)

private fun loadFaces(dir: Path, resourceManager: ResourceManager): TextureContents {
    CustomPanorama.refreshPackOverride(resourceManager)
    var stacked: NativeImage? = null
    var width = 0
    var height = 0

    try {
        FACE_ORDER.forEachIndexed { slot, face ->
            readFace(dir, face).use { image ->
                if (slot == 0) {
                    width = image.width
                    height = image.height
                    if (width != height) {
                        throw IOException("Panorama face $face is ${width}x$height, expected a square texture")
                    }
                    stacked = NativeImage(width, height * FACE_ORDER.size, false)
                } else if (image.width != width || image.height != height) {
                    throw IOException(
                        "Panorama face $face is ${image.width}x${image.height}, expected ${width}x$height",
                    )
                }
                image.copyRect(stacked!!, 0, 0, 0, slot * height, width, height, false, true)
            }
        }
    } catch (t: Throwable) {
        stacked?.close()
        throw t
    }

    return TextureContents(stacked!!, TextureMetadataSection(true, false, MipmapStrategy.MEAN, 0.0f))
}

private fun readFace(dir: Path, index: Int): NativeImage =
    Files.newInputStream(dir.resolve("panorama_$index.png")).use(NativeImage::read)
//?}
