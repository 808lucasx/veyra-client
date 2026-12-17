package gg.veyra.client.cosmetics.render

import net.minecraft.resources.Identifier
import gg.veyra.client.cosmetics.CachedCape
import gg.veyra.client.cosmetics.CosmeticAssetCache

//? if > 1.8.9 {
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.player.Player
//?}
//? if >= 1.21.10 {
import net.minecraft.client.model.Model
import net.minecraft.client.renderer.SubmitNodeCollector
import gg.veyra.client.render.PoseStack
//?}
//? if >= 1.21.11 {
import net.minecraft.client.renderer.rendertype.RenderType
import net.minecraft.client.renderer.rendertype.RenderTypes
//?} elif > 1.8.9 {
/*import net.minecraft.client.renderer.RenderType
*///?}
//? if = 1.8.9 {
/*import net.minecraft.client.entity.living.player.ClientPlayerEntity
import net.minecraft.client.Minecraft
import net.minecraft.client.render.entity.PlayerRenderer
import net.minecraft.client.render.platform.GLX
import net.minecraft.client.render.platform.GlStateManager
import org.lwjgl.opengl.GL11
*///?}

/** Translucency and the full-bright glow overlay for Veyra capes drawn by the vanilla cape layer. */
object CapeLayers {
    private const val FULL_BRIGHT = 0xF000F0

    //? if > 1.8.9 {
    /** Vanilla draws capes solid, which shows the colour behind clear pixels, so Veyra capes always keep their alpha. */
    @JvmStatic
    fun capeType(texture: Identifier, cape: CachedCape): RenderType = CapeShaders.type(cape) ?:
        //? if >= 1.21.11 {
        if (cape.isTranslucent) RenderTypes.entityTranslucent(texture) else RenderTypes.entityCutout(texture)
        //?} else {
        /*if (cape.isTranslucent) RenderType.entityTranslucent(texture) else RenderType.entityCutout(texture)
        *///?}

    /** The shader cape that [type] draws. */
    @JvmStatic
    fun shaded(cape: CachedCape?, type: RenderType): CachedCape? = cape?.takeIf { it.shader != null && CapeShaders.type(it) === type }

    @JvmStatic
    fun shaderOverlay(cape: CachedCape?, player: Player?, overlay: Int): Int = if (cape == null) overlay else CapeShaders.overlay(cape, player)

    @JvmStatic
    fun shaderOverlay(cape: CachedCape?, entityId: Int, overlay: Int): Int =
        if (cape == null) overlay else shaderOverlay(cape, Minecraft.getInstance().level?.getEntity(entityId) as? Player, overlay)

    @JvmStatic
    fun glowType(cape: CachedCape?): RenderType? = cape?.glowTexture()?.let(AdditiveEffectTypes::get)
    //?}

    //? if >= 1.21.10 {
    @JvmStatic
    fun submitGlow(collector: SubmitNodeCollector, model: Model<*>, state: Any, pose: PoseStack, glow: RenderType, overlay: Int) {
        @Suppress("UNCHECKED_CAST")
        val target = model as Model<Any>
        //? if >= 26.3 {
        collector.order(1).submitModel(target, state, pose, glow, FULL_BRIGHT, overlay, 0)
        //?} else {
        /*collector.order(1).submitModel(target, state, pose, glow, FULL_BRIGHT, overlay, 0, null)
        *///?}
    }
    //?}

    //? if = 1.8.9 {
    /*private const val LIGHT_SPLIT = 65536

    @JvmStatic
    fun renderLegacy(texture: Identifier?, renderer: PlayerRenderer, player: ClientPlayerEntity, tickDelta: Float, draw: Runnable) =
        render(texture, player, renderer::bindTexture, { lightmap(player.getLightLevel(tickDelta)) }, draw)

    /** In a menu, which has no lightmap. */
    fun renderPreview(texture: Identifier, draw: Runnable) =
        render(texture, null, Minecraft.getInstance().textureManager::bind, null, draw)

    private fun render(texture: Identifier?, player: ClientPlayerEntity?, bind: (Identifier) -> Unit, relight: (() -> Unit)?, draw: Runnable) {
        val cape = texture?.let(CosmeticAssetCache::capeForTexture)
        if (cape != null && CapeShaders.draw(cape, player, draw)) {
            bind(texture)
        } else if (cape?.isTranslucent == true) {
            GlStateManager.enableBlend()
            // a menu's picture keeps its own alpha, which the world has no use for
            GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA)
            draw.run()
            GlStateManager.disableBlend()
        } else {
            draw.run()
        }
        val glow = cape?.glowTexture() ?: return
        bind(glow)
        GlStateManager.enableBlend()
        GlStateManager.disableAlphaTest()
        // fixed-function fog tints clear pixels toward the fog colour, so source alpha must gate the add
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE)
        GlStateManager.depthMask(false)
        if (relight != null) lightmap(FULL_BRIGHT) else GlStateManager.disableLighting()
        GlStateManager.color4f(1f, 1f, 1f, 1f)
        draw.run()
        if (relight != null) relight() else GlStateManager.enableLighting()
        GlStateManager.depthMask(true)
        GlStateManager.disableBlend()
        GlStateManager.enableAlphaTest()
    }

    private fun lightmap(light: Int) = GLX.multiTexCoord2f(GLX.GL_TEXTURE1, (light % LIGHT_SPLIT).toFloat(), (light / LIGHT_SPLIT).toFloat())
    *///?}
}
