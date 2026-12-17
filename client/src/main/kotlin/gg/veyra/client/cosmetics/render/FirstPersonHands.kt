package gg.veyra.client.cosmetics.render

import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import gg.veyra.client.VeyraCosmeticsConfig
import gg.veyra.client.cosmetics.access.PlayerCosmeticsAccess
import gg.veyra.client.cosmetics.assets.RemoteTextures
import gg.veyra.client.cosmetics.runtime.AttachedCosmetic
import gg.veyra.client.cosmetics.signals.PlayerSignals
import gg.veyra.client.network.http.responses.BodySlot
import gg.veyra.client.pets.PetRenderHook
import gg.veyra.client.render.PoseStack

//? if > 1.8.9 {
import net.minecraft.client.model.geom.ModelPart
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.world.entity.player.Player
import gg.veyra.client.bedrock.render.BedrockAttachedModelRenderer
//?} else {
/*import net.minecraft.client.entity.living.player.ClientPlayerEntity
import net.minecraft.client.render.model.ModelPart
import gg.veyra.client.render.PlayerRenderContext
import net.minecraft.entity.living.player.PlayerEntity
import gg.veyra.client.render.VertexConsumer
*///?}

//? if >= 1.21.10 {
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.world.entity.player.PlayerModelType
//?} elif > 1.8.9 {
/*import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.resources.PlayerSkin
*///?}

object FirstPersonHands {
    private const val RIGHT_HAND = 0x6a09e667f3bcc908L
    private const val LEFT_HAND = -0x4498517a7b3558c5L

    private val root = FloatArray(12)
    private var eventsFrame = -1
    private var events = 0

    private class Hand(val scene: CosmeticScene, val frame: Int, val row: Int, val texture: Identifier)

    private val SLOTS = BodySlot.entries

    internal fun owns(owner: Long, wearer: Long): Boolean =
        wearer == wearerId(owner, true) || wearer == wearerId(owner, false)

    internal fun breakRings(owner: Long) {
        CosmeticWearers.breakRings(wearerId(owner, true))
        CosmeticWearers.breakRings(wearerId(owner, false))
    }

    private fun wearerId(owner: Long, right: Boolean): Long = owner xor if (right) RIGHT_HAND else LEFT_HAND

    /** Whether [cosmetic] goes on this first-person arm. A Lunar definition can put it on the other arm than its slot's, or on both. */
    internal fun onArm(cosmetic: AttachedCosmetic, right: Boolean): Boolean {
        val lunar = cosmetic.scene.lunar
        val held = cosmetic.slot == BodySlot.RightHand || cosmetic.slot == BodySlot.LeftHand
        if (lunar != null) return (held && !lunar.thirdPersonOnly || lunar.firstPerson) && lunar.onArm(right)
        return cosmetic.slot == if (right) BodySlot.RightHand else BodySlot.LeftHand
    }

    private fun prepare(arm: ModelPart, right: Boolean): List<Hand> {
        val player = Minecraft.getInstance().player ?: return emptyList()
        if (!FirstPersonView.ownEyes()) return emptyList()
        val equipment = (player as? PlayerCosmeticsAccess)?.`veyra$cosmeticEquipment`() ?: return emptyList()
        var hands: MutableList<Hand>? = null
        for (slot in SLOTS) {
            val cosmetic = equipment.get(slot)?.cosmetic ?: continue
            if (!onArm(cosmetic, right) || !VeyraCosmeticsConfig.isVisible(slot, player.uuid)) continue
            val hand = prepare(cosmetic, arm, right) ?: continue
            hands = (hands ?: ArrayList(2)).apply { add(hand) }
        }
        return hands.orEmpty()
    }

    private fun prepare(cosmetic: AttachedCosmetic, arm: ModelPart, right: Boolean): Hand? {
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return null
        if (cosmetic.scene.isEmpty || !RemoteTextures.isRegistered(cosmetic.texture)) return null
        CosmeticWearers.begin()
        val owner = CosmeticWearers.wearerId(player.uuid)
        val wearer = CosmeticWearers.track(wearerId(owner, right), entityId(player), 0.0, false)
        wearer.firstPerson = true
        wearer.hand = true
        val partialTick = FirstPersonEffects.partialTick(mc)
        FirstPersonEffects.place(player, partialTick, root)
        val signals = PlayerSignals.sample(player, partialTick)
        if (eventsFrame != CosmeticWearers.frame) {
            eventsFrame = CosmeticWearers.frame
            events = signals.events(PlayerSignals.READER_HANDS)
        }
        val row = cosmetic.scene.addArm(wearer, arm, right, signals, events, age(player) + partialTick, root, isSlim(player))
        if (row < 0) return null
        return Hand(cosmetic.scene, CosmeticWearers.frame, row, CosmeticRenderer.texture(wearer, cosmetic, player.uuid))
    }

    //? if > 1.8.9 {
    private fun entityId(player: Player): Int = player.id

    private fun age(player: Player): Float = player.tickCount.toFloat()

    //? if >= 1.21.10 {
    private fun isSlim(player: AbstractClientPlayer): Boolean = player.skin.model() == PlayerModelType.SLIM
    //?} else {
    /*private fun isSlim(player: AbstractClientPlayer): Boolean = player.skin.model() == PlayerSkin.Model.SLIM
    *///?}
    //?} else {
    /*private fun entityId(player: PlayerEntity): Int = player.networkId

    private fun age(player: PlayerEntity): Float = player.ticks.toFloat()

    private fun isSlim(player: ClientPlayerEntity): Boolean = player.modelType == PlayerRenderContext.SLIM_MODEL
    *///?}

    //? if >= 1.21.10 {
    @JvmStatic
    fun submit(poseStack: PoseStack, collector: SubmitNodeCollector, light: Int, arm: ModelPart, right: Boolean) {
        PetRenderHook.submitFirstPerson(poseStack, collector, light, arm, right)
        for (hand in prepare(arm, right)) {
            collector.submitCustomGeometry(poseStack, BedrockAttachedModelRenderer.renderType(hand.texture, RemoteTextures.isTranslucent(hand.texture))) { pose, buffer ->
                hand.scene.emit(hand.frame, hand.row, pose, buffer, light, OverlayTexture.NO_OVERLAY, -1)
            }
        }
    }
    //?} elif > 1.8.9 {
    /*@JvmStatic
    fun render(poseStack: PoseStack, buffers: MultiBufferSource, light: Int, arm: ModelPart, right: Boolean) {
        PetRenderHook.renderFirstPerson(poseStack, buffers, light, arm, right)
        for (hand in prepare(arm, right)) {
            val buffer = buffers.getBuffer(BedrockAttachedModelRenderer.renderType(hand.texture, RemoteTextures.isTranslucent(hand.texture)))
            hand.scene.emit(hand.frame, hand.row, poseStack.last(), buffer, light, OverlayTexture.NO_OVERLAY, -1)
        }
    }
    *///?} else {
    /*private val identity = PoseStack()

    @JvmStatic
    fun render(player: PlayerEntity, arm: ModelPart, right: Boolean) {
        PetRenderHook.renderFirstPerson(player, arm, right)
        val hands = prepare(arm, right)
        if (hands.isEmpty()) return
        val partialTick = FirstPersonEffects.partialTick(Minecraft.getInstance())
        val light = if (player.isOnFire) FULL_BRIGHT else player.getLightLevel(partialTick)
        for (hand in hands) {
            VertexConsumer.draw(hand.texture, RemoteTextures.isTranslucent(hand.texture)) { buffer ->
                hand.scene.emit(hand.frame, hand.row, identity.last(), buffer, light, 0, -1)
            }
        }
    }

    private const val FULL_BRIGHT = 0xF000F0
    *///?}
}
