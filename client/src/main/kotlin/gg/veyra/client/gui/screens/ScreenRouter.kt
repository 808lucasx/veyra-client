package gg.veyra.client.gui.screens

//? if > 1.8.9 {
import net.minecraft.client.gui.screens.Screen
//?} else {
/*import net.minecraft.client.gui.screen.Screen
*///?}
import gg.veyra.client.VeyraScreensConfig
import gg.veyra.client.MainMenuChoice
import gg.veyra.client.gui.MainMenuReplacement
import gg.veyra.client.gui.VeyraLobbyScreen
import gg.veyra.client.gui.VeyraMainMenuScreen
import gg.veyra.client.gui.pausescreen.VeyraPauseScreen
import gg.veyra.client.gui.screens.connection.ConnectionRoutes
import gg.veyra.client.gui.screens.packs.PackRoutes
import gg.veyra.client.gui.screens.realms.RealmsRoutes
import gg.veyra.client.gui.screens.settings.SettingsRoutes
import gg.veyra.client.gui.screens.world.WorldRoutes
import gg.veyra.client.gui.screens.worldoptions.WorldOptionsRoutes
import gg.veyra.client.lobby.LobbyScene
import gg.veyra.client.utils.ClientPlatform

enum class ScreenShell { Lobby, Menu, InGame }

class Routed(val screen: Screen?, val consumed: Boolean) {
    companion object {
        fun show(screen: Screen?) = Routed(screen, false)
        val Consumed = Routed(null, true)
    }
}

object ScreenRouter {
    @JvmStatic
    fun route(screen: Screen?): Routed {
        if (screen == null) WorldRoutes.forget()
        if (screen == null || screen is ShellScreen) return Routed.show(screen)
        WorldRoutes.wrapperOf(screen)?.let { return it }
        RealmsRoutes.wrapperOf(screen)?.let { return it }
        val current = ClientPlatform.currentScreen()
        val origin = originOf(current)
        val inLobby = origin == ScreenShell.Lobby
        val config = VeyraScreensConfig
        return (if (config.customSettings) SettingsRoutes.route(screen, origin) else null)
            ?: (if (config.customWorlds || inLobby) WorldRoutes.route(screen, origin) else null)
            ?: (if (config.customConnecting) ConnectionRoutes.route(screen, origin) else null)
            ?: (if (config.customSettings) PackRoutes.route(screen, origin) else null)
            ?: (if (config.customSettings) WorldOptionsRoutes.route(screen, origin) else null)
            ?: (if (config.customRealms) RealmsRoutes.route(screen, origin) else null)
            ?: Routed.show(screen)
    }

    fun originOf(current: Screen?): ScreenShell? = when (current) {
        is VeyraLobbyScreen -> ScreenShell.Lobby
        is VeyraMainMenuScreen -> ScreenShell.Menu
        is VeyraPauseScreen -> ScreenShell.InGame
        is ShellScreen -> current.shell
        else -> null
    }

    fun contextShell(): ScreenShell =
        if (!inGame() && MainMenuReplacement.choice() == MainMenuChoice.LOBBY) ScreenShell.Lobby else fallbackShell()

    fun fallbackShell(): ScreenShell = if (inGame()) ScreenShell.InGame else ScreenShell.Menu

    private fun inGame(): Boolean = ClientPlatform.inWorld() && !LobbyScene.terrainActive()

    fun lobby(): VeyraLobbyScreen? = ClientPlatform.currentScreen() as? VeyraLobbyScreen
}
