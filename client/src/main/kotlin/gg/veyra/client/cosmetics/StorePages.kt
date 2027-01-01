package gg.veyra.client.cosmetics

import gg.veyra.client.network.http.responses.CosmeticSearchResponse
import gg.veyra.client.network.http.responses.CosmeticStoreInfo

internal class StorePageResults(val items: List<CosmeticStoreInfo>, val partial: Boolean)

/** Load the API's entire catalogue, preserving order and variants across overlapping pages. */
internal suspend fun fetchStorePages(fetch: suspend (Int) -> CosmeticSearchResponse?): StorePageResults? {
    val results = LinkedHashMap<Int, CosmeticStoreInfo>()
    var page = 1
    while (true) {
        val response = fetch(page)
            ?: return if (page == 1) null else StorePageResults(results.values.toList(), partial = true)
        response.results.forEach { results.putIfAbsent(it.id, it) }
        if (page.toLong() >= response.pagination.totalPages) {
            return StorePageResults(results.values.toList(), partial = false)
        }
        // An empty intermediate page is not a complete catalogue. Keep the last working cache.
        if (response.results.isEmpty() || page == Int.MAX_VALUE) {
            return StorePageResults(results.values.toList(), partial = true)
        }
        page++
    }
}
