@file:OptIn(ExperimentalDesignUiApi::class)

package gg.veyra.client.gui.marketplace

import gg.veyra.client.gui.wardrobe.rememberWornFraming
import gg.veyra.client.gui.wardrobe.rememberShowsBack
import org.polyfrost.design.ui.ExperimentalDesignUiApi
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.polyfrost.design.ui.a11y.Motion
import org.polyfrost.design.ui.components.SurfaceKind
import org.polyfrost.design.ui.components.themedSurface
import org.polyfrost.design.ui.theme.PolyTheme
import gg.veyra.client.cosmetics.CosmeticAssetCache
import gg.veyra.client.cosmetics.CosmeticCatalog
import gg.veyra.client.cosmetics.MojangCapeService
import gg.veyra.client.gui.preview.PlayerPreview
import gg.veyra.client.gui.preview.PlayerPreviewSource
import gg.veyra.client.gui.preview.PreviewRotation
import gg.veyra.client.gui.preview.PreviewTryOn
import gg.veyra.client.gui.wardrobe.BACK_YAW_DEG
import gg.veyra.client.gui.wardrobe.EnsureEmoteLoaded
import gg.veyra.client.gui.wardrobe.FRONT_YAW_DEG
import gg.veyra.client.gui.wardrobe.PreviewFraming
import gg.veyra.client.gui.wardrobe.OwnershipBadge
import gg.veyra.client.gui.wardrobe.ResetRotationButton
import gg.veyra.client.gui.wardrobe.TryInfo
import gg.veyra.client.gui.wardrobe.TryOnBar
import gg.veyra.client.gui.wardrobe.isPreviewAssetLoaded
import gg.veyra.client.gui.wardrobe.outfitPreviewSource
import gg.veyra.client.gui.wardrobe.rememberLocalSkinSlim
import gg.veyra.client.gui.wardrobe.rememberPreviewBonuses
import gg.veyra.client.network.http.responses.BodySlot
import kotlin.math.abs

private const val TURN_MILLIS = 300
private const val FULL_TURN = 360f
private const val HALF_TURN = 180f
private const val BODY_ANCHOR = 0.5f
private const val HAT_ANCHOR = 0.56f
private const val MIN_MODEL_SCALE = 0.37f
private const val MAX_MODEL_SCALE = 0.44f
private const val WIDTH_ROOM = 0.96f
private const val BODY_KEEP = 0.62f
private const val EDGE_FADE = 0.07f
private const val WIDE = 100f

private class Look(val source: PlayerPreviewSource, val reach: SideReach, val ids: Collection<Int>)

private val EDGE_FADE_BRUSH = Brush.horizontalGradient(
    0f to Color.Transparent,
    EDGE_FADE to Color.White,
    1f - EDGE_FADE to Color.White,
    1f to Color.Transparent,
)

@Composable
private fun rememberLook(wanted: Map<BodySlot, Int>, yawDeg: Float): Look {
    var worn by remember { mutableStateOf(emptyMap<BodySlot, Int>()) }
    val slim = rememberLocalSkinSlim()
    LaunchedEffect(wanted, slim, CosmeticCatalog.version) {
        val resolved = wanted.mapValues { CosmeticCatalog.resolveVariantForSkin(it.value, slim) }
        worn = resolved
        resolved.forEach { (slot, id) ->
            if (!isPreviewAssetLoaded(id, slot == BodySlot.Cape, slot == BodySlot.Pet)) CosmeticAssetCache.ensureCosmeticLoaded(id)
        }
    }
    val installs = CosmeticAssetCache.installs
    val textures = MojangCapeService.textureVersion
    return remember(worn, installs, textures, yawDeg) {
        val reach = typicalReach(worn.values.mapNotNull(CosmeticAssetCache::getAttachedCosmetic), yawDeg)
        Look(outfitPreviewSource(worn, MojangCapeService.localCapeTexture()), reach, worn.values)
    }
}

@Composable
internal fun TryOnPreview(state: MarketplaceState, tryInfo: TryInfo, tryOn: PreviewTryOn, modifier: Modifier) {
    val facing = state.facing
    val facingId = state.fitting.values.firstOrNull { it.info.type == facing }?.variantId
    val targetYaw = if (rememberShowsBack(facing, facingId)) BACK_YAW_DEG else FRONT_YAW_DEG
    val rotation = remember { PreviewRotation(targetYaw) }
    val wanted = state.look + state.fitting.mapValues { it.value.variantId }
    val look = rememberLook(wanted, targetYaw)
    val emote = state.previewEmote
    EnsureEmoteLoaded(emote?.id)
    val source = remember(look.source, emote) { (look.source as? PlayerPreviewSource.Override)?.copy(emote = emote) ?: look.source }
    val bonuses = rememberPreviewBonuses(look.ids)
    LaunchedEffect(tryOn, bonuses) { tryOn.bonuses = bonuses }
    LaunchedEffect(targetYaw) {
        if (rotation.userRotated) return@LaunchedEffect
        val start = rotation.yaw
        val delta = ((targetYaw - start) % FULL_TURN + FULL_TURN + HALF_TURN) % FULL_TURN - HALF_TURN
        animate(0f, 1f, animationSpec = Motion.spec(tween(TURN_MILLIS))) { progress, _ ->
            if (!rotation.userRotated) rotation.yaw = start + delta * progress
        }
    }
    BoxWithConstraints(
        modifier.themedSurface(SurfaceKind.Card, PolyTheme.shape(16.dp), glass = false),
    ) {
        val reach = if (rotation.userRotated) look.reach.centered() else look.reach
        val widest = (maxWidth.value * WIDTH_ROOM / (maxHeight.value * reach.span)).coerceIn(MIN_MODEL_SCALE, MAX_MODEL_SCALE)
        val usual = PreviewFraming(targetYaw, widest, if (BodySlot.Hat in wanted) HAT_ANCHOR else BODY_ANCHOR)
        // the width is seen to above
        val framing = rememberWornFraming(source, usual, WIDE)
        val modelScale = framing.modelScale
        val blockSize = maxHeight.value * modelScale
        val limit = (maxWidth.value / 2f - blockSize * BODY_KEEP).coerceAtLeast(0f)
        val shift = ((reach.left - reach.right) / 2f * blockSize).coerceIn(-limit, limit)
        val frame = DpSize(maxWidth + (abs(shift) * 2f).dp, maxHeight)
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(EDGE_FADE_BRUSH, blendMode = BlendMode.DstIn)
                },
        ) {
            PlayerPreview(
                Modifier
                    .align(Alignment.Center)
                    .offset(x = shift.dp)
                    .requiredSize(frame),
                source = source,
                autoSpin = false,
                modelScale = modelScale,
                verticalAnchor = framing.verticalAnchor,
                initialYaw = FRONT_YAW_DEG,
                live = true,
                rotation = rotation,
                fadeEdges = false,
                tryOn = tryOn,
            )
        }
        state.selectedItem?.let { info ->
            OwnershipBadge(state.variant(info).id in state.ownedIds, info.createdAt, Modifier.padding(12.dp))
        }
        ResetRotationButton(rotation) {
            rotation.userRotated = false
            rotation.yaw = targetYaw
            rotation.pitch = 0f
        }
        TryOnBar(tryInfo, tryOn, Modifier.align(Alignment.BottomCenter).padding(12.dp))
    }
}
