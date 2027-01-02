package gg.veyra.client

import gg.veyra.client.lobby.StartupSounds
import gg.veyra.libs.ktor.client.HttpClient
import gg.veyra.libs.ktor.client.engine.cio.CIO
import gg.veyra.libs.ktor.client.plugins.ClientRequestException
import gg.veyra.libs.ktor.client.plugins.HttpRequestRetry
import gg.veyra.libs.ktor.client.plugins.HttpResponseValidator
import gg.veyra.libs.ktor.client.plugins.HttpTimeout
import gg.veyra.libs.ktor.client.plugins.ServerResponseException
import gg.veyra.libs.ktor.client.plugins.contentnegotiation.ContentNegotiation
import gg.veyra.libs.ktor.client.plugins.defaultRequest
import gg.veyra.libs.ktor.client.plugins.websocket.WebSockets
import gg.veyra.libs.ktor.client.statement.bodyAsText
import gg.veyra.libs.ktor.client.statement.request
import gg.veyra.libs.ktor.http.HttpMethod
import gg.veyra.libs.ktor.http.HttpStatusCode
import gg.veyra.libs.ktor.http.Url
import gg.veyra.libs.ktor.http.userAgent
import gg.veyra.libs.ktor.serialization.kotlinx.json.json
import net.minecraft.client.Minecraft
import org.apache.logging.log4j.LogManager
import gg.veyra.VeyraConstants
import gg.veyra.client.cosmetics.CosmeticAssetCache
import gg.veyra.client.cosmetics.CosmeticCatalog
import gg.veyra.client.cosmetics.CosmeticLoadProgress
import gg.veyra.client.cosmetics.CosmeticService
import gg.veyra.client.cosmetics.CosmeticSync
import gg.veyra.client.cosmetics.DevCosmeticCheck
import gg.veyra.client.cosmetics.moments.Moments
import gg.veyra.client.cosmetics.sets.DiscoveredBonuses
import gg.veyra.client.featured.FeaturedServers
import gg.veyra.client.features.AdaptiveBlurDefaults
import gg.veyra.client.features.VeyraAccent
import gg.veyra.client.features.AdvancedModCards
import gg.veyra.client.features.BadMods
import gg.veyra.client.features.DefaultModOrder
import gg.veyra.client.features.PylonRawInput
import gg.veyra.client.features.DefaultSettings
import gg.veyra.client.features.GenericModNames
import gg.veyra.client.features.AfkProfiler
import gg.veyra.client.features.JvmAdvisor
import gg.veyra.client.features.PerfTelemetry
import gg.veyra.client.features.StartupTimeNotice
import gg.veyra.client.features.ModpackDiff
import gg.veyra.client.features.OnboardingFeatures
import gg.veyra.client.gui.PauseMenuPanel
import gg.veyra.client.gui.VanillaMenuButton
import gg.veyra.client.gui.pausescreen.PauseMediaHold
import gg.veyra.client.gui.preview.PlayerPreviewRenderer
import gg.veyra.client.host.HostWorldManager
import gg.veyra.client.launcher.SessionAccounts
import gg.veyra.client.launcher.SessionRefresh
import gg.veyra.client.legal.LegalDocuments
import gg.veyra.client.network.http.MinecraftLoginGate
import gg.veyra.client.network.http.PolyAuthorization
import gg.veyra.client.network.http.isSignInBlocked
import gg.veyra.client.network.p2p.P2PSessionManager
import gg.veyra.client.network.websocket.PolyConnection
import gg.veyra.client.network.websocket.ServerboundPacket
import gg.veyra.client.pets.PetManager
import gg.veyra.client.privacy.PrivacyEnforcement
import gg.veyra.client.network.http.BackendAuth
import gg.veyra.client.privacy.PrivacyGate
import gg.veyra.client.privacy.RichTextPrivacy
import gg.veyra.client.social.DiscordLink
import gg.veyra.client.social.DiscordPresence
import gg.veyra.client.social.FriendsRepository
import gg.veyra.client.social.GroupsRepository
import gg.veyra.client.serverapi.VeyraServerApi
import gg.veyra.client.social.SessionsRepository
import gg.veyra.client.party.Parties
import gg.veyra.client.party.PartyRepository
import gg.veyra.client.stats.PlaySessions
import gg.veyra.client.status.StatusPage
import gg.veyra.client.utils.ClientPlatform
import gg.veyra.client.utils.runSuspendCatching
import gg.veyra.privacy.PrivacyConsent
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import gg.veyra.client.cosmetics.refreshWardrobeMetadata
import kotlinx.serialization.json.Json
import gg.veyra.client.gui.VeyraOneConfigIntegration
import gg.veyra.client.gui.registerVeyraPixelIcons
import gg.veyra.client.gui.screens.settings.VeyraSettingsPages
import gg.veyra.client.gui.screens.settings.ArgentumSettingsPages
import gg.veyra.client.gui.screens.settings.SodiumSettingsPages
import gg.veyra.client.gui.widgets.ShellWidgetRegistry
import gg.veyra.compat.GenderModCompat

//? if wwaypoints
import gg.veyra.compat.WWaypointsCompat
//? if > 1.8.9
import gg.veyra.compat.WaveyCapesCompat

//? if >= 1.21.11 {
import gg.veyra.client.gui.panorama.CustomPanorama
//?}

//? if < 1.21.4 && > 1.8.9
/*import gg.veyra.client.lobby.LobbyPipelines*/

object VeyraClient {
    private val LOGGER = LogManager.getLogger(VeyraConstants.NAME)
    private val cosmeticsRefreshInProgress = AtomicBoolean(false)
    private val cosmeticsRefreshQueued = AtomicBoolean(false)

    private val EXCEPTION_HANDLER = CoroutineExceptionHandler { _, throwable ->
        LOGGER.error("Uncaught exception in Veyra coroutine", throwable)
    }

    @JvmField val SCOPE = CoroutineScope(SupervisorJob() + Dispatchers.Default + EXCEPTION_HANDLER)

    @JvmField val JSON = Json {
        prettyPrint = true
        isLenient = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @JvmField val HTTP = HttpClient(CIO) {
        defaultRequest {
            userAgent("${VeyraConstants.NAME}/${VeyraConstants.VERSION}")
        }

        install(ContentNegotiation) {
            json(JSON)
        }

        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 30_000
        }

        install(HttpRequestRetry) {
            maxRetries = 2
            retryIf { _, _ -> false }
            retryOnExceptionIf { request, cause ->
                cause is IOException && (request.method == HttpMethod.Get || request.method == HttpMethod.Head)
            }
            constantDelay(millis = 250, randomizationMs = 250)
        }

        install(WebSockets) {
            pingIntervalMillis = 15_000
        }

        install(PrivacyGate)
        install(BackendAuth)

        HttpResponseValidator {
            validateResponse { response ->
                val status = response.status
                // Only 4xx and 5xx are failures 1xx like the 101 WebSocket upgrade and 3xx are not
                if (status.value < HttpStatusCode.BadRequest.value) return@validateResponse
                if (status == HttpStatusCode.Unauthorized) return@validateResponse
                if (response.request.url.host != apiHost()) return@validateResponse

                val text = runSuspendCatching { response.bodyAsText() }.getOrDefault("")
                throw if (status.value >= 500) {
                    ServerResponseException(response, text)
                } else {
                    ClientRequestException(response, text)
                }
            }
        }
    }

    private fun apiHost(): String? =
        runCatching { Url(VeyraConfig.apiUrl.url).host }.getOrNull()

    private inline fun step(name: String, block: () -> Unit) {
        runCatching(block).onFailure { error ->
            LOGGER.error("Veyra init step '{}' failed; continuing without it", name, error)
        }
    }

    fun initialize() {
        step("sentry") { VeyraSentry.initialize() }
        step("crash outcome tracker") { CrashOutcomeTracker.installHeartbeat() }
        step("crash log upload") { SCOPE.launch(Dispatchers.IO) { VeyraCrashLogUploader.uploadPending() } }
        step("pause screen config preload") { VeyraPauseConfig.preload() }
        step("lobby config preload") { VeyraLobbyConfig.preload() }
        step("party config preload") { VeyraPartyConfig.preload() }
        step("config preload") { VeyraConfig.preload() }
        step("socials keybind migration") { VeyraConfig.migrateSocialsKeybind() }
        step("window title") { VeyraWindowTitle.refresh() }
        step("main menu config preload") { VeyraMainMenuConfig.preload() }
        step("screens config preload") { VeyraScreensConfig.preload() }
        step("short plants config preload") { VeyraShortPlantsConfig.preload() }
        step("startup sounds") { StartupSounds.prepare() }
        step("cosmetics config preload") { VeyraCosmeticsConfig.preload() }
        step("pylon raw input") { PylonRawInput.initialize() }
        step("controller actions") { VeyraControllers.initialize() }
        step("privacy enforcement") { PrivacyEnforcement.syncConfig() }
        step("legal documents") {
            if (PrivacyConsent.state() == PrivacyConsent.State.ACCEPTED && !PrivacyConsent.managedByLauncher) {
                SCOPE.launch(Dispatchers.IO) { LegalDocuments.load() }
            }
        }
        step("rich text privacy") { RichTextPrivacy.warmUp() }
        step("default settings") { DefaultSettings.initialize() }
        step("pixel icons") { registerVeyraPixelIcons() }
        step("oneconfig ui") { VeyraOneConfigIntegration.register() }
        step("sodium settings") { SodiumSettingsPages.register() }
        step("argentum settings") { ArgentumSettingsPages.register() }
        step("oneclient settings") { VeyraSettingsPages.register() }
        step("widgets") { ShellWidgetRegistry.registerBuiltIns() }
        step("default mod order") { DefaultModOrder.initialize() }
        step("advanced mod cards") { AdvancedModCards.initialize() }
        step("generic mod names") { GenericModNames.initialize() }
        step("onboarding") { OnboardingFeatures.initialize() }
        //? if < 1.21.4 && > 1.8.9
        /*step("lobby shaders") { LobbyPipelines.register() }*/
        step("adaptive blur") { AdaptiveBlurDefaults.initialize() }
        step("accent colour") { VeyraAccent.initialize() }
        step("jvm advisor") { JvmAdvisor.initialize() }
        step("performance telemetry") { PerfTelemetry.initialize() }
        step("afk profiler") { AfkProfiler.initialize() }
        step("startup time notice") { StartupTimeNotice.register() }
        step("modpack diff") { ModpackDiff.logAsync() }
        step("bad mods") { BadMods.checkAsync() }
        step("login gate") { MinecraftLoginGate.register() }
        step("session refresh") { SessionRefresh.register() }
        step("discord presence") { DiscordPresence.start() }
        step("featured servers") { FeaturedServers.warmUp() }
        step("status page") { StatusPage.start() }
        step("oneclient server api") { VeyraServerApi.initialize() }
        step("moments") { Moments.initialize() }
        step("gender mod compat") { GenderModCompat.initialize() }
        //? if wwaypoints
        step("wwaypoints compat") { WWaypointsCompat.initialize() }
        //? if > 1.8.9
        step("wavey capes compat") { WaveyCapesCompat.register() }

        //? if >= 1.21.1 || = 1.8.9
        step("early init CosmeticSync") { CosmeticSync.earlyInitialize() }
        step("early init FriendsRepository") { FriendsRepository.earlyInitialize() }
        step("early init GroupsRepository") { GroupsRepository.earlyInitialize() }
        // global chat is disabled for now
        // step("early init GlobalChatRepository") { GlobalChatRepository.earlyInitialize() }
        step("early init SessionsRepository") { SessionsRepository.earlyInitialize() }
        step("early init P2PSessionManager") { P2PSessionManager.earlyInitialize() }
        step("parties") { Parties.initialize() }

        //? if >= 1.21.1 || = 1.8.9
        step("pets") { PetManager.register() }
        //? if = 1.21.1 || >= 1.21.8
        step("player preview") { PlayerPreviewRenderer.initialize() }
        step("vanilla menu button") { VanillaMenuButton.register() }
        step("pause menu panel") { PauseMenuPanel.register() }
        step("pause media") { PauseMediaHold.initialize() }

        step("websocket") {
            PolyConnection.initialize {
                LOGGER.info("Connected to Veyra WebSocket server.")

                SCOPE.launch {
                    PolyConnection.sendPacket(ServerboundPacket.GetActiveCosmetics(ClientPlatform.localPlayerUuid().toString()))
                    CosmeticSync.syncPetPreferences()
                    //? if >= 1.21.1 || = 1.8.9
                    CosmeticSync.resubscribeVisiblePlayers()
                    if (Minecraft.getInstance().player != null) {
                        refreshCosmetics()
                    }

                    FriendsRepository.refreshAll()
                    GroupsRepository.refreshGroups()
                    // GlobalChatRepository.refreshHistory() // Global chat is disabled for now.
                    SessionsRepository.refreshIncoming()
                    PartyRepository.refresh()
                    DiscordLink.refresh()
                }
            }
        }

        step("session accounts") { SessionAccounts.capture() }
        step("play sessions") { PlaySessions.initialize() }

        step("cosmetics prefetch") { refreshCosmetics() }
        step("commands") { VeyraCommands.register() }
        if (VeyraConstants.IS_DEV_ENV) step("cosmetic check") { DevCosmeticCheck.register() }
        step("host world") { HostWorldManager.registerLanPublishHook() }
        //? if >= 1.21.11
        step("panorama") { CustomPanorama.initialize() }
    }

    // Full reset of auth caches and API data
    fun refresh() {
        if (!PrivacyConsent.allowsOnlineServices()) return
        LOGGER.info("Refreshing Veyra Client...")

        SCOPE.launch {
            runSuspendCatching { PolyAuthorization.reset() }

            runCatching {
                CosmeticCatalog.reset()
                CosmeticAssetCache.reset()
            }
            runCatching { DiscoveredBonuses.syncAccount() }

            runCatching { PolyConnection.reconnect() }
            runCatching { P2PSessionManager.reconnect() }
            runCatching { FeaturedServers.refresh(force = true) }

            refreshCosmeticsInternal()
        }
    }

    // Refetches cosmetics without wiping auth or caches
    fun refreshCosmetics() {
        if (!PrivacyConsent.allowsOnlineServices()) return
        if (!cosmeticsRefreshInProgress.compareAndSet(false, true)) {
            cosmeticsRefreshQueued.set(true)
            return
        }

        SCOPE.launch {
            try {
                do refreshCosmeticsInternal() while (cosmeticsRefreshQueued.getAndSet(false))
            } finally {
                cosmeticsRefreshInProgress.set(false)
            }
            if (cosmeticsRefreshQueued.get()) refreshCosmetics()
        }
    }

    // Covers a command running before the join refresh finishes
    fun refreshCosmeticsIfNeeded() {
        if (!PrivacyConsent.allowsOnlineServices()) return
        if (CosmeticCatalog.isCatalogListed() && CosmeticCatalog.isOwnershipListed()) {
            CosmeticLoadProgress.markLoaded()
            return
        }
        refreshCosmetics()
    }

    private suspend fun refreshCosmeticsInternal() {
        LOGGER.info("Refreshing cosmetics catalog and player data...")
        CosmeticLoadProgress.beginRefresh()

        try {
            CosmeticCatalog.restoreCachedWardrobe()
            refreshWardrobeMetadata(
                catalogue = {
                    runSuspendCatching { CosmeticCatalog.refreshCatalog() }
                        .onFailure { LOGGER.error("Cosmetic catalog refresh failed", it) }
                },
                player = { afterCatalogue ->
                    runSuspendCatching { CosmeticCatalog.refreshPlayer(afterCatalogue).getOrThrow() }
                        .onFailure {
                            if (!it.isSignInBlocked()) LOGGER.error("Player cosmetics refresh failed", it)
                            CosmeticLoadProgress.fail("Couldn't load your wardrobe. Please try again.")
                        }
                },
            )
            //? if >= 1.21.1 {
            runSuspendCatching { CosmeticService.syncLocalActive() }
                .onFailure { LOGGER.error("Local active cosmetics sync failed", it) }
            //?} else {
            /*CosmeticCatalog.applyRemoteEquipped(ClientPlatform.localPlayerUuid(), CosmeticCatalog.localEquipped().equipped)
            runCatching { CosmeticSync.applyLocalActiveFromCatalog() }
                .onFailure { LOGGER.error("Local active cosmetics apply failed", it) }
            CosmeticService.syncLocalPalettes()
            *///?}
        } finally {
            CosmeticLoadProgress.onMetadataComplete()
        }
    }
}
