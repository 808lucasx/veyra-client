package gg.veyra.client.network.http

import gg.veyra.libs.ktor.client.request.post
import gg.veyra.libs.ktor.client.request.setBody
import gg.veyra.libs.ktor.http.ContentType
import gg.veyra.libs.ktor.http.contentType
import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.http.responses.OidcAuthorizeRequest
import gg.veyra.client.network.http.responses.OidcAuthorizeResponse
import gg.veyra.client.network.http.responses.OidcTokenRequest
import gg.veyra.client.network.http.responses.OidcTokenResponse
import gg.veyra.client.utils.runSuspendCatching

object OidcApi {
    suspend fun authorize(clientId: String, redirectUri: String, codeChallenge: String): Result<OidcAuthorizeResponse> =
        VeyraClient.HTTP.postBodyAuthorized("${VeyraConfig.apiUrl}/oidc/authorize") {
            contentType(ContentType.Application.Json)
            setBody(OidcAuthorizeRequest(clientId, redirectUri, codeChallenge, "S256"))
        }

    suspend fun token(clientId: String, redirectUri: String, code: String, codeVerifier: String): Result<OidcTokenResponse> = runSuspendCatching {
        VeyraClient.HTTP.post("${VeyraConfig.apiUrl}/oidc/token") {
            contentType(ContentType.Application.Json)
            setBody(OidcTokenRequest(code = code, clientId = clientId, redirectUri = redirectUri, codeVerifier = codeVerifier))
        }.bodyOrThrow()
    }
}
