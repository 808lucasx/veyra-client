package gg.veyra.client.network.http

import gg.veyra.libs.ktor.client.request.parameter
import gg.veyra.libs.ktor.client.request.setBody
import gg.veyra.libs.ktor.http.ContentType
import gg.veyra.libs.ktor.http.contentType
import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.http.responses.CreateGroupRequest
import gg.veyra.client.network.http.responses.EditGroupMessageRequest
import gg.veyra.client.network.http.responses.GroupMessage
import gg.veyra.client.network.http.responses.GroupSummary
import gg.veyra.client.network.http.responses.SendGroupMessageRequest
import gg.veyra.client.social.ChatIdentity.applyActAs
import gg.veyra.client.utils.runSuspendCatching

object GroupsApi {
    suspend fun listPage(cursor: String?): Result<CursorPage<GroupSummary>> =
        VeyraClient.HTTP.pageAuthorized("${VeyraConfig.apiUrl}/v1/groups", cursor) { applyActAs() }

    suspend fun delegations(): Result<List<String>> =
        VeyraClient.HTTP.getBodyAuthorized("${VeyraConfig.apiUrl}/groups/delegations")

    suspend fun openDirectMessage(player: String): Result<GroupSummary> =
        VeyraClient.HTTP.postBodyAuthorized("${VeyraConfig.apiUrl}/groups/dm/$player")

    suspend fun createGroup(name: String, members: List<String>): Result<GroupSummary> =
        VeyraClient.HTTP.postBodyAuthorized("${VeyraConfig.apiUrl}/groups") {
            contentType(ContentType.Application.Json)
            setBody(CreateGroupRequest(name, members))
        }

    suspend fun addMember(groupId: Int, player: String): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.postAuthorized("${VeyraConfig.apiUrl}/groups/$groupId/members/$player")
        Unit
    }

    suspend fun removeMember(groupId: Int, player: String): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.deleteAuthorized("${VeyraConfig.apiUrl}/groups/$groupId/members/$player")
        Unit
    }

    suspend fun messages(groupId: Int, before: Long? = null, limit: Long? = null): Result<List<GroupMessage>> =
        VeyraClient.HTTP.getBodyAuthorized("${VeyraConfig.apiUrl}/groups/$groupId/messages") {
            applyActAs()
            if (before != null) parameter("before", before)
            if (limit != null) parameter("limit", limit)
        }

    suspend fun sendMessage(groupId: Int, content: String, idempotencyKey: String? = null): Result<GroupMessage> =
        VeyraClient.HTTP.postBodyAuthorized("${VeyraConfig.apiUrl}/groups/$groupId/messages") {
            applyActAs()
            contentType(ContentType.Application.Json)
            setBody(SendGroupMessageRequest(content, idempotencyKey))
        }

    suspend fun editMessage(groupId: Int, messageId: Long, content: String): Result<GroupMessage> =
        VeyraClient.HTTP.patchBodyAuthorized("${VeyraConfig.apiUrl}/groups/$groupId/messages/$messageId") {
            applyActAs()
            contentType(ContentType.Application.Json)
            setBody(EditGroupMessageRequest(content))
        }

    suspend fun deleteMessage(groupId: Int, messageId: Long): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.deleteAuthorized("${VeyraConfig.apiUrl}/groups/$groupId/messages/$messageId") { applyActAs() }
        Unit
    }

    suspend fun markRead(groupId: Int, messageId: Long): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.postAuthorized("${VeyraConfig.apiUrl}/groups/$groupId/read/$messageId") { applyActAs() }
        Unit
    }

    suspend fun claim(groupId: Int): Result<GroupSummary> =
        VeyraClient.HTTP.postBodyAuthorized("${VeyraConfig.apiUrl}/groups/$groupId/claim") { applyActAs() }
}
