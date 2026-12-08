package gg.veyra.client.network.http

import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.http.responses.EventGrant
import gg.veyra.client.network.http.responses.RedeemGiftCodeRequest
import gg.veyra.libs.ktor.client.request.setBody
import gg.veyra.libs.ktor.http.ContentType
import gg.veyra.libs.ktor.http.contentType

object GiftCodesApi {
    suspend fun redeem(code: String): Result<List<EventGrant>> =
        VeyraClient.HTTP.postBodyAuthorized("${VeyraConfig.apiUrl}/v1/gift-codes/redeem") {
            contentType(ContentType.Application.Json)
            setBody(RedeemGiftCodeRequest(code))
        }
}
