package gg.veyra.client.render

import gg.veyra.client.cosmetics.signals.PlayerSignalRecord
import gg.veyra.client.cosmetics.signals.PlayerSignals
import net.minecraft.resources.Identifier

//? if >= 1.21.4 {
import net.minecraft.client.renderer.entity.state.AvatarRenderState
import net.minecraft.client.renderer.entity.state.HumanoidRenderState
import net.minecraft.world.entity.player.PlayerModelType
//?}

//? if = 1.21.1 {
/*import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.client.resources.PlayerSkin
import gg.veyra.client.gui.preview.PlayerPreviewRenderer
import gg.veyra.client.gui.preview.PreviewTryOn
*///?}

//? if = 1.8.9 {
/*import net.minecraft.client.entity.living.player.ClientPlayerEntity
import gg.veyra.client.gui.preview.PreviewTryOn
*///?}

data class PlayerRenderContext(
    val ageInTicks: Float,
    val walkAnimationSpeed: Float,
    val isCrouching: Boolean,
    val isOnGround: Boolean,
    val isInWater: Boolean,
    val swimAmount: Float,
    val isInvisible: Boolean,
    val signals: PlayerSignalRecord = PlayerSignals.NEUTRAL,
    val walkAnimationDistance: Float = 0f,
    /** The player's skin, for cosmetics that wear it themselves. */
    val skin: Identifier? = null,
    val slim: Boolean = false,
) {
    companion object {
        //? if >= 1.21.4 {
        fun from(state: HumanoidRenderState): PlayerRenderContext = from(
            PlayerSignals.of(state),
            ageInTicks = state.ageInTicks,
            walkAnimationSpeed = state.walkAnimationSpeed,
            walkAnimationDistance = state.walkAnimationPos,
            swimAmount = state.swimAmount,
            isInvisible = state.isInvisible,
            skin = (state as? AvatarRenderState)?.skin?.body()?.texturePath(),
            slim = (state as? AvatarRenderState)?.skin?.model() == PlayerModelType.SLIM,
        )
        //?} elif = 1.21.1 {
        /*fun from(
            player: AbstractClientPlayer,
            partialTicks: Float,
            limbSwingAmount: Float,
            ageInTicks: Float,
        ): PlayerRenderContext = from(
            if (PlayerPreviewRenderer.isPreviewEntity(player)) PreviewTryOn.previewSignals() else PreviewTryOn.lobbySignals(player) ?: PlayerSignals.sample(player),
            ageInTicks = ageInTicks,
            walkAnimationSpeed = limbSwingAmount,
            walkAnimationDistance = player.walkAnimation.position(partialTicks),
            swimAmount = player.getSwimAmount(partialTicks),
            isInvisible = player.isInvisible,
            skin = player.skin.texture(),
            slim = player.skin.model() == PlayerSkin.Model.SLIM,
        )
        *///?} else {
        /*@JvmStatic
        fun from(
            player: ClientPlayerEntity,
            partialTicks: Float,
            limbSwingAmount: Float,
            ageInTicks: Float,
        ): PlayerRenderContext = from(
            PreviewTryOn.lobbySignals(player) ?: PlayerSignals.sample(player),
            ageInTicks = ageInTicks,
            walkAnimationSpeed = limbSwingAmount,
            walkAnimationDistance = player.walkAnimationProgress - player.walkAnimationSpeed * (1f - partialTicks),
            swimAmount = 0f,
            isInvisible = player.isInvisible,
            skin = player.skinTextureLocation,
            slim = player.modelType == SLIM_MODEL,
        )

        const val SLIM_MODEL = "slim"
        *///?}

        private fun from(
            signals: PlayerSignalRecord,
            ageInTicks: Float,
            walkAnimationSpeed: Float,
            walkAnimationDistance: Float,
            swimAmount: Float,
            isInvisible: Boolean,
            skin: Identifier?,
            slim: Boolean,
        ): PlayerRenderContext = PlayerRenderContext(
            ageInTicks = ageInTicks,
            walkAnimationSpeed = walkAnimationSpeed,
            isCrouching = signals.flag(PlayerSignals.IS_SNEAKING),
            isOnGround = signals.flag(PlayerSignals.IS_ON_GROUND),
            isInWater = signals.flag(PlayerSignals.IS_IN_WATER),
            swimAmount = swimAmount,
            isInvisible = isInvisible,
            signals = signals,
            walkAnimationDistance = walkAnimationDistance,
            skin = skin,
            slim = slim,
        )
    }
}
