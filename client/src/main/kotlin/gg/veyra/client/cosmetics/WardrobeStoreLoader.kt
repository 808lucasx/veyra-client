package gg.veyra.client.cosmetics

import gg.veyra.client.network.http.responses.CosmeticSearchResponse
import gg.veyra.client.network.http.responses.CosmeticStoreInfo

/** Keep complete saved data visible; only a first load publishes partial progress. */
internal suspend fun loadWardrobeStoreCatalogue(
    key: String,
    disk: StoreDiskCache,
    initial: List<CosmeticStoreInfo>?,
    publish: (List<CosmeticStoreInfo>, Boolean) -> Unit,
    fetch: suspend (Int) -> CosmeticSearchResponse?,
): StorePageResults? {
    val saved = initial ?: disk.read(key)
    if (saved != null) publish(saved, true)
    val result = fetchStorePages(onProgress = { items ->
        if (saved == null) publish(items, false)
    }, fetch = fetch)
    if (result != null && !result.partial) {
        publish(result.items, true)
        disk.write(key, result)
    }
    return result
}
