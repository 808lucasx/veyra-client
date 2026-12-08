package gg.veyra.client.network.http

import gg.veyra.libs.ktor.client.request.setBody
import gg.veyra.libs.ktor.http.ContentType
import gg.veyra.libs.ktor.http.contentType
import gg.veyra.VeyraConstants
import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.http.responses.CreateSessionRequest
import gg.veyra.client.network.http.responses.SessionInvite
import gg.veyra.client.network.http.responses.SessionResponse
import gg.veyra.client.network.http.responses.UpdateSessionRequest
import gg.veyra.client.utils.runSuspendCatching

object SessionsApi {
    suspend fun create(eosSessionId: String? = null): Result<SessionResponse> =
        VeyraClient.HTTP.postBodyAuthorized("${VeyraConfig.apiUrl}/sessions") {
            contentType(ContentType.Application.Json)
            setBody(CreateSessionRequest(eosSessionId, VeyraConstants.MINECRAFT_VERSION, VeyraConstants.LOADER))
        }

    suspend fun updateEosSessionId(sessionId: String, eosSessionId: String): Result<SessionResponse> =
        VeyraClient.HTTP.patchBodyAuthorized("${VeyraConfig.apiUrl}/sessions/$sessionId") {
            contentType(ContentType.Application.Json)
            setBody(UpdateSessionRequest(eosSessionId))
        }

    suspend fun close(sessionId: String): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.deleteAuthorized("${VeyraConfig.apiUrl}/sessions/$sessionId")
        Unit
    }

    suspend fun invite(sessionId: String, player: String): Result<SessionInvite> =
        VeyraClient.HTTP.postBodyAuthorized("${VeyraConfig.apiUrl}/sessions/$sessionId/invites/$player")

    suspend fun incomingInvites(): Result<List<SessionInvite>> =
        VeyraClient.HTTP.getBodyAuthorized("${VeyraConfig.apiUrl}/sessions/invites/incoming")

    suspend fun acceptInvite(inviteId: Int): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.postAuthorized("${VeyraConfig.apiUrl}/sessions/invites/$inviteId/accept")
        Unit
    }

    suspend fun declineInvite(inviteId: Int): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.postAuthorized("${VeyraConfig.apiUrl}/sessions/invites/$inviteId/decline")
        Unit
    }
}
