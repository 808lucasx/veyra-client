package gg.veyra.client.privacy

import net.minecraft.client.resources.language.I18n
import org.apache.logging.log4j.LogManager
import org.polyfrost.oneconfig.api.notifications.v1.Notifications
import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.VeyraSentry
import gg.veyra.client.featured.FeaturedServers
import gg.veyra.client.features.BadMods
import gg.veyra.client.network.p2p.P2PSessionManager
import gg.veyra.client.network.websocket.PolyConnection
import gg.veyra.privacy.PrivacyConsent
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object PrivacyEnforcement {
    private val LOGGER = LogManager.getLogger("Veyra/Privacy")

    private val syncing = AtomicBoolean(false)

    private val bootstrapped = AtomicBoolean(false)

    private val declinedNoticeShown = AtomicBoolean(false)

    private const val DECLINED_NOTICE_DELAY_MS = 15_000L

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
            if (PrivacyConsent.state() == PrivacyConsent.State.DECLINED) warnDeclined()
        }
    }

    // a declined player is otherwise invisible to Veyra users with no hint why, so say it once per launch
    private fun warnDeclined() {
        if (!declinedNoticeShown.compareAndSet(false, true)) return
        VeyraClient.SCOPE.launch {
            delay(DECLINED_NOTICE_DELAY_MS)
            if (PrivacyConsent.allowsOnlineServices()) return@launch
            runCatching { Notifications.error("Veyra", I18n.get("veyra.offline.declined")) }
                .onFailure { LOGGER.warn("Failed to show the online features notice", it) }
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
