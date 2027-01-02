package gg.veyra.client.gui.wardrobe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import gg.veyra.client.cosmetics.BundleCatalog
import gg.veyra.client.cosmetics.CosmeticCatalog
import gg.veyra.client.cosmetics.CosmeticStore
import gg.veyra.client.cosmetics.StoreDiskCache
import gg.veyra.client.cosmetics.cosmeticCatalogueKey
import gg.veyra.client.cosmetics.loadWardrobeStoreCatalogue
import gg.veyra.VeyraConstants
import java.io.File
import gg.veyra.client.cosmetics.MojangCapeState
import gg.veyra.client.cosmetics.outfits.LibraryState
import gg.veyra.client.cosmetics.outfits.OutfitLibrary
import gg.veyra.client.cosmetics.outfits.SkinLibrary
import gg.veyra.client.network.http.responses.BodySlot
import gg.veyra.client.network.http.responses.BundleInfo
import gg.veyra.client.network.http.responses.CosmeticDefinition
import gg.veyra.client.network.http.responses.CosmeticStoreInfo
import gg.veyra.client.network.http.responses.CosmeticType
import gg.veyra.client.network.http.responses.DiscoveredBonus

private object WardrobeStoreMemory {
    var key: String? = null
    var items: List<CosmeticStoreInfo>? = null
    var bundles: List<BundleInfo> = emptyList()
    val disk = StoreDiskCache(File("${VeyraConstants.NAME}/cache/marketplace").toPath())
}

internal class WardrobeStoreData(private val key: String = cosmeticCatalogueKey()) {
    private val saved = WardrobeStoreMemory.items.takeIf { WardrobeStoreMemory.key == key }
    var byType by mutableStateOf(saved.orEmpty().groupBy { it.type })
    var popular by mutableStateOf(saved.orEmpty().take(FEATURED_ROW_SIZE))
    var newest by mutableStateOf(saved.orEmpty().sortedFor(WardrobeSort.Newest).take(FEATURED_ROW_SIZE))
    var bundles by mutableStateOf(WardrobeStoreMemory.bundles.takeIf { WardrobeStoreMemory.key == key }.orEmpty())
    var loading by mutableStateOf(true)
    var featuredLoading by mutableStateOf(true)
    var failedTypes by mutableStateOf<Set<CosmeticType>>(emptySet())
    var featuredFailed by mutableStateOf(false)

    val all: List<CosmeticStoreInfo> get() = byType.values.flatten() + popular + newest

    fun coversByVariant(): Map<Int, Int> {
        val covers = HashMap<Int, Int>()
        for (info in all) {
            val cover = info.coverAssetId ?: continue
            for (variant in info.variantList) covers.putIfAbsent(variant.id, cover)
        }
        return covers
    }

    suspend fun load() {
        loading = true
        featuredLoading = true
        val types = CosmeticType.entries.filter { it != CosmeticType.Unknown }
        try {
            coroutineScope {
                launch {
                    val response = BundleCatalog.search(perPage = FEATURED_ROW_SIZE).getOrNull()
                    if (response != null && key == cosmeticCatalogueKey()) {
                        bundles = response.bundles.filter { it.purchasable }
                        if (WardrobeStoreMemory.key == key) WardrobeStoreMemory.bundles = bundles
                    }
                }
                val fetched = loadWardrobeStoreCatalogue(
                    key, WardrobeStoreMemory.disk, WardrobeStoreMemory.items.takeIf { WardrobeStoreMemory.key == key },
                    publish = { items, complete ->
                        if (key == cosmeticCatalogueKey()) {
                            val known = items.filter { it.type != CosmeticType.Unknown }
                            byType = known.groupBy { it.type }
                            popular = known.take(FEATURED_ROW_SIZE)
                            newest = known.sortedFor(WardrobeSort.Newest).take(FEATURED_ROW_SIZE)
                            featuredLoading = false
                            if (complete) {
                                if (WardrobeStoreMemory.key != key) WardrobeStoreMemory.bundles = bundles
                                WardrobeStoreMemory.key = key
                                WardrobeStoreMemory.items = known
                            }
                        }
                    },
                ) { page ->
                    CosmeticStore.search(page = page, perPage = CosmeticStore.MAX_PAGE_SIZE, sort = CosmeticStore.Sort.Popularity, reportFailures = false).getOrNull()
                }
                failedTypes = if (fetched == null || fetched.partial) types.toSet() else emptySet()
                featuredFailed = fetched == null && bundles.isEmpty() && popular.isEmpty()
            }
        } finally {
            featuredLoading = false
            loading = false
        }
    }
}

private const val FEATURED_ROW_SIZE = 6

private const val STORE_LOADING = "Loading the store..."

private const val STORE_FAILED = "Couldn't reach the Veyra store."

internal const val CONSENT_NOTE_ID = "veyra-consent"

internal fun buildWardrobeEntries(
    section: WardrobeSection,
    items: List<CosmeticUiItem>,
    ownedIds: Set<Int>,
    store: WardrobeStoreData,
    mojangState: MojangCapeState,
    query: String,
    sort: WardrobeSort,
    polyPlusAvailable: Boolean,
    emoteKeybindWarning: String? = null,
    discovered: List<DiscoveredBonus> = emptyList(),
    otherCape: Boolean = false,
): List<WardrobeEntry> {
    val needle = query.trim()
    fun matches(name: String) = needle.isEmpty() || name.contains(needle, ignoreCase = true)
    // Each owned entry must have a unique lazy-grid key in this combined list.
    fun owned(type: CosmeticType) = items.filter { it.owned && it.category == type && it.matchesSearch(needle) }
    fun shop(type: CosmeticType) = store.byType[type].orEmpty()
        .filter { !it.fullyOwned(ownedIds) && matches(it.name) }
        .sortedFor(sort)

    val entries = mutableListOf<WardrobeEntry>()
    when (section) {
        WardrobeSection.Featured -> {
            val popular = store.popular.filter { matches(it.name) }
            val newest = store.newest.filter { matches(it.name) }
            val bundles = store.bundles.filter { matches(it.name) }
            if (popular.isNotEmpty()) {
                entries += WardrobeEntry.Divider("Popular", anchor = true)
                popular.mapTo(entries) { WardrobeEntry.Shop(it, "popular") }
            }
            if (newest.isNotEmpty()) {
                entries += WardrobeEntry.Divider("New", anchor = true)
                newest.mapTo(entries) { WardrobeEntry.Shop(it, "new") }
            }
            if (bundles.isNotEmpty()) {
                entries += WardrobeEntry.Divider("Bundles", anchor = true)
                bundles.mapTo(entries) { WardrobeEntry.Bundle(it) }
            }
            if (entries.isEmpty()) {
                entries += WardrobeEntry.Note(
                    "featured",
                    when {
                        store.featuredLoading -> STORE_LOADING
                        store.featuredFailed -> STORE_FAILED
                        else -> "Nothing featured right now."
                    },
                )
            }
        }

        WardrobeSection.Outfits -> {
            val library = OutfitLibrary.outfits
            entries += WardrobeEntry.LibraryHeader(
                WardrobeSection.Outfits,
                "${library.size} of ${OutfitLibrary.limit} saved. Save your look and switch between outfits.",
            )
            when (val state = OutfitLibrary.state) {
                LibraryState.Idle, LibraryState.Loading ->
                    entries += WardrobeEntry.Note("outfits", "Loading your outfits...")
                is LibraryState.Unavailable ->
                    entries += WardrobeEntry.Note("outfits", state.reason)
                LibraryState.Loaded -> {
                    val activeId = OutfitLibrary.activeOutfitId
                    val outfits = library.filter { matches(it.name) }.favoritesFirst()
                    when {
                        library.isEmpty() -> entries += WardrobeEntry.Note(
                            "outfits",
                            "You have no saved outfits yet. Use + above the preview to save your current look.",
                        )
                        outfits.isEmpty() -> entries += WardrobeEntry.Note("outfits", "No outfits match your search.")
                        else -> outfits.mapTo(entries) { WardrobeEntry.Outfit(it, it.id == activeId) }
                    }
                }
            }
            val found = discovered.filter { matches(it.name) }
            if (found.isNotEmpty()) {
                entries += WardrobeEntry.Divider("Discovered bonuses", anchor = false)
                for (bonus in found) {
                    entries += WardrobeEntry.Group("bonus-${bonus.bonusId}", bonus.name, "Wear these together to turn it on.")
                    entries += WardrobeEntry.Note("bonus-${bonus.bonusId}", bonusItems(bonus))
                }
            }
        }

        WardrobeSection.Skins -> {
            val library = SkinLibrary.skins
            entries += WardrobeEntry.LibraryHeader(
                WardrobeSection.Skins,
                "${library.size} of ${SkinLibrary.limit} saved. Every skin you wear is saved here automatically.",
                action = "Add skin",
            )
            when (val state = SkinLibrary.state) {
                LibraryState.Idle, LibraryState.Loading ->
                    entries += WardrobeEntry.Note("skins", "Loading your skins...")
                is LibraryState.Unavailable ->
                    entries += WardrobeEntry.Note("skins", state.reason)
                LibraryState.Loaded -> {
                    val wornId = SkinLibrary.wornSkinId()
                    val skins = library.filter { matches(it.name) }.favoriteSkinsFirst()
                    when {
                        library.isEmpty() -> entries += WardrobeEntry.Note(
                            "skins",
                            "You have no saved skins yet. Use Add skin to save one.",
                        )
                        skins.isEmpty() -> entries += WardrobeEntry.Note("skins", "No skins match your search.")
                        else -> skins.mapTo(entries) { WardrobeEntry.Skin(it, it.id == wornId) }
                    }
                }
            }
        }

        WardrobeSection.Lunar -> entries += lunarEntries(items, needle)

        WardrobeSection.Emotes -> {
            if (emoteKeybindWarning != null) {
                entries += WardrobeEntry.Banner("emote-keybind", emoteKeybindWarning, "View keybinds")
            }
            val ownedEmotes = owned(CosmeticType.Emote)
            if (ownedEmotes.isNotEmpty()) {
                entries += WardrobeEntry.Divider("Your emotes", anchor = true)
                ownedEmotes.mapTo(entries) { WardrobeEntry.Owned(it) }
            }
            shop(CosmeticType.Emote)
                .groupBy { info -> info.tags.category.firstOrNull()?.replaceFirstChar { it.uppercase() } ?: "More emotes" }
                .forEach { (category, infos) ->
                    entries += WardrobeEntry.Divider(category, anchor = true)
                    infos.mapTo(entries) { WardrobeEntry.Shop(it, "emote") }
                }
            if (entries.all { it is WardrobeEntry.Banner }) {
                entries += WardrobeEntry.Note(
                    "emotes",
                    when {
                        CosmeticType.Emote in store.failedTypes -> STORE_FAILED
                        store.loading -> "Loading emotes..."
                        else -> "No emotes found."
                    },
                )
            }
        }

        WardrobeSection.Cosmetics -> for (type in WARDROBE_COSMETIC_TYPES) {
            val ownedItems = owned(type)
            val shopItems = shop(type)
            if (type == CosmeticType.Cape) {
                entries += WardrobeEntry.Divider(type.displayName, anchor = true)
                entries += capeEntries(
                    polyPlus = ownedItems.map { WardrobeEntry.Owned(it) } + shopItems.map { WardrobeEntry.Shop(it, type.serializedName) },
                    polyPlusEmpty = when {
                        CosmeticType.Cape in store.failedTypes -> STORE_FAILED
                        store.loading -> STORE_LOADING
                        else -> "No Veyra capes found."
                    },
                    polyPlusCape = items.firstOrNull { it.type == CosmeticType.Cape && it.equipped }?.let { capeName(it) },
                    mojangState = mojangState,
                    matches = ::matches,
                    online = polyPlusAvailable,
                    otherCape = otherCape,
                )
                continue
            }
            if (ownedItems.isEmpty() && shopItems.isEmpty()) continue
            entries += WardrobeEntry.Divider(type.displayName, anchor = true)
            ownedItems.mapTo(entries) { WardrobeEntry.Owned(it) }
            shopItems.mapTo(entries) { WardrobeEntry.Shop(it, type.serializedName) }
        }
    }
    return entries
}

internal fun lunarEntries(items: List<CosmeticUiItem>, query: String): List<WardrobeEntry> {
    val groups = items.asSequence().filter { it.lunar && it.owned && it.matchesSearch(query) }.groupBy { it.category }
    val priority = listOf(CosmeticType.Pet, CosmeticType.Aura, CosmeticType.Emote)
    return buildList {
        for (type in priority + (groups.keys - priority)) {
            val pieces = groups[type] ?: continue
            val label = when (type) {
                CosmeticType.Pet -> "Pets"
                CosmeticType.Aura -> "Auras"
                CosmeticType.Emote -> "Emotes"
                else -> type.displayName
            }
            add(WardrobeEntry.Divider("$label (${pieces.size})", anchor = true))
            pieces.sortedBy { it.name.lowercase() }.mapTo(this) { WardrobeEntry.Owned(it) }
        }
        if (isEmpty()) add(WardrobeEntry.Note("lunar", if (query.isBlank()) "No Lunar items loaded. Refresh the wardrobe." else "No matching Lunar items."))
    }
}

internal class BonusPiece(
    val group: String,
    val variant: String,
    val side: BodySlot?,
    val groupVariants: Set<String> = setOf(variant),
    val groupSides: Set<BodySlot?> = setOf(side),
)

private fun bonusItems(bonus: DiscoveredBonus): String {
    val pieces = bonus.cosmeticIds.distinct().mapNotNull { id ->
        CosmeticCatalog.getCosmeticDefinition(id)?.let { definition ->
            val members = CosmeticCatalog.groupContaining(id)?.variants.orEmpty().ifEmpty { listOf(definition) }
            BonusPiece(
                definition.groupName,
                definition.variantName,
                pieceSide(definition),
                members.mapTo(HashSet()) { it.variantName },
                members.mapTo(HashSet(), ::pieceSide),
            )
        }
    }
    return joinBonusNames(bonusPieceLabels(pieces))
}

private fun pieceSide(definition: CosmeticDefinition): BodySlot? {
    val left = definition.allowsSlot(BodySlot.LeftHand)
    val right = definition.allowsSlot(BodySlot.RightHand)
    return when {
        left == right -> null
        left -> BodySlot.LeftHand
        else -> BodySlot.RightHand
    }
}

internal fun bonusPieceLabels(pieces: List<BonusPiece>): List<String> {
    val byGroup = pieces.groupBy { it.group }
    return pieces.map { piece ->
        val same = byGroup.getValue(piece.group)
        val sided = piece.side != null && (piece.groupSides.size > 1 || same.mapTo(HashSet()) { it.side }.size > 1)
        val varied = piece.variant != piece.group &&
            (piece.groupVariants.size > 1 || same.mapTo(HashSet()) { it.variant }.size > 1)
        val name = when {
            sided && piece.side == BodySlot.LeftHand -> "Left ${piece.group}"
            sided -> "Right ${piece.group}"
            else -> piece.group
        }
        if (varied) "$name (${piece.variant})" else name
    }.distinct()
}

internal fun joinBonusNames(names: List<String>): String = when (names.size) {
    0 -> "Its items aren't in the shop right now."
    1 -> names[0]
    else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
}
