package gg.veyra.client.legal

import gg.veyra.libs.ktor.client.HttpClient
import gg.veyra.libs.ktor.client.engine.cio.CIO
import gg.veyra.libs.ktor.client.plugins.HttpTimeout
import gg.veyra.libs.ktor.client.plugins.defaultRequest
import gg.veyra.libs.ktor.client.request.get
import gg.veyra.libs.ktor.client.statement.bodyAsText
import gg.veyra.libs.ktor.http.userAgent
import net.fabricmc.loader.api.FabricLoader
import org.apache.logging.log4j.LogManager
import gg.veyra.VeyraConstants
import gg.veyra.client.VeyraClient
import java.io.File
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import gg.veyra.client.utils.runSuspendCatching
import gg.veyra.privacy.PrivacyConsent

@Serializable
data class LegalDocument(
    val version: Int = 1,
    @SerialName("privacy_version") val privacyVersion: Int? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    val terms: String = "",
    val privacy: String? = null,
    @SerialName("terms_url") val termsUrl: String? = null,
    @SerialName("privacy_url") val privacyUrl: String? = null,
) {
    val resolvedPrivacyVersion: Int get() = privacyVersion ?: version
    val resolvedTermsUrl: String get() = termsUrl?.takeIf { it.isNotBlank() } ?: LegalDocuments.TERMS_URL
    val resolvedPrivacyUrl: String get() = privacyUrl?.takeIf { it.isNotBlank() } ?: LegalDocuments.PRIVACY_URL
    val privacyBody: String? get() = privacy?.takeIf { it.isNotBlank() }
}

object LegalDocuments {
    const val TERMS_URL = "https://89.144.42.173/veyra/dist/legal/terms.html"
    const val PRIVACY_URL = "https://89.144.42.173/veyra/dist/legal/privacy.html"

    private const val DOCUMENT_URL = "https://89.144.42.173/veyra/dist/launcher/tos.json"

    private val LOGGER = LogManager.getLogger("Veyra/Legal")

    private val client by lazy {
        HttpClient(CIO) {
            defaultRequest { userAgent("${VeyraConstants.NAME}/${VeyraConstants.VERSION}") }
            install(HttpTimeout) {
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 20_000
            }
        }
    }

    private val cacheFile: File
        get() = File(FabricLoader.getInstance().gameDir.toFile(), "veyra/terms.json")

    suspend fun load(): Result<LegalDocument> {
        val remote = runSuspendCatching {
            val body = client.get(DOCUMENT_URL).bodyAsText()
            val document = VeyraClient.JSON.decodeFromString(LegalDocument.serializer(), body)
            require(document.terms.isNotBlank()) { "Terms document has no body" }
            cache(body)
            document
        }
        remote.onFailure { LOGGER.warn("Could not fetch the Terms of Service document; trying the cache", it) }
        return remote.recoverCatching { error ->
            cached() ?: throw error
        }.onSuccess { PrivacyConsent.publishedVersions(it.version, it.resolvedPrivacyVersion) }
    }

    private fun cache(body: String) {
        runCatching {
            val target = cacheFile
            target.parentFile?.mkdirs()
            target.writeText(body)
        }.onFailure { LOGGER.warn("Could not cache the Terms of Service document", it) }
    }

    private fun cached(): LegalDocument? = runCatching {
        cacheFile.takeIf { it.isFile }?.readText()?.let {
            VeyraClient.JSON.decodeFromString(LegalDocument.serializer(), it)
        }
    }.getOrNull()
}
