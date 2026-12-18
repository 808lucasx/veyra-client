package gg.veyra.test

import gg.veyra.client.gui.toast.ConnectionToast
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.polyfrost.oneconfig.api.notifications.v1.Notifications
import org.polyfrost.oneconfig.api.notifications.v1.NotificationsManager

class ConnectionToastTest {
    @Test
    fun `both illustrations load at the card aspect ratio`() {
        for (style in ConnectionToast.entries) {
            val art = requireNotNull(style.artwork) { "Missing illustration for $style" }
            assertEquals(232 * art.height, 58 * art.width)
        }
    }

    @Test
    fun `recovery replaces only the reconnect card and preserves history`() {
        val existing = NotificationsManager.history.toSet()
        try {
            val other = Notifications.error("Veyra", "Reconnecting to Veyra…")
            assertNull(ConnectionToast.from(other))
            ConnectionToast.RETRY.show()
            val retry = NotificationsManager.active.single { ConnectionToast.from(it) == ConnectionToast.RETRY }

            ConnectionToast.ONLINE.show()
            assertEquals(listOf(ConnectionToast.ONLINE), NotificationsManager.active.mapNotNull(ConnectionToast::from))
            assertTrue(other in NotificationsManager.active)
            assertTrue(retry in NotificationsManager.history)
        } finally {
            for (notice in NotificationsManager.history.filterNot { it in existing }) {
                Notifications.dismiss(notice)
                NotificationsManager.removeFromHistory(notice)
            }
        }
    }
}
