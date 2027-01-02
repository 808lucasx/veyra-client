package gg.veyra.client.gui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import gg.veyra.client.VeyraClient
import gg.veyra.client.cosmetics.BillingService
import gg.veyra.client.cosmetics.CosmeticCatalog
import gg.veyra.client.cosmetics.cosmeticCatalogueKey
import gg.veyra.client.cosmetics.CosmeticLoadProgress
import gg.veyra.client.cosmetics.CosmeticStore
import gg.veyra.client.cosmetics.MojangCapeService
import gg.veyra.client.cosmetics.colors.ColourSaves
import gg.veyra.client.gui.wardrobe.CartEntry
import gg.veyra.client.gui.wardrobe.CosmeticsLoadingScreen
import gg.veyra.client.gui.lobbyshell.rememberOnlineConsent
import gg.veyra.client.gui.wardrobe.MinecraftCapesOnlyScreen
import gg.veyra.client.gui.wardrobe.WardrobeShell
import gg.veyra.client.gui.wardrobe.cartName
import gg.veyra.client.gui.wardrobe.checkoutFailureMessage
import gg.veyra.client.gui.wardrobe.checkoutSuccessMessage
import gg.veyra.client.gui.wardrobe.coloursSaving
import gg.veyra.client.gui.wardrobe.cosmeticCartKey
import gg.veyra.client.gui.wardrobe.equip
import gg.veyra.client.gui.wardrobe.rememberCosmeticItems
import gg.veyra.client.gui.wardrobe.selectAuraColor
import gg.veyra.client.gui.wardrobe.selectedVariantId
import gg.veyra.client.gui.wardrobe.toCartEntry
import gg.veyra.client.gui.wardrobe.unequip
import gg.veyra.client.network.http.responses.CosmeticGroupKey
import gg.veyra.client.utils.ClientPlatform

@Composable
internal fun VeyraCosmeticsScreen() {
    var consent by rememberOnlineConsent()
    if (!consent) {
        MinecraftCapesOnlyScreen { consent = true }
        return
    }
    val wardrobeKey = cosmeticCatalogueKey()
    var loadState by remember(wardrobeKey) { mutableStateOf(CosmeticLoadProgress.snapshot()) }
    var metadataReady by remember(wardrobeKey) { mutableStateOf(CosmeticCatalog.hasWardrobeMetadata()) }
    LaunchedEffect(wardrobeKey) {
        VeyraClient.refreshCosmeticsIfNeeded()
        while (true) {
            loadState = CosmeticLoadProgress.snapshot()
            metadataReady = CosmeticCatalog.hasWardrobeMetadata()
            if (metadataReady) break
            delay(100L)
        }
    }
    if (!metadataReady) {
        CosmeticsLoadingScreen(
            state = loadState,
            onRetry = {
                VeyraClient.refreshCosmetics()
                loadState = CosmeticLoadProgress.snapshot()
            },
        )
        return
    }
    var refreshKey by remember { mutableIntStateOf(0) }
    var manualRefreshKey by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    val cart = remember { mutableStateListOf<CartEntry>() }
    val allItems = rememberCosmeticItems(refreshKey)
    val ownedIds = remember(refreshKey) { CosmeticCatalog.ownedIds() }
    val variantPicks = remember { mutableStateMapOf<CosmeticGroupKey, Int>() }
    var auraColor by remember { mutableStateOf(CosmeticCatalog.getParticleColor(ClientPlatform.localPlayerUuid())) }
    LaunchedEffect(refreshKey) {
        auraColor = CosmeticCatalog.getParticleColor(ClientPlatform.localPlayerUuid())
    }

    LaunchedEffect(Unit) {
        VeyraClient.refreshCosmeticsIfNeeded()
        while (true) {
            delay(1_500L)
            refreshKey++
        }
    }

    var checkoutPending by remember { mutableStateOf(false) }

    fun checkout(productIds: List<String>, claimed: Boolean = false) {
        if (checkoutPending && !claimed) return
        if (productIds.isEmpty()) {
            checkoutPending = false
            status = "Nothing purchasable in your cart yet."
            return
        }
        checkoutPending = true
        status = "Opening checkout..."
        VeyraClient.SCOPE.launch {
            val result = BillingService.checkoutAndOpen(productIds)
            ClientPlatform.runOnMain {
                checkoutPending = false
                status = result.fold(
                    onSuccess = ::checkoutSuccessMessage,
                    onFailure = ::checkoutFailureMessage,
                )
                if (result.getOrNull() == BillingService.CheckoutOutcome.Completed) cart.removeAll { it.storeProductId in productIds }
            }
        }
    }

    WardrobeShell(
        items = allItems,
        ownedIds = ownedIds,
        cart = cart,
        status = status,
        variantPicks = variantPicks,
        auraColor = auraColor,
        historyReloadKey = manualRefreshKey,
        onStatus = { status = it },
        onRefresh = {
            VeyraClient.refreshCosmetics()
            VeyraClient.SCOPE.launch { MojangCapeService.refresh() }
            refreshKey++
            manualRefreshKey++
            status = "Refreshing cosmetic data..."
        },
        onPreviewAuraColor = { color ->
            auraColor = color
            CosmeticCatalog.previewParticleColor(ClientPlatform.localPlayerUuid(), color)
        },
        onSelectAuraColor = { color ->
            if (selectAuraColor(color) { status = it }) auraColor = color
        },
        onSelectVariant = { key, variantId ->
            val item = allItems.firstOrNull { it.key == key && it.variants.any { variant -> variant.id == variantId } }
            if (item != null && coloursSaving(item)) {
                status = ColourSaves.STILL_SAVING
            } else {
                variantPicks[key] = variantId
                if (item != null && item.equipped && item.equippedVariantId != variantId) {
                    status = "Equipping ${item.name}..."
                    equip(item, variantId) {
                        refreshKey++
                        status = it
                    }
                }
            }
        },
        onEquip = { item ->
            val variantId = selectedVariantId(item, variantPicks)
            if (item.equipped && variantId == item.equippedVariantId) {
                status = "Unequipping ${item.name}..."
                unequip(item, variantId) {
                    refreshKey++
                    status = it
                }
            } else if (variantId == null) {
                status = "${item.name} has no variant to equip."
            } else {
                status = "Equipping ${item.name}..."
                equip(item, variantId) {
                    refreshKey++
                    status = it
                }
            }
        },
        onAddToCart = { info, variant ->
            val key = cosmeticCartKey(variant.id)
            val label = info.cartName(variant)
            if (variant.id in ownedIds) {
                status = "You already own $label."
            } else if (cart.any { it.key == key }) {
                status = "$label is already in your cart."
            } else {
                status = "Adding $label to cart..."
                VeyraClient.SCOPE.launch {
                    val view = CosmeticStore.view(variant.id).getOrNull()
                    ClientPlatform.runOnMain {
                        val priceId = view?.storeProductId
                        if (priceId.isNullOrBlank()) {
                            status = "$label isn't purchasable yet."
                        } else if (cart.none { it.key == key }) {
                            cart += info.toCartEntry(variant, priceId)
                            status = "$label added to cart."
                        }
                    }
                }
            }
        },
        onBuyNow = { info, variant ->
            val label = info.cartName(variant)
            if (variant.id in ownedIds) {
                status = "You already own $label."
            } else if (!checkoutPending) {
                checkoutPending = true
                status = "Opening checkout..."
                VeyraClient.SCOPE.launch {
                    val priceId = CosmeticStore.view(variant.id).getOrNull()?.storeProductId
                    if (priceId.isNullOrBlank()) {
                        ClientPlatform.runOnMain {
                            checkoutPending = false
                            status = "$label isn't purchasable yet."
                        }
                    } else {
                        ClientPlatform.runOnMain { checkout(listOf(priceId), claimed = true) }
                    }
                }
            }
        },
        onBuyBundle = { bundle ->
            val priceId = bundle.storeProductId
            if (priceId.isNullOrBlank()) status = "${bundle.name} isn't purchasable yet." else checkout(listOf(priceId))
        },
        onRemoveFromCart = { key -> cart.removeAll { it.key == key } },
        onCheckout = { checkout(cart.mapNotNull { it.storeProductId }) },
    )
}
