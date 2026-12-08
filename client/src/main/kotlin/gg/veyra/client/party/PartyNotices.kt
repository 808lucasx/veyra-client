package gg.veyra.client.party

import org.polyfrost.oneconfig.api.notifications.v1.Notification
import org.polyfrost.oneconfig.api.notifications.v1.NotificationAction
import org.polyfrost.oneconfig.api.notifications.v1.Notifications
import org.polyfrost.oneconfig.api.notifications.v1.NotificationsManager
import gg.veyra.client.gui.VeyraLobbyScreen
import gg.veyra.client.gui.SocialOverlayScreen
import gg.veyra.client.social.SocialOverlay
import gg.veyra.client.utils.ClientPlatform

internal object PartyNotices {
    const val INVITE_MS = 30_000f
    const val MOVE_MS = 60_000f

    fun send(
        message: String,
        duration: Float,
        join: String,
        onJoin: () -> Unit,
        dismiss: String? = null,
        onDismiss: () -> Unit = {},
    ): Notification {
        val builder = Notifications.builder("Veyra", message)
            .duration(duration)
            .action(NotificationAction(join, primary = true, onClick = { ClientPlatform.runOnMain(onJoin) }))
        if (dismiss != null) builder.action(NotificationAction(dismiss, onClick = { ClientPlatform.runOnMain(onDismiss) }))
        return builder.send()
    }

    fun retire(notification: Notification) = NotificationsManager.remove(notification)

    fun showDialogs() = ClientPlatform.runOnMain {
        when (ClientPlatform.currentScreen()) {
            is SocialOverlayScreen, is VeyraLobbyScreen -> Unit
            else -> SocialOverlay.open()
        }
    }
}
