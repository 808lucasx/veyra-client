package gg.veyra.client.cosmetics

import gg.veyra.libs.ktor.client.call.body
import gg.veyra.libs.ktor.client.request.get
import gg.veyra.libs.ktor.client.request.parameter
import org.apache.logging.log4j.LogManager
import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.http.responses.BundleInfo
import gg.veyra.client.network.http.responses.BundleSearchResponse
import gg.veyra.client.network.http.responses.BundleViewResponse
import gg.veyra.client.utils.runSuspendCatching

class FeaturedBundle(val info: BundleInfo, val cosmetics: List<Int>, val emotes: List<Int>)

object BundleCatalog {
    private val LOGGER = LogManager.getLogger()

    const val MAX_PAGE_SIZE = 100

    suspend fun search(
        page: Int = 1,
        perPage: Int = 50,
        text: String? = null,
    ): Result<BundleSearchResponse> = runSuspendCatching {
        VeyraClient.HTTP.get("${VeyraConfig.apiUrl}/bundles/search") {
            parameter("page", page.coerceAtLeast(1))
            parameter("nb", perPage.coerceIn(1, MAX_PAGE_SIZE))
            if (!text.isNullOrBlank()) parameter("text", text)
        }.body<BundleSearchResponse>()
    }.onFailure { LOGGER.error("Failed to search bundles", it) }

    suspend fun view(id: Int): Result<BundleViewResponse> = runSuspendCatching {
        VeyraClient.HTTP.get("${VeyraConfig.apiUrl}/bundles/view/$id").body<BundleViewResponse>()
    }.onFailure { LOGGER.error("Failed to view bundle {}", id, it) }

    suspend fun featured(): FeaturedBundle? {
        val info = search(perPage = MAX_PAGE_SIZE).getOrNull()?.bundles?.firstOrNull { it.purchasable } ?: return null
        val contents = view(info.id).getOrNull() ?: return null
        return FeaturedBundle(info, contents.cosmetics, contents.emotes)
    }
}
