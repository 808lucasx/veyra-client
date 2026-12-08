package gg.veyra.client.network.http

import gg.veyra.libs.ktor.client.plugins.api.createClientPlugin
import gg.veyra.libs.ktor.client.request.bearerAuth
import gg.veyra.libs.ktor.http.HttpHeaders
import gg.veyra.client.VeyraConfig

/**
 * Veyra serves its cosmetics catalog and files to signed-in players only, so every request to
 * the Veyra backend carries the player's token, including the catalog and asset downloads that
 * PolyPlus fetched anonymously. Sign-in requests themselves are left alone.
 */
val BackendAuth = createClientPlugin("VeyraBackendAuth") {
    onRequest { request, _ ->
        val base = VeyraConfig.apiUrl.url.trimEnd('/') + "/"
        val url = request.url.buildString()
        if (!url.startsWith(base)) return@onRequest
        val path = url.substring(base.length).substringBefore('?')
        if (path == "account/login" || path == "account/refresh") return@onRequest
        if (request.headers.contains(HttpHeaders.Authorization)) return@onRequest
        val token = runCatching { PolyAuthorization.current() }.getOrNull() ?: return@onRequest
        request.bearerAuth(token)
    }
}
