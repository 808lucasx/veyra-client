package gg.veyra.client.nameplate.material

//? if >= 26.4 {
/*import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.rendertype.RenderType
import net.minecraft.client.renderer.rendertype.RenderTypes
import gg.veyra.client.nameplate.engine.NameplateAtlas
import gg.veyra.client.nameplate.render.NameplateDrawList

/**
 * Stands in for the GPU nameplate effect backend on 26.4, whose pipeline compilation it doesn't
 * support yet. Reporting no shader dialect makes nameplates take their no-effects path.
 */
object NameplateMaterialBackend : NameplatePackTarget {
    val dialect: Int = -1

    fun compile(shader: NameplateShader): Any = throw UnsupportedOperationException("Nameplate effects aren't available on this game version")

    fun release(program: Any) = Unit

    fun texture(label: String, width: Int, height: Int, rgba: ByteArray): Any =
        throw UnsupportedOperationException("Nameplate effects aren't available on this game version")

    fun releaseTexture(texture: Any) = Unit

    fun atlasRect(name: String, out: FloatArray): Boolean = false

    fun reload() = Unit

    fun vendor(): String = "unknown"

    fun api(): String = "unknown"

    fun endFrame() = Unit

    /** No additive pipeline here; additive images draw as ordinary text-layer images. */
    val additiveImages: RenderType get() = RenderTypes.text(NameplateAtlas.ID)

    @Suppress("UNUSED_PARAMETER", "LongParameterList")
    fun submit(
        collector: SubmitNodeCollector,
        order: Int,
        depthOrder: Int,
        pose: PoseStack,
        list: NameplateDrawList,
        index: Int,
        x: Float,
        y: Float,
        z: Float,
        light: Int,
        alpha: Float,
    ) = Unit

    override fun resolve(): Boolean = false

    override fun owns(pipeline: Any): Boolean = false
}
*///?}
