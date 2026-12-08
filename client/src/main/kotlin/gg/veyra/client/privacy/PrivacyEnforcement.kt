package gg.veyra.client.privacy

import org.apache.logging.log4j.LogManager
import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.VeyraSentry
import gg.veyra.client.featured.FeaturedServers
import gg.veyra.client.features.BadMods
import gg.veyra.client.network.p2p.P2PSessionManager
import gg.veyra.client.network.websocket.PolyConnection
import gg.veyra.privacy.PrivacyConsent
import java.util.concurrent.atomic.AtomicBoolean

object PrivacyEnforcement {
    private val LOGGER = LogManager.getLogger("Veyra/Privacy")

    private val syncing = AtomicBoolean(false)

    private val bootstrapped = AtomicBoolean(false)

    fun apply() {
        val allowed = PrivacyConsent.allowsOnlineServices()
        LOGGER.info(
            "Applying privacy consent: state={}, launcherManaged={}, onlineServices={}",
            PrivacyConsent.state(),
            PrivacyConsent.managedByLauncher,
            if (allowed) "enabled" else "disabled",
        )
        if (allowed) VeyraSentry.initialize() else VeyraSentry.shutdown()
        PolyConnection.applyConsent()
        P2PSessionManager.applyConsent()
        FeaturedServers.applyConsent()

        if (allowed) {
            if (bootstrapped.compareAndSet(false, true)) {
                LOGGER.info("Consent granted; bootstrapping Veyra online services.")
                VeyraClient.refreshCosmetics()
            }
            BadMods.checkAsync()
        } else {
            bootstrapped.set(false)
        }
    }

    fun syncConfig() {
        syncing.set(true)
        try {
            VeyraConfig.acceptedLegalTerms = PrivacyConsent.allowsOnlineServices()
        } finally {
            syncing.set(false)
        }
    }

    fun onConfigChanged(accepted: Boolean) {
        if (syncing.get()) return
        if (accepted == PrivacyConsent.allowsOnlineServices()) return
        if (accepted) PrivacyConsent.accept() else PrivacyConsent.decline()
        apply()
    }

    fun acceptDocuments(terms: Int, privacy: Int) {
        PrivacyConsent.accept(terms, privacy)
        syncConfig()
        apply()
    }
}
