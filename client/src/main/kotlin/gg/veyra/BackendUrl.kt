package gg.veyra

enum class BackendUrl(private val defaultUrl: String) {
    PRODUCTION("https://89.144.42.173/veyra/plus"),
    STAGING("https://89.144.42.173/veyra/plus"),
    LOCAL("http://localhost:8080");

    val url: String get() = OVERRIDE ?: defaultUrl

    override fun toString(): String {
        return url
    }

    companion object {
        private val OVERRIDE: String? =
            System.getProperty("veyra.apiUrl")?.trim()?.takeIf { it.isNotEmpty() }?.trimEnd('/')
    }
}
