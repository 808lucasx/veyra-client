package gg.veyra.client.network.http

import gg.veyra.libs.ktor.client.plugins.ClientRequestException
import gg.veyra.libs.ktor.client.request.setBody
import gg.veyra.libs.ktor.http.ContentType
import gg.veyra.libs.ktor.http.HttpStatusCode
import gg.veyra.libs.ktor.http.contentType
import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.http.responses.PlayerLookupResponse
import gg.veyra.client.network.http.responses.ResolvePlayersRequest
import gg.veyra.client.network.http.responses.ResolvePlayersResponse

object PlayersApi {
    suspend fun resolve(ids: List<String>): Result<Map<String, String>> =
        VeyraClient.HTTP.postBodyAuthorized<ResolvePlayersResponse>("${VeyraConfig.apiUrl}/players/resolve") {
            contentType(ContentType.Application.Json)
            setBody(ResolvePlayersRequest(ids))
        }.map { response -> response.players.associate { it.id to it.username } }

    suspend fun lookupByUsername(username: String): Result<String?> =
        VeyraClient.HTTP.getBodyAuthorized<PlayerLookupResponse>("${VeyraConfig.apiUrl}/players/by-username/$username")
            .map<String?, PlayerLookupResponse> { it.id }
            .recoverCatching { error ->
                if (error is ClientRequestException && error.response.status == HttpStatusCode.NotFound) {
                    null
                } else {
                    throw error
                }
            }
}
