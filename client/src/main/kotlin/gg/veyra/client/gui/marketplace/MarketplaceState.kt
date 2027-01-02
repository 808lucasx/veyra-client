package gg.veyra.client.gui.marketplace

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.VeyraConstants
import gg.veyra.client.cosmetics.StoreDiskCache
import gg.veyra.client.cosmetics.BillingService
import gg.veyra.client.cosmetics.BundleCatalog
import gg.veyra.client.cosmetics.CosmeticCatalog
import gg.veyra.client.cosmetics.CosmeticStore
import gg.veyra.client.cosmetics.fetchStorePages
import gg.veyra.client.gui.preview.PreviewEmote
import gg.veyra.client.gui.preview.PreviewEmotes
import gg.veyra.client.gui.wardrobe.CartEntry
import gg.veyra.client.gui.wardrobe.CosmeticVariantUi
import gg.veyra.client.gui.wardrobe.WardrobeEntry
import gg.veyra.client.gui.wardrobe.WardrobeSelection
import gg.veyra.client.gui.wardrobe.WardrobeSort
import gg.veyra.client.gui.wardrobe.cartName
import gg.veyra.client.gui.wardrobe.checkoutFailureMessage
import gg.veyra.client.gui.wardrobe.checkoutSuccessMessage
import gg.veyra.client.gui.wardrobe.cosmeticCartKey
import gg.veyra.client.gui.wardrobe.cosmeticItems
import gg.veyra.client.gui.wardrobe.equip
import gg.veyra.client.gui.wardrobe.fullyOwned
import gg.veyra.client.gui.wardrobe.ownerOf
import gg.veyra.client.gui.wardrobe.selectedStoreVariant
import gg.veyra.client.gui.wardrobe.sortedFor
import gg.veyra.client.gui.wardrobe.toCartEntry
import gg.veyra.client.gui.wardrobe.unequip
import gg.veyra.client.network.http.responses.BodySlot
import gg.veyra.client.network.http.responses.BundleInfo
import gg.veyra.client.network.http.responses.CosmeticStoreInfo
import gg.veyra.client.network.http.responses.CosmeticType
import gg.veyra.client.utils.ClientPlatform
import java.io.File

internal enum class MarketPhase { Loading, Ready, Failed }

internal enum class OwnershipFilter(val label: String) {
    All("All cosmetics"),
    Available("Not owned"),
    Owned("Owned"),
}

internal class MarketPiece(val info: CosmeticStoreInfo, val variantId: Int)

internal class MarketBundle(val info: BundleInfo, val label: String, val pieces: List<MarketPiece>)

internal val CosmeticType.pluralName: String
    get() = when (this) {
        CosmeticType.Aura, CosmeticType.Pet, CosmeticType.Emote -> "${displayName}s"
        else -> displayName
    }

internal fun String.titled(): String = replaceFirstChar { it.uppercase() }

private const val NEW_ROW = 4
private const val NEW_LABEL = "New"

internal object MarketplaceCart {
    val entries = mutableStateListOf<CartEntry>()
}

private object MarketplaceCatalog {
    var key: String? = null
    var items: List<CosmeticStoreInfo>? = null
    var bundle: MarketBundle? = null
    val disk = StoreDiskCache(File("${VeyraConstants.NAME}/cache/marketplace").toPath())
}

internal fun marketplaceCacheKey(): String = "${VeyraConfig.apiUrl.url.trimEnd('/')}|${ClientPlatform.localPlayerUuid()}"

internal class MarketplaceState(private val cacheKey: String = marketplaceCacheKey(), val retry: () -> Unit = {}) {
    private val initialItems = MarketplaceCatalog.items.takeIf { MarketplaceCatalog.key == cacheKey }
    var phase by mutableStateOf(if (initialItems != null) MarketPhase.Ready else MarketPhase.Loading)
        private set
    var items by mutableStateOf(initialItems.orEmpty())
        private set
    var refreshing by mutableStateOf(false)
        private set
    var refreshFailed by mutableStateOf(false)
        private set
    var catalogueComplete by mutableStateOf(initialItems != null)
        private set
    var ownedIds by mutableStateOf(CosmeticCatalog.ownedIds())
        private set
    var look by mutableStateOf(CosmeticCatalog.localEquipped().equipped)
        private set
    var locker by mutableStateOf(cosmeticItems())
        private set
    var bundle by mutableStateOf(MarketplaceCatalog.bundle.takeIf { MarketplaceCatalog.key == cacheKey })
        private set
    var facing by mutableStateOf<CosmeticType?>(null)
        private set
    var selection by mutableStateOf<WardrobeSelection?>(null)
        private set
    var previewEmote by mutableStateOf<PreviewEmote?>(null)
        private set

    var query by mutableStateOf("")
    var theme by mutableStateOf<String?>(null)
    var ownership by mutableStateOf(OwnershipFilter.All)
    var sort by mutableStateOf(WardrobeSort.Popular)
    var notice by mutableStateOf<String?>(null)
    var showCart by mutableStateOf(false)
    var showRedeem by mutableStateOf(false)
    private var checkoutPending = false
    private var equipPending = false
    private var emote = CosmeticCatalog.selectedEmoteId()

    init {
        pruneOwned()
    }

    val variantPicks = mutableStateMapOf<Int, Int>()
    val fitting = mutableStateMapOf<BodySlot, MarketPiece>()
    val cart get() = MarketplaceCart.entries

    val activeFilters: Int
        get() = listOf(theme != null, ownership != OwnershipFilter.All, sort != WardrobeSort.Popular).count { it }

    val selectedItem: CosmeticStoreInfo?
        get() = (selection as? WardrobeSelection.Shop)?.let { picked -> items.firstOrNull { it.id == picked.infoId } }

    val selectedBundle: MarketBundle?
        get() = bundle?.takeIf { selection == WardrobeSelection.Bundle(it.info.id) }

    val narrowed: Boolean
        get() = theme != null || ownership != OwnershipFilter.All || query.isNotBlank()

    val entries: List<WardrobeEntry> by derivedStateOf {
        val shown = visible()
        buildList {
            if (!narrowed && items.isNotEmpty()) {
                addFeaturedRow()
            }
            CosmeticType.entries.forEach { type -> addSection(type.pluralName, shown.filter { it.type == type }, type.serializedName) }
        }
    }

    private fun MutableList<WardrobeEntry>.addFeaturedRow() {
        val current = bundle
        add(WardrobeEntry.Divider(NEW_LABEL, anchor = true))
        if (current != null) add(WardrobeEntry.Bundle(current.info))
        addAll(shopEntries(items.sortedFor(WardrobeSort.Newest).take(if (current != null) NEW_ROW - 1 else NEW_ROW), "new"))
    }

    private fun MutableList<WardrobeEntry>.addSection(label: String, shown: List<CosmeticStoreInfo>, group: String) {
        if (shown.isEmpty()) return
        add(WardrobeEntry.Divider(label, anchor = true))
        addAll(shopEntries(shown, group))
    }

    private fun shopEntries(shown: List<CosmeticStoreInfo>, group: String): List<WardrobeEntry> = shown.map { WardrobeEntry.Shop(it, group) }

    fun themes(): List<String> =
        items.flatMap { it.tags.custom }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

    suspend fun load() {
        refreshing = true
        refreshFailed = false
        try {
            if (!catalogueComplete) {
                MarketplaceCatalog.disk.read(cacheKey)?.let { cached ->
                    if (cacheKey != marketplaceCacheKey()) return
                    publishComplete(cached.filter { it.type != CosmeticType.Unknown })
                }
            }
            val keepComplete = catalogueComplete
            val fetched = fetchStorePages(onProgress = { progress ->
                if (!keepComplete && cacheKey == marketplaceCacheKey()) {
                    items = progress.filter { it.type != CosmeticType.Unknown }
                    phase = MarketPhase.Ready
                }
            }) { page ->
                CosmeticStore.search(page = page, perPage = CosmeticStore.MAX_PAGE_SIZE, sort = CosmeticStore.Sort.Popularity).getOrNull()
            }
            if (cacheKey != marketplaceCacheKey()) return
            if (fetched == null || fetched.partial) {
                refreshFailed = true
                if (!catalogueComplete && items.isEmpty()) phase = MarketPhase.Failed
                return
            }
            publishComplete(fetched.items.filter { it.type != CosmeticType.Unknown })
            MarketplaceCatalog.disk.write(cacheKey, fetched)
            // Items are already usable while the featured bundle is fetched.
            val live = liveBundle(items)
            if (cacheKey == marketplaceCacheKey()) {
                MarketplaceCatalog.bundle = live
                bundle = live
            }
        } finally {
            refreshing = false
        }
    }

    private fun publishComplete(fetched: List<CosmeticStoreInfo>) {
        if (MarketplaceCatalog.key != cacheKey) MarketplaceCatalog.bundle = null
        MarketplaceCatalog.key = cacheKey
        MarketplaceCatalog.items = fetched
        items = fetched
        catalogueComplete = true
        syncPlayer()
        phase = MarketPhase.Ready
    }

    private suspend fun liveBundle(items: List<CosmeticStoreInfo>): MarketBundle? {
        val live = BundleCatalog.featured() ?: return null
        val pieces = (live.cosmetics + live.emotes).mapNotNull { id ->
            items.firstOrNull { info -> info.variantList.any { it.id == id } }?.let { MarketPiece(it, id) }
        }
        return MarketBundle(live.info, "Bundle", pieces)
    }

    fun syncPlayer() {
        val owned = CosmeticCatalog.ownedIds()
        val worn = CosmeticCatalog.localEquipped().equipped
        val wornEmote = CosmeticCatalog.selectedEmoteId()
        val changed = owned != ownedIds || worn != look || wornEmote != emote
        if (owned != ownedIds) ownedIds = owned
        pruneOwned()
        if (worn != look) look = worn
        emote = wornEmote
        if (changed) locker = cosmeticItems()
    }

    fun isWorn(info: CosmeticStoreInfo, variant: CosmeticVariantUi): Boolean {
        val item = locker.ownerOf(variant.id) ?: return false
        return item.equipped && item.equippedCosmeticId in sameLabelIds(info, variant)
    }

    private fun sameLabelIds(info: CosmeticStoreInfo, variant: CosmeticVariantUi): Set<Int> =
        info.variantList.filter { (it.variantName ?: info.name) == variant.name }.mapTo(HashSet()) { it.id } + variant.id

    fun toggleEquip(info: CosmeticStoreInfo, variant: CosmeticVariantUi) {
        if (equipPending) return
        val item = locker.ownerOf(variant.id)
        if (item == null) {
            notice = "${info.name} isn't in your locker yet. Try again in a moment."
            return
        }
        equipPending = true
        val worn = isWorn(info, variant)
        notice = if (worn) "Unequipping ${item.name}..." else "Equipping ${item.name}..."
        val shown = fitting.filterValues { it.info.id == info.id && it.variantId == variant.id }
        val before = look
        val done: (String) -> Unit = { message ->
            equipPending = false
            notice = message
            syncPlayer()
            if (worn) {
                val ids = sameLabelIds(info, variant)
                val cleared = before.any { (slot, id) -> id in ids && look[slot] !in ids }
                if (cleared) shown.forEach { (slot, piece) -> if (look[slot] !in ids) fitting.remove(slot, piece) }
            }
        }
        if (worn) unequip(item, variant.id, done) else equip(item, variant.id, done)
    }

    private fun pruneOwned() {
        val bought = ownedIds.mapTo(HashSet(), ::cosmeticCartKey)
        if (cart.any { it.key in bought }) cart.removeAll { it.key in bought }
    }

    private fun visible(): List<CosmeticStoreInfo> {
        val needle = query.trim()
        return items.filter { info ->
            val owned = info.fullyOwned(ownedIds)
            (theme == null || theme in info.tags.custom) &&
                (needle.isEmpty() || matches(info, needle)) &&
                when (ownership) {
                    OwnershipFilter.All -> true
                    OwnershipFilter.Available -> !owned
                    OwnershipFilter.Owned -> owned
                }
        }.sortedFor(sort)
    }

    private fun matches(info: CosmeticStoreInfo, needle: String): Boolean =
        info.name.contains(needle, ignoreCase = true) ||
            info.type.searchTerms.any { it.contains(needle, ignoreCase = true) } ||
            info.tags.all.any { it.contains(needle, ignoreCase = true) }

    fun clearFilters() {
        theme = null
        ownership = OwnershipFilter.All
        sort = WardrobeSort.Popular
    }

    fun clearSearch() {
        query = ""
        clearFilters()
    }

    fun variant(info: CosmeticStoreInfo): CosmeticVariantUi = selectedStoreVariant(info, variantPicks, ownedIds)

    fun select(info: CosmeticStoreInfo) {
        notice = null
        showCart = false
        showRedeem = false
        selection = WardrobeSelection.Shop(info.id)
        fitting.clear()
        previewEmote = null
        fit(info, variant(info).id)
    }

    fun selectBundle(target: BundleInfo) {
        val current = bundle?.takeIf { it.info.id == target.id } ?: return
        notice = null
        showCart = false
        showRedeem = false
        selection = WardrobeSelection.Bundle(target.id)
        fitting.clear()
        previewEmote = null
        current.pieces.filter { it.info.type != CosmeticType.Emote }.forEach { fit(it.info, it.variantId) }
        current.pieces.firstOrNull { it.info.type == CosmeticType.Emote }?.let { previewEmote = PreviewEmote(it.variantId, PreviewEmotes.nextPlay()) }
    }

    fun pickVariant(infoId: Int, variantId: Int) {
        variantPicks[infoId] = variantId
        selectedItem?.takeIf { it.id == infoId }?.let { fit(it, variantId, refit = true) }
    }

    private fun fit(info: CosmeticStoreInfo, variantId: Int, refit: Boolean = false) {
        facing = info.type
        if (info.type == CosmeticType.Emote) {
            previewEmote = PreviewEmote(variantId, PreviewEmotes.nextPlay())
            return
        }
        val slot = CosmeticCatalog.getCosmeticDefinition(variantId)?.preferredSlot() ?: info.type.defaultSlot() ?: return
        if (refit) fitting.filterValues { it.info.id == info.id }.keys.forEach(fitting::remove)
        fitting[slot] = MarketPiece(info, variantId)
    }

    fun toggleCart() {
        showCart = !showCart
        showRedeem = false
    }

    fun toggleRedeem() {
        showRedeem = !showRedeem
        showCart = false
    }

    fun inCart(variantId: Int): Boolean = cart.any { it.key == cosmeticCartKey(variantId) }

    fun addToCart(info: CosmeticStoreInfo, variant: CosmeticVariantUi) {
        if (inCart(variant.id)) return
        val label = info.cartName(variant)
        VeyraClient.SCOPE.launch {
            val productId = CosmeticStore.view(variant.id).getOrNull()?.storeProductId
            ClientPlatform.runOnMain {
                if (productId.isNullOrBlank()) {
                    notice = "$label isn't purchasable yet."
                } else if (!inCart(variant.id)) {
                    cart += info.toCartEntry(variant, productId)
                }
            }
        }
    }

    fun buy(info: CosmeticStoreInfo, variant: CosmeticVariantUi) {
        if (checkoutPending) return
        val label = info.cartName(variant)
        variantPicks[info.id] = variant.id
        checkoutPending = true
        notice = "Opening checkout..."
        VeyraClient.SCOPE.launch {
            val productId = CosmeticStore.view(variant.id).getOrNull()?.storeProductId
            ClientPlatform.runOnMain {
                if (productId.isNullOrBlank()) {
                    checkoutPending = false
                    notice = "$label isn't purchasable yet."
                } else {
                    openCheckout(listOf(productId))
                }
            }
        }
    }

    fun buyBundle(target: BundleInfo) {
        val productId = target.storeProductId
        if (productId.isNullOrBlank()) notice = "${target.name} isn't purchasable yet." else if (!checkoutPending) openCheckout(listOf(productId))
    }

    fun checkout() {
        syncPlayer()
        val productIds = cart.mapNotNull { it.storeProductId }
        if (productIds.isEmpty()) notice = "Nothing purchasable in your cart yet." else if (!checkoutPending) openCheckout(productIds)
    }

    private fun openCheckout(productIds: List<String>) {
        checkoutPending = true
        notice = "Opening checkout..."
        VeyraClient.SCOPE.launch {
            val result = BillingService.checkoutAndOpen(productIds)
            ClientPlatform.runOnMain {
                checkoutPending = false
                notice = result.fold(onSuccess = ::checkoutSuccessMessage, onFailure = ::checkoutFailureMessage)
                if (result.getOrNull() == BillingService.CheckoutOutcome.Completed) cart.removeAll { it.storeProductId in productIds }
            }
        }
    }
}
