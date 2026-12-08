//? if >= 1.21.10 {
package gg.veyra.client.cosmetics.render

import net.minecraft.client.model.player.PlayerModel

//? if >= 1.21.10 {
import net.minecraft.client.model.geom.EntityModelSet
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.entity.RenderLayerParent
import net.minecraft.client.renderer.entity.layers.CapeLayer
import net.minecraft.client.renderer.entity.state.AvatarRenderState
import net.minecraft.client.resources.model.EquipmentAssetManager
import gg.veyra.client.gui.preview.PlayerPreviewRenderer
import gg.veyra.client.render.PoseStack
//?}

class PreviewCapeLayer(
    parent: RenderLayerParent<AvatarRenderState, PlayerModel>,
    models: EntityModelSet,
    equipment: EquipmentAssetManager,
) : CapeLayer(parent, models, equipment) {
    override fun submit(
        pose: PoseStack,
        collector: SubmitNodeCollector,
        light: Int,
        state: AvatarRenderState,
        yRot: Float,
        xRot: Float,
    ) {
        if (PlayerPreviewRenderer.isDirectPreview()) super.submit(pose, collector, light, state, yRot, xRot)
    }
}
//?}
