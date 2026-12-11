package gg.veyra.client.utils

//? if >= 26.4 {
/*import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.GpuSampler
import com.mojang.renderpearl.api.textures.GpuTexture
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.renderer.texture.ExternalTextureProvider
import net.minecraft.client.renderer.texture.TextureHandle
import net.minecraft.client.renderer.texture.TextureManager
import net.minecraft.client.renderer.texture.TextureResources
import net.minecraft.resources.Identifier
import java.util.function.Supplier

/**
 * 26.4 dropped vanilla's DynamicTexture for texture providers. This keeps its shape (an image the
 * caller edits, then uploads) so the rest of the client registers and releases textures as before.
 */
class DynamicTexture(label: Supplier<String>, image: NativeImage) : AutoCloseable {
    private var image: NativeImage? = image
    private var resources: TextureResources? = TextureResources.from2dImage(label, image)

    val pixels: NativeImage get() = checkNotNull(image) { "texture is closed" }
    val texture: GpuTexture get() = handle().texture()
    val textureView: GpuTextureView get() = handle().textureView()
    val sampler: GpuSampler get() = handle().sampler()

    internal fun handle(): TextureResources = checkNotNull(resources) { "texture is closed" }

    fun upload() {
        val target = resources ?: return
        image?.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), target.texture())
    }

    override fun close() {
        resources?.close()
        resources = null
        image?.close()
        image = null
    }
}

/** Vanilla never frees an external texture on release; this provider hands it back to its owner. */
private class OwnedTextureProvider(private val owner: DynamicTexture) : ExternalTextureProvider(owner.handle()) {
    override fun releaseTexture(texture: TextureHandle) = owner.close()
}

/** Registers [texture] under [id]; [TextureManager.release] closes it again. */
fun TextureManager.register(id: Identifier, texture: DynamicTexture) {
    registerProvider(id, OwnedTextureProvider(texture))
    // load it now: vanilla only releases textures that were loaded
    getTexture(id)
}
*///?}
