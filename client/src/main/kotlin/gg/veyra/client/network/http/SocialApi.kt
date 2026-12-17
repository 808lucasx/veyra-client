package gg.veyra.client.network.http

import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.http.responses.BlockedPlayer
import gg.veyra.client.network.http.responses.Friend
import gg.veyra.client.network.http.responses.FriendRequest
import gg.veyra.client.network.http.responses.RedeemReferralRequest
import gg.veyra.client.network.http.responses.ReferralInfo
import gg.veyra.client.network.http.responses.ReferralRedeemed
import gg.veyra.client.utils.runSuspendCatching
import gg.veyra.libs.ktor.client.request.setBody
import gg.veyra.libs.ktor.http.ContentType
import gg.veyra.libs.ktor.http.contentType

object SocialApi {
    suspend fun friendsPage(cursor: String?): Result<CursorPage<Friend>> =
        VeyraClient.HTTP.pageAuthorized("${VeyraConfig.apiUrl}/v1/social/friends", cursor)

    suspend fun removeFriend(player: String): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.deleteAuthorized("${VeyraConfig.apiUrl}/social/friends/$player")
        Unit
    }

    suspend fun incomingRequestsPage(cursor: String?): Result<CursorPage<FriendRequest>> =
        VeyraClient.HTTP.pageAuthorized("${VeyraConfig.apiUrl}/v1/social/requests/incoming", cursor)

    suspend fun outgoingRequestsPage(cursor: String?): Result<CursorPage<FriendRequest>> =
        VeyraClient.HTTP.pageAuthorized("${VeyraConfig.apiUrl}/v1/social/requests/outgoing", cursor)

    suspend fun sendRequest(player: String): Result<FriendRequest?> =
        VeyraClient.HTTP.postBodyAuthorized("${VeyraConfig.apiUrl}/social/requests/$player")

    suspend fun acceptRequest(id: Int): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.postAuthorized("${VeyraConfig.apiUrl}/social/requests/$id/accept")
        Unit
    }

    suspend fun declineRequest(id: Int): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.postAuthorized("${VeyraConfig.apiUrl}/social/requests/$id/decline")
        Unit
    }

    suspend fun cancelRequest(id: Int): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.deleteAuthorized("${VeyraConfig.apiUrl}/social/requests/$id")
        Unit
    }

    suspend fun blockedPage(cursor: String?): Result<CursorPage<BlockedPlayer>> =
        VeyraClient.HTTP.pageAuthorized("${VeyraConfig.apiUrl}/v1/social/blocked", cursor)

    suspend fun block(player: String): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.postAuthorized("${VeyraConfig.apiUrl}/social/blocked/$player")
        Unit
    }

    suspend fun unblock(player: String): Result<Unit> = runSuspendCatching {
        VeyraClient.HTTP.deleteAuthorized("${VeyraConfig.apiUrl}/social/blocked/$player")
        Unit
    }

    suspend fun referral(): Result<ReferralInfo> =
        VeyraClient.HTTP.getBodyAuthorized("${VeyraConfig.apiUrl}/v1/social/referral")

    /** Befriends the code's owner. */
    suspend fun redeemReferral(code: String): Result<ReferralRedeemed> =
        VeyraClient.HTTP.postBodyAuthorized("${VeyraConfig.apiUrl}/v1/social/referral/redeem") {
            contentType(ContentType.Application.Json)
            setBody(RedeemReferralRequest(code))
        }
}
