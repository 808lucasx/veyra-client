package gg.veyra.client.privacy

import gg.veyra.libs.ktor.client.plugins.api.createClientPlugin
import gg.veyra.libs.ktor.http.Url
import gg.veyra.client.VeyraConfig
import gg.veyra.privacy.PrivacyConsent

class OnlineServicesDisabledException(url: String) : IllegalStateException(
    "Veyra online features are disabled (Terms of Service / Privacy Policy not accepted): $url",
) {
    override fun fillInStackTrace(): Throwable = this
}

private const val POLYFROST_DOMAIN = "polyfrost.org"

fun isPolyfrostHost(host: String, backendHost: String?): Boolean {
    val normalized = host.lowercase().trimEnd('.')
    if (normalized == backendHost?.lowercase()?.trimEnd('.')) return true
    return normalized == POLYFROST_DOMAIN || normalized.endsWith(".$POLYFROST_DOMAIN")
}

private fun backendHost(): String? =
    runCatching { Url(VeyraConfig.apiUrl.url).host }.getOrNull()

val PrivacyGate = createClientPlugin("VeyraPrivacyGate") {
    onRequest { request, _ ->
        if (!isPolyfrostHost(request.url.host, backendHost())) return@onRequest
        if (!PrivacyConsent.allowsOnlineServices()) {
            throw OnlineServicesDisabledException(request.url.buildString())
        }
    }
}
