package gg.veyra.client.network.http

import gg.veyra.libs.ktor.client.request.setBody
import gg.veyra.libs.ktor.http.ContentType
import gg.veyra.libs.ktor.http.contentType
import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.http.responses.BonusPreviewRequest
import gg.veyra.client.network.http.responses.BonusPreviewResponse
import gg.veyra.client.network.http.responses.BonusRef
import gg.veyra.client.network.http.responses.DiscoveredBonus

object BonusApi {
    const val MAX_PREVIEW_ITEMS = 32

    suspend fun preview(cosmeticIds: Collection<Int>): Result<List<BonusRef>> {
        val ids = cosmeticIds.distinct()
        if (ids.isEmpty()) return Result.success(emptyList())
        if (ids.size > MAX_PREVIEW_ITEMS) {
            return Result.failure(IllegalArgumentException("At most $MAX_PREVIEW_ITEMS cosmetics can be previewed at once"))
        }
        return VeyraClient.HTTP.postBodyAuthorized<BonusPreviewResponse>("${VeyraConfig.apiUrl}/bonuses/preview") {
            contentType(ContentType.Application.Json)
            setBody(BonusPreviewRequest(ids))
        }.map { it.bonuses }
    }

    suspend fun discovered(): Result<List<DiscoveredBonus>> =
        VeyraClient.HTTP.getBodyAuthorized<List<DiscoveredBonus>>("${VeyraConfig.apiUrl}/bonuses/discovered")
}
