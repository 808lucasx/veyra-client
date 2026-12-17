package gg.veyra.client.gui.wardrobe

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import gg.veyra.client.cosmetics.CosmeticAssetCache
import gg.veyra.client.cosmetics.CosmeticCatalog
import gg.veyra.client.cosmetics.CosmeticEquipment
import gg.veyra.client.cosmetics.runtime.AttachedCosmetic
import gg.veyra.client.gui.preview.PlayerPreviewSource
import gg.veyra.client.network.http.responses.BodySlot
import gg.veyra.client.network.http.responses.CosmeticType
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val SAMPLES = 6
private const val FACE_FLOATS = 12
private const val MODEL_SCALE = 0.9375f
private const val NECK_HEIGHT = 1.501f
/** Blocks above the player's feet that a preview's anchor stands for. */
private const val ANCHOR_HEIGHT = 0.9f
private const val MIN_FIT_SCALE = 0.2f
private const val SIDE_MARGIN = 0.12f
private const val HEIGHT_MARGIN = 0.05f
/** How far from the body's middle, in model blocks, its front and back are. */
private const val BODY_DEPTH = 0.125f
private const val BODY_REACH = 0.3f
private const val HEAD_HEIGHT = 0.5f
private const val WORN_SIDE_SHARE = 0.8f
private const val PLAYER_TOP = 1.95f
private const val PLAYER_REACH = 0.5f

/** How far what is shown reaches from the player's middle, and its heights above their feet, in blocks. */
internal class PreviewBounds(val side: Float, val bottom: Float, val top: Float) {
    fun with(other: PreviewBounds): PreviewBounds = PreviewBounds(max(side, other.side), min(bottom, other.bottom), max(top, other.top))

    companion object {
        val PLAYER = PreviewBounds(PLAYER_REACH, 0f, PLAYER_TOP)
    }
}

private inline fun AttachedCosmetic.faces(visit: (positions: FloatArray, at: Int, area: Float) -> Unit) {
    val seconds = scene.animationSeconds
    val samples = if (scene.hasAnimation && seconds > 0f) SAMPLES else 1
    for (sample in 0 until samples) {
        val positions = scene.restPositions(seconds * sample / samples)
        for (at in 0..positions.size - FACE_FLOATS step FACE_FLOATS) {
            val area = area(positions, at)
            // a bone that is scaled away leaves faces without a size
            if (area > 1e-7f && area.isFinite()) visit(positions, at, area)
        }
    }
}

/** The length of the cross product of a face's diagonals. */
private fun area(p: FloatArray, at: Int): Float {
    val ax = p[at + 6] - p[at]
    val ay = p[at + 7] - p[at + 1]
    val az = p[at + 8] - p[at + 2]
    val bx = p[at + 9] - p[at + 3]
    val by = p[at + 10] - p[at + 4]
    val bz = p[at + 11] - p[at + 5]
    val x = ay * bz - az * by
    val y = az * bx - ax * bz
    val z = ax * by - ay * bx
    return kotlin.math.sqrt(x * x + y * y + z * z)
}

private fun CosmeticEquipment.bounds(yawDeg: Float): PreviewBounds? {
    val yaw = Math.toRadians(yawDeg.toDouble())
    val across = cos(yaw).toFloat()
    val depth = sin(yaw).toFloat()
    var side = 0f
    var bottom = Float.MAX_VALUE
    var top = -Float.MAX_VALUE
    for ((cosmetic) in equipped()) {
        if (cosmetic.slot == BodySlot.Cape) continue
        cosmetic.faces { positions, at, _ ->
            for (i in at until at + FACE_FLOATS step 3) {
                side = max(side, abs(positions[i] * across + positions[i + 2] * depth) * MODEL_SCALE)
                // a render layer's Y points down from the neck
                val height = (NECK_HEIGHT - positions[i + 1]) * MODEL_SCALE
                bottom = min(bottom, height)
                top = max(top, height)
            }
        }
    }
    return if (top < bottom) null else PreviewBounds(side, bottom, top)
}

internal fun PlayerPreviewSource.equipment(): CosmeticEquipment? = when (this) {
    is PlayerPreviewSource.Override -> equipment
    PlayerPreviewSource.LocalLive -> CosmeticEquipment().apply {
        CosmeticCatalog.localEquipped().equipped.forEach { (slot, id) -> CosmeticAssetCache.getAttachedCosmetic(id)?.let { equip(it.copy(slot = slot)) } }
    }
}

/**
 * Zooms out and moves up or down as little as it takes to show all that [source] wears, and the [player] if asked for.
 * [aspect] is the width of the preview divided by its height.
 */
internal fun PreviewFraming.fit(source: PlayerPreviewSource?, aspect: Float = 1f, player: Boolean = false, faded: Boolean = true): PreviewFraming {
    val worn = source?.equipment()?.bounds(yawDeg) ?: return this
    val shown = if (player) worn.with(PreviewBounds.PLAYER) else worn
    val room = 0.5f - if (faded) SIDE_MARGIN else HEIGHT_MARGIN
    val scale = min(modelScale, min(room * aspect / max(shown.side, 0.01f), (1f - 2f * HEIGHT_MARGIN) / (shown.top - shown.bottom).coerceAtLeast(0.01f)))
        .coerceAtLeast(min(MIN_FIT_SCALE, modelScale))
    // zoom towards the height in the middle of the preview, then move only as far as needed
    val middle = ANCHOR_HEIGHT + (verticalAnchor - 0.5f) / modelScale
    val anchor = 0.5f + scale * (middle - ANCHOR_HEIGHT)
    val highest = anchor + scale * (ANCHOR_HEIGHT - shown.top)
    val lowest = anchor + scale * (ANCHOR_HEIGHT - shown.bottom)
    val move = when {
        highest < HEIGHT_MARGIN -> HEIGHT_MARGIN - highest
        lowest > 1f - HEIGHT_MARGIN -> max(1f - HEIGHT_MARGIN - lowest, HEIGHT_MARGIN - highest)
        else -> 0f
    }
    return PreviewFraming(yawDeg, scale, anchor + move)
}

/** [usual] zoomed out as far as all of [source] needs, player included. */
@Composable
internal fun rememberWornFraming(source: PlayerPreviewSource, usual: PreviewFraming, aspect: Float): PreviewFraming {
    val equipped = if (source == PlayerPreviewSource.LocalLive) CosmeticCatalog.localEquipped().equipped else null
    val installs = CosmeticAssetCache.installs
    return remember(source, equipped, installs, usual, aspect) { if (aspect > 0f) usual.fit(source, aspect, player = true) else usual }
}

/** Whether what [cosmeticId] adds is best seen from behind. */
@Composable
internal fun rememberShowsBack(type: CosmeticType?, cosmeticId: Int?): Boolean {
    val installs = CosmeticAssetCache.installs
    return remember(type, cosmeticId, installs) {
        showsBack(type, cosmeticId?.let(CosmeticAssetCache::getAttachedCosmetic)?.let { worn -> CosmeticEquipment().apply { equip(worn) } })
    }
}

/** Whether a cosmetic of this type is best seen from behind, which depends on what side of the body [equipment] has it. */
internal fun showsBack(type: CosmeticType?, equipment: CosmeticEquipment?): Boolean {
    val usual = type in BACK_VIEW_TYPES
    if (type != CosmeticType.Backpack && type != CosmeticType.Shoulder) return usual
    val slot = type.defaultSlot()
    var front = 0f
    var back = 0f
    var total = 0f
    for ((cosmetic) in equipment?.equipped().orEmpty()) {
        if (cosmetic.slot != slot) continue
        cosmetic.faces { positions, at, area ->
            val z = (positions[at + 2] + positions[at + 5] + positions[at + 8] + positions[at + 11]) / 4f
            total += area
            // what stands out beside or above the player can be seen from both sides
            val x = (positions[at] + positions[at + 3] + positions[at + 6] + positions[at + 9]) / 4f
            val y = (positions[at + 1] + positions[at + 4] + positions[at + 7] + positions[at + 10]) / 4f
            if (usual || (abs(x) < BODY_REACH && y > -HEAD_HEIGHT)) {
                if (z < -BODY_DEPTH) front += area else if (z > BODY_DEPTH) back += area
            }
        }
    }
    return when {
        total == 0f -> usual
        usual -> front < (front + back) * WORN_SIDE_SHARE || front == 0f
        else -> back > total * WORN_SIDE_SHARE
    }
}
