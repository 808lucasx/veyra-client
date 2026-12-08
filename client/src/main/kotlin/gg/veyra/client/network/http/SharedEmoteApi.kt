package gg.veyra.client.network.http

import gg.veyra.libs.ktor.client.request.setBody
import gg.veyra.libs.ktor.client.statement.bodyAsText
import gg.veyra.libs.ktor.http.ContentType
import gg.veyra.libs.ktor.http.HttpMethod
import gg.veyra.libs.ktor.http.contentType
import gg.veyra.libs.ktor.http.isSuccess
import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.http.responses.SharedEmotePrivacy
import gg.veyra.client.network.http.responses.SharedEmotePrivacyBody
import gg.veyra.client.utils.runSuspendCatching

object SharedEmoteApi {
    suspend fun privacy(): Result<SharedEmotePrivacy> =
        VeyraClient.HTTP.getBodyAuthorized<SharedEmotePrivacyBody>("${VeyraConfig.apiUrl}/account/shared-emote-privacy").map { it.privacy }

    suspend fun setPrivacy(privacy: SharedEmotePrivacy): Result<Unit> = runSuspendCatching {
        require(privacy != SharedEmotePrivacy.Unknown) { "Pick everyone, friends or nobody" }
        val response = VeyraClient.HTTP.requestAuthorized("${VeyraConfig.apiUrl}/account/shared-emote-privacy", HttpMethod.Put) {
            contentType(ContentType.Application.Json)
            setBody(SharedEmotePrivacyBody(privacy))
        }
        check(response.status.isSuccess()) { "HTTP ${response.status.value}: ${response.bodyAsText()}" }
    }
}
