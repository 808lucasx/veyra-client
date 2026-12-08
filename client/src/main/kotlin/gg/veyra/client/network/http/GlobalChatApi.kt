package gg.veyra.client.network.http

import gg.veyra.libs.ktor.client.request.parameter
import gg.veyra.libs.ktor.client.request.setBody
import gg.veyra.libs.ktor.http.ContentType
import gg.veyra.libs.ktor.http.contentType
import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.http.responses.GlobalChatMessage
import gg.veyra.client.network.http.responses.SendGlobalChatMessageRequest

object GlobalChatApi {
    suspend fun history(before: Long? = null, limit: Long? = null): Result<List<GlobalChatMessage>> =
        VeyraClient.HTTP.getBodyAuthorized("${VeyraConfig.apiUrl}/chat/global") {
            if (before != null) parameter("before", before)
            if (limit != null) parameter("limit", limit)
        }

    suspend fun send(content: String): Result<GlobalChatMessage> =
        VeyraClient.HTTP.postBodyAuthorized("${VeyraConfig.apiUrl}/chat/global") {
            contentType(ContentType.Application.Json)
            setBody(SendGlobalChatMessageRequest(content))
        }
}
