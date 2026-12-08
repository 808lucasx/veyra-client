package gg.veyra.client.gui

import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
//? if > 1.8.9
import com.mojang.realmsclient.RealmsMainScreen
import gg.veyra.client.MainMenuChoice
import gg.veyra.client.VeyraConfig
import gg.veyra.client.VeyraMainMenuConfig
import gg.veyra.client.VeyraPauseConfig
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen
import gg.veyra.client.gui.lobbyshell.LobbyPage
import gg.veyra.client.gui.lobbyshell.onboardingPending
import gg.veyra.client.gui.pausescreen.PauseScreenStyle
import gg.veyra.client.gui.screens.servers.ServersShellScreen
import gg.veyra.client.lobby.LOBBY_LOGGER
import gg.veyra.client.lobby.LobbyScene
import gg.veyra.client.utils.ClientPlatform

object MainMenuReplacement {
    private var playing = false
    private var lobbyFailed = false
    private var vanillaServerList = false

    internal fun choice(): MainMenuChoice {
        val chosen = VeyraMainMenuConfig.mainMenu
        return if (chosen == MainMenuChoice.LOBBY && lobbyFailed) MainMenuChoice.VANILLA else chosen
    }

    @JvmStatic
    fun lobbyUnavailable(): Boolean = lobbyFailed

    @JvmStatic
    fun enabled(): Boolean = choice() == MainMenuChoice.LOBBY

    @JvmStatic
    fun replacesTitleScreen(): Boolean = choice() != MainMenuChoice.VANILLA

    @JvmStatic
    fun isMenu(screen: Screen?): Boolean = screen is VeyraLobbyScreen || screen is VeyraMainMenuScreen

    @JvmStatic
    fun alreadyOpen(): Boolean = ClientPlatform.currentScreen().let { isMenu(it) || it is VeyraOnboardingScreen }

    @JvmStatic
    fun create(): Screen = when {
        choice() != MainMenuChoice.VEYRA -> VeyraLobbyScreen()
        onboardingPending() -> VeyraOnboardingScreen()
        else -> VeyraMainMenuScreen()
    }

    @JvmStatic
    fun open() = ClientPlatform.setScreen(create())

    fun dismissVanillaOffer() {
        VeyraConfig.vanillaOfferDismissed = true
        VeyraConfig.save()
    }

    fun useVanillaOffer() {
        VeyraConfig.brandedStartup = false
        VeyraPauseConfig.pauseScreenStyle = PauseScreenStyle.VANILLA
        VeyraPauseConfig.save()
        dismissVanillaOffer()
        switchTo(MainMenuChoice.VEYRA)
    }

    @JvmStatic
    fun switchToLobby() = switchTo(MainMenuChoice.LOBBY)

    @JvmStatic
    fun switchToVeyraMenu() = switchTo(MainMenuChoice.VEYRA)

    @JvmStatic
    fun switchToVanilla() = switchTo(MainMenuChoice.VANILLA)

    private fun switchTo(choice: MainMenuChoice) {
        VeyraMainMenuConfig.mainMenu = choice
        VeyraMainMenuConfig.save()
        if (choice != MainMenuChoice.LOBBY) LobbyScene.stop()
        ClientPlatform.setScreen(if (replacesTitleScreen()) create() else TitleScreen())
    }

    fun fallBackToVanilla() {
        val (reason, cause) = runCatching { LobbyScene.failure() }.getOrElse { "unknown" to it }
        LOBBY_LOGGER.error("The lobby can't run because {}, using the vanilla title screen until the next launch", reason, cause)
        lobbyFailed = true
        LobbyScene.stop()
        ClientPlatform.setScreen(
            when {
                ClientPlatform.inWorld() -> null
                onboardingPending() -> VeyraOnboardingScreen()
                else -> TitleScreen()
            },
        )
    }

    fun openVanillaServerList(screen: JoinMultiplayerScreen) {
        vanillaServerList = true
        try {
            ClientPlatform.setScreen(screen)
        } finally {
            vanillaServerList = false
        }
    }

    private fun keepsVanillaServerList(): Boolean =
        vanillaServerList || ClientPlatform.currentScreen() is JoinMultiplayerScreen

    @JvmStatic
    fun replaceLists(screen: Screen?): Screen? {
        val inWorld = ClientPlatform.inWorld() && !LobbyScene.terrainActive()
        if (inWorld) playing = true
        val left = playing && !inWorld
        if (left && screen is TitleScreen) playing = false
        if (!enabled()) {
            if (inWorld || screen !is VeyraLobbyScreen) return screen
            playing = false
            LobbyScene.stop()
            return TitleScreen()
        }
        if (left && screen is VeyraLobbyScreen) {
            playing = false
            screen.showPage(LobbyPage.Home)
            return screen
        }
        if (inWorld) {
            if (screen?.javaClass != JoinMultiplayerScreen::class.java || keepsVanillaServerList()) return screen
            return ServersShellScreen(ClientPlatform.currentScreen())
        }
        //? if > 1.8.9 {
        if (left && screen is RealmsMainScreen) {
            playing = false
            return lobbyPage(LobbyPage.Home)
        }
        //?}
        when (screen?.javaClass) {
            JoinMultiplayerScreen::class.java -> {
                if (!left && keepsVanillaServerList()) return screen
                if (!left) return lobbyPage(LobbyPage.Multiplayer)
                playing = false
                return lobbyPage(LobbyPage.Home)
            }
            SelectWorldScreen::class.java -> return lobbyPage(LobbyPage.Singleplayer)
        }
        return screen
    }

    private fun lobbyPage(page: LobbyPage): Screen {
        val open = ClientPlatform.currentScreen() as? VeyraLobbyScreen ?: return VeyraLobbyScreen(page)
        open.showPage(page)
        return open
    }
}
