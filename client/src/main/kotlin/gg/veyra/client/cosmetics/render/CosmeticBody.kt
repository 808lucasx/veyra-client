package gg.veyra.client.cosmetics.render

import gg.veyra.client.VeyraCosmeticsConfig
import gg.veyra.client.cosmetics.CosmeticEquipment
import gg.veyra.client.cosmetics.runtime.AttachedCosmetic
import gg.veyra.client.cosmetics.signals.PlayerSignalRecord
import gg.veyra.client.cosmetics.signals.PlayerSignals
import gg.veyra.client.gui.preview.PlayerPreviewRenderer
import gg.veyra.client.gui.preview.PreviewTryOn
import gg.veyra.client.lunar.LunarRig
import gg.veyra.client.network.http.responses.BodySlot
import gg.veyra.client.render.PolyPlayerModel
import java.util.Collections
import java.util.WeakHashMap

//? if > 1.8.9 {
import net.minecraft.client.Minecraft
import net.minecraft.client.player.AbstractClientPlayer
//?} else {
/*import net.minecraft.client.entity.living.player.ClientPlayerEntity
*///?}

/** Hides the parts of the player a Lunar cosmetic replaces, and the outer skin layer under the ones it covers. */
object CosmeticBody {
    private const val COVER_SHIFT = 6
    private const val WHOLE = (1 shl COVER_SHIFT) - 1
    private val SLOTS = BodySlot.entries

    /** The models whose head is hidden now. */
    private val headless: MutableSet<PolyPlayerModel> = Collections.newSetFromMap(WeakHashMap())

    /** The model an emote has just posed for a body of its own. */
    private var replaced: PolyPlayerModel? = null

    /** The models whose player is drawn by an emote now. */
    private val emoting: MutableSet<PolyPlayerModel> = Collections.newSetFromMap(WeakHashMap())

    /** Hides the whole player in the pose being set, because an emote draws it. */
    internal fun replace(model: PolyPlayerModel) {
        replaced = model
        emoting += model
    }

    /** Set while the arm of the first-person view is posed, which only some cosmetics are drawn on. */
    @JvmField
    var firstPerson = false

    /** Whether a Lunar definition lets [cosmetic] be seen on a player doing what [signals] say. */
    internal fun shows(cosmetic: AttachedCosmetic, signals: PlayerSignalRecord, model: PolyPlayerModel): Boolean {
        val lunar = cosmetic.scene.lunar ?: return true
        return (lunar.shownInEmotes || !signals.flag(PlayerSignals.IS_EMOTING) && model !in emoting) && !lunar.hiddenBy(signals.armor)
    }

    /** Whether something in [equipment] is worn in place of a cape. */
    fun replacesCape(equipment: CosmeticEquipment, hidden: Set<BodySlot> = emptySet()): Boolean =
        equipment.equipped().any { it.cosmetic.scene.lunar?.replacesCape == true && it.cosmetic.slot !in hidden }

    private fun mask(equipment: CosmeticEquipment, hidden: Set<BodySlot>, signals: PlayerSignalRecord, model: PolyPlayerModel): Int {
        var mask = 0
        for (slot in SLOTS) {
            val cosmetic = equipment.get(slot)?.cosmetic ?: continue
            val lunar = cosmetic.scene.lunar ?: continue
            if (slot in hidden || !shows(cosmetic, signals, model)) continue
            if (firstPerson && !FirstPersonHands.onArm(cosmetic, true) && !FirstPersonHands.onArm(cosmetic, false)) continue
            mask = mask or lunar.hides or (lunar.covers() shl COVER_SHIFT)
        }
        return mask
    }

    //? if > 1.8.9 {
    @JvmStatic
    fun hide(entityId: Int, model: PolyPlayerModel) {
        val player = Minecraft.getInstance().level?.getEntity(entityId) as? AbstractClientPlayer
        val equipment = PlayerPreviewRenderer.previewEquipment(entityId) ?: cosmeticEquipmentOf(player)
        if (equipment == null || equipment.equipped().isEmpty()) return apply(model, 0)
        val signals = PreviewTryOn.lobbySignals(player) ?: player?.let(::signalsOf) ?: PlayerSignals.NEUTRAL
        apply(model, mask(equipment, player?.let { hiddenSlotsFor(it) }.orEmpty(), signals, model))
    }

    /** Whether the player wears something in place of a cape. */
    @JvmStatic
    fun replacesCape(entityId: Int): Boolean {
        val player = Minecraft.getInstance().level?.getEntity(entityId) as? AbstractClientPlayer
        val equipment = PlayerPreviewRenderer.previewEquipment(entityId) ?: cosmeticEquipmentOf(player) ?: return false
        return replacesCape(equipment, player?.let { hiddenSlotsFor(it) }.orEmpty())
    }

    /** Whether the sleeve of a first-person arm is under a cosmetic. */
    @JvmStatic
    fun coversSleeve(right: Boolean): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        val equipment = cosmeticEquipmentOf(player) ?: return false
        val part = if (right) LunarRig.RIGHT_ARM else LunarRig.LEFT_ARM
        return SLOTS.any { slot ->
            val cosmetic = equipment.get(slot)?.cosmetic
            cosmetic != null && FirstPersonHands.onArm(cosmetic, right) && VeyraCosmeticsConfig.isVisible(slot, player.uuid) &&
                (cosmetic.scene.lunar?.covers() ?: 0) and part != 0
        }
    }

    //? if >= 1.21.4 {
    private fun signalsOf(player: AbstractClientPlayer): PlayerSignalRecord = PlayerSignals.sample(player, 1f)
    //?} else {
    /*private fun signalsOf(player: AbstractClientPlayer): PlayerSignalRecord = PlayerSignals.sample(player)
    *///?}
    //?} else {
    /*@JvmStatic
    fun hide(player: ClientPlayerEntity, model: PolyPlayerModel) {
        val equipment = (player as? gg.veyra.client.cosmetics.access.PlayerCosmeticsAccess)?.`veyra$cosmeticEquipment`()
        if (equipment == null || equipment.equipped().isEmpty()) return apply(model, 0)
        apply(model, mask(equipment, hiddenSlotsFor(player), PreviewTryOn.lobbySignals(player) ?: PlayerSignals.sample(player), model))
    }

    @JvmStatic
    fun replacesCape(player: ClientPlayerEntity): Boolean {
        val equipment = (player as? gg.veyra.client.cosmetics.access.PlayerCosmeticsAccess)?.`veyra$cosmeticEquipment`() ?: return false
        return replacesCape(equipment, hiddenSlotsFor(player))
    }

    /** For a preview that has no player. */
    fun hide(equipment: CosmeticEquipment, model: PolyPlayerModel) = apply(model, mask(equipment, emptySet(), PreviewTryOn.previewSignals(), model))
    *///?}

    private fun apply(model: PolyPlayerModel, worn: Int) {
        val whole = replaced === model
        replaced = null
        if (!whole) emoting.remove(model)
        val mask = if (whole) WHOLE else worn
        // vanilla sets every part again for each pose, except the head
        if (headless.remove(model)) model.head.visible = true
        val bases = arrayOf(model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg)
        //? if = 1.8.9
        //for (part in bases.indices) (bases[part] as gg.veyra.client.cosmetics.access.ModelPartScaleAccess).`veyra$setReplaced`(mask and (1 shl part) != 0)
        if (mask == 0) return
        if (mask and LunarRig.HEAD != 0 && model.head.visible) headless.add(model)
        val layers = arrayOf(model.hat, model.jacket, model.rightSleeve, model.leftSleeve, model.rightPants, model.leftPants)
        for (part in bases.indices) {
            val replaced = mask and (1 shl part) != 0
            if (replaced) bases[part].visible = false
            if (replaced || mask and (1 shl part + COVER_SHIFT) != 0) layers[part].visible = false
        }
    }
}
