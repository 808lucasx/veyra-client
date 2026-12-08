package gg.veyra.client.network.http

import gg.veyra.libs.ktor.client.plugins.ClientRequestException
import gg.veyra.libs.ktor.client.plugins.ServerResponseException
import gg.veyra.libs.ktor.client.request.setBody
import gg.veyra.libs.ktor.client.statement.bodyAsText
import gg.veyra.libs.ktor.http.ContentType
import gg.veyra.libs.ktor.http.HttpMethod
import gg.veyra.libs.ktor.http.HttpStatusCode
import gg.veyra.libs.ktor.http.contentType
import gg.veyra.libs.ktor.http.isSuccess
import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import gg.veyra.client.network.http.responses.LinkedAccountInfo
import gg.veyra.client.network.http.responses.PlayerStatus
import gg.veyra.client.network.http.responses.PlayerStatusBody
import gg.veyra.client.network.http.responses.StartLinkResponse
import gg.veyra.client.utils.runSuspendCatching

@Serializable
private data class LinkPuidRequest(@SerialName("product_user_id") val productUserId: String)

object AccountApi {
    suspend fun linkPuid(productUserId: String): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.postAuthorized("${VeyraConfig.apiUrl}/account/link-puid") {
            contentType(ContentType.Application.Json)
            setBody(LinkPuidRequest(productUserId))
        }
        Unit
    }

    suspend fun status(): Result<PlayerStatus> =
        VeyraClient.HTTP.getBodyAuthorized<PlayerStatusBody>("${VeyraConfig.apiUrl}/account/status").map { it.status }

    suspend fun setStatus(status: PlayerStatus): Result<Unit> = runSuspendCatching {
        val response = VeyraClient.HTTP.requestAuthorized("${VeyraConfig.apiUrl}/account/status", HttpMethod.Put) {
            contentType(ContentType.Application.Json)
            setBody(PlayerStatusBody(status))
        }
        check(response.status.isSuccess()) { "HTTP ${response.status.value}: ${response.bodyAsText()}" }
    }

    suspend fun links(): Result<List<LinkedAccountInfo>> =
        VeyraClient.HTTP.getBodyAuthorized<List<LinkedAccountInfo>>("${VeyraConfig.apiUrl}/account/links")

    suspend fun startDiscordLink(): Result<String> =
        VeyraClient.HTTP.postBodyAuthorized<StartLinkResponse>("${VeyraConfig.apiUrl}/account/links/discord").map { it.url }

    suspend fun unlink(provider: String): Result<Unit> = runSuspendCatching {
        val response = VeyraClient.HTTP.deleteAuthorized("${VeyraConfig.apiUrl}/account/links/$provider")
        if (!response.status.isSuccess() && response.status != HttpStatusCode.NotFound) {
            val text = response.bodyAsText()
            throw if (response.status.value >= 500) ServerResponseException(response, text) else ClientRequestException(response, text)
        }
    }
}
