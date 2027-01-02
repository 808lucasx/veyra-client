package gg.veyra.client.cosmetics

import gg.veyra.client.network.http.responses.CosmeticSearchResponse
import gg.veyra.client.network.http.responses.CosmeticStoreInfo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal class StorePageResults(val items: List<CosmeticStoreInfo>, val partial: Boolean)

private const val PAGE_CONCURRENCY = 4
// Shared by Marketplace and the per-type wardrobe loaders, rather than four requests per category.
private val pageRequests = Semaphore(PAGE_CONCURRENCY)

/** Load every page in bounded parallel batches, merging in server order regardless of completion order. */
internal suspend fun fetchStorePages(
    onProgress: ((List<CosmeticStoreInfo>) -> Unit)? = null,
    fetch: suspend (Int) -> CosmeticSearchResponse?,
): StorePageResults? = coroutineScope {
    val results = LinkedHashMap<Int, CosmeticStoreInfo>()
    val first = pageRequests.withPermit { fetch(1) } ?: return@coroutineScope null
    fun merge(response: CosmeticSearchResponse) {
        response.results.forEach { results.putIfAbsent(it.id, it) }
    }
    fun partial() = StorePageResults(results.values.toList(), partial = true)
    merge(first)
    onProgress?.invoke(results.values.toList())
    var totalPages = first.pagination.totalPages.coerceAtLeast(1)
    if (first.results.isEmpty() && totalPages > 1) return@coroutineScope partial()
    var nextPage = 2L
    while (nextPage <= totalPages) {
        if (nextPage > Int.MAX_VALUE) return@coroutineScope partial()
        val lastPage = minOf(nextPage + PAGE_CONCURRENCY - 1, totalPages, Int.MAX_VALUE.toLong())
        val batch = (nextPage..lastPage).map { page ->
            async { pageRequests.withPermit { fetch(page.toInt()) } }
        }.awaitAll()
        for ((offset, response) in batch.withIndex()) {
            if (response == null) return@coroutineScope partial()
            merge(response)
            totalPages = maxOf(totalPages, response.pagination.totalPages)
            if (response.results.isEmpty() && nextPage + offset < totalPages) return@coroutineScope partial()
        }
        onProgress?.invoke(results.values.toList())
        nextPage = lastPage + 1
    }
    StorePageResults(results.values.toList(), partial = false)
}
