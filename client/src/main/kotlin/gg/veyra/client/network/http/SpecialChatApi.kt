package gg.veyra.client.network.http

import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.http.responses.SpecialChatStatus
import gg.veyra.client.social.ChatIdentity.applyActAs

object SpecialChatApi {
    suspend fun status(): Result<SpecialChatStatus> =
        VeyraClient.HTTP.getBodyAuthorized("${VeyraConfig.apiUrl}/special-chat") { applyActAs() }
}
