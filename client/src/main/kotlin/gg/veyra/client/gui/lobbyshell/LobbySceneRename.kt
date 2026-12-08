@file:OptIn(ExperimentalDesignUiApi::class)

package gg.veyra.client.gui.lobbyshell

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import org.polyfrost.design.ui.ExperimentalDesignUiApi
import org.polyfrost.design.ui.components.DialogButtonLayout
import org.polyfrost.design.ui.components.TextPromptDialog
import gg.veyra.client.gui.SOCIAL_ASSETS
import gg.veyra.client.lobby.LobbySceneEntry
import gg.veyra.client.lobby.LobbySceneStore

@Composable
internal fun RenameSceneDialog(entry: LobbySceneEntry, onDismiss: () -> Unit) {
    TextPromptDialog(
        title = "Rename capture",
        initial = entry.label,
        onConfirm = {
            LobbySceneStore.rename(entry, it)
            onDismiss()
        },
        onDismiss = onDismiss,
        validate = { if (it.isBlank()) "Enter a name." else null },
        subtitle = "Pick a name for this scene.",
        placeholder = entry.label,
        maxLength = LobbySceneStore.MAX_LABEL_LENGTH,
        width = 400.dp,
        buttonLayout = DialogButtonLayout.Fill,
        confirmIcon = LobbyIcons.TICK,
        dismissIcon = SOCIAL_ASSETS + "x-close.svg",
    )
}
