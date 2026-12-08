package gg.veyra.client.gui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import gg.veyra.client.gui.lobbyshell.LobbyLayout
import gg.veyra.client.gui.lobbyshell.LobbyPage
import gg.veyra.client.gui.lobbyshell.LobbyShell
import gg.veyra.client.gui.lobbyshell.PageScrim
import gg.veyra.client.gui.screens.ScreenShell
import gg.veyra.client.gui.screens.ShellPanel
import gg.veyra.client.utils.ClientPlatform

@Composable
internal fun SettingsLobbyPage(lobby: LobbyShell) {
    Box(Modifier.fillMaxSize()) {
        PageScrim()
        ShellPanel(
            "Settings",
            { lobby.show(LobbyPage.Home) },
            ScreenShell.Lobby,
            Modifier
                .padding(start = LobbyLayout.Margin, end = LobbyLayout.Margin, top = LobbyLayout.Top, bottom = LobbyLayout.PageBottom)
                .fillMaxSize(),
        ) {
            SettingsBody({ ClientPlatform.currentScreen() })
        }
    }
}
