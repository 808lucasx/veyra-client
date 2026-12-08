package gg.veyra.client.network.http

import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.http.responses.EventGrant
import gg.veyra.client.network.http.responses.PlayerEvent
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object EventsApi {
    suspend fun active(): Result<List<PlayerEvent>> =
        VeyraClient.HTTP.getBodyAuthorized("${VeyraConfig.apiUrl}/v1/events")

    suspend fun claim(eventId: Int, slot: String): Result<EventGrant> =
        VeyraClient.HTTP.postBodyAuthorized("${VeyraConfig.apiUrl}/v1/events/$eventId/claim/${URLEncoder.encode(slot, StandardCharsets.UTF_8.name()).replace("+", "%20")}")
}
