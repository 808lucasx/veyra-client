package gg.veyra.client.network.eos

object EosConstants {
    const val PRODUCT_NAME: String = "Veyra"
    const val PRODUCT_VERSION: String = "1.0"
}

/**
 * Epic Online Services app used for hosting worlds and party voice.
 *
 * Veyra never uses Polyfrost's Epic app: Epic only trusts the login server registered with an app,
 * and Polyfrost's app trusts Polyfrost's backend, not Veyra's. Hosting therefore stays switched off
 * until Veyra's own app is configured through system properties or environment variables
 * (`veyra.eos.productId` / `VEYRA_EOS_PRODUCT_ID`, and likewise sandboxId, deploymentId,
 * clientId and clientSecret).
 */
class EosMode private constructor(
    val productId: String,
    val sandboxId: String,
    val deploymentId: String,
    val clientId: String,
    val clientSecret: String,
) {
    val configured: Boolean
        get() = listOf(productId, sandboxId, deploymentId, clientId, clientSecret).all(String::isNotBlank)

    companion object {
        private fun setting(name: String, env: String): String =
            System.getProperty("veyra.eos.$name")?.trim().takeUnless { it.isNullOrEmpty() }
                ?: System.getenv(env)?.trim().orEmpty()

        val current: EosMode by lazy {
            EosMode(
                productId = setting("productId", "VEYRA_EOS_PRODUCT_ID"),
                sandboxId = setting("sandboxId", "VEYRA_EOS_SANDBOX_ID"),
                deploymentId = setting("deploymentId", "VEYRA_EOS_DEPLOYMENT_ID"),
                clientId = setting("clientId", "VEYRA_EOS_CLIENT_ID"),
                clientSecret = setting("clientSecret", "VEYRA_EOS_CLIENT_SECRET"),
            )
        }

        /** Whether hosting worlds and party voice can work in this build. */
        val available: Boolean get() = current.configured && EosNativeSupport.unsupportedReason == null
    }
}
