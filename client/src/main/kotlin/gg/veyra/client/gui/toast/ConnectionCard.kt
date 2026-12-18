package gg.veyra.client.gui.toast

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import gg.veyra.client.status.StatusPage
import gg.veyra.client.utils.ClientPlatform
import org.polyfrost.compose.composables.NodeCanvas
import org.polyfrost.compose.composables.PolyModifier
import org.polyfrost.compose.composables.size
import org.polyfrost.compose.render.PolyBitmap
import org.polyfrost.compose.render.PolyColor
import org.polyfrost.compose.render.PolyFont
import org.polyfrost.compose.render.PolyShadow
import org.polyfrost.oneconfig.api.notifications.v1.Notification
import org.polyfrost.oneconfig.api.notifications.v1.NotificationType
import org.polyfrost.oneconfig.api.notifications.v1.Notifications
import org.polyfrost.oneconfig.api.notifications.v1.NotificationsManager
import kotlin.math.PI
import kotlin.math.cos

/** The illustrations include the wordmark and badge. Text and the activity dots stay live. */
internal enum class ConnectionToast(
    val headline: String,
    private val type: NotificationType,
    private val icon: String,
    illustration: String,
) {
    RETRY("Reconnecting", NotificationType.ERROR, "refresh-cw-01", "retry"),
    ONLINE("Back online", NotificationType.SUCCESS, "check-circle", "online");

    // Use real icons in OneConfig history and when the custom renderer isn't installed.
    private val iconPath = "/assets/veyra/mainmenu/$icon.svg"
    val artwork by lazy {
        PolyBitmap.fromResource("assets/veyra/notifications/$illustration.png", ConnectionToast::class.java.classLoader)
    }

    fun show() {
        // A fast recovery should never leave contradictory cards stacked on screen.
        NotificationsManager.active.filter { from(it) != null }.forEach(Notifications::dismiss)
        val hint = if (this == RETRY) StatusPage.disconnectHint() else ""
        Notifications.send(
            title = "Veyra",
            message = if (this == RETRY) "Reconnecting to Veyra…$hint" else "Reconnected to Veyra.",
            type = type,
            iconName = iconPath,
            onClick = if (hint.isEmpty()) null else Runnable { ClientPlatform.openUri(StatusPage.PAGE_URL) },
        )
    }

    companion object {
        fun from(notification: Notification): ConnectionToast? {
            val icon = notification.iconName ?: return null
            return entries.firstOrNull { it.iconPath == icon && notification.type == it.type && notification.title == "Veyra" }
        }
    }
}

private val Dots = PolyColor.hex("#CBB6FF")
private val CardShadow = PolyColor.hex("#03040C").withAlpha(0.55f)
private val Title = PolyColor.hex("#FCFBFF")

@Composable
internal fun ConnectionCard(
    style: ConnectionToast,
    art: PolyBitmap,
    modifier: PolyModifier,
    k: Float,
    hovered: Boolean,
    showStatus: Boolean,
    timeLeft: () -> Float,
) {
    val font = remember(k) { PolyFont("poppins-semibold", 12.8f * k) }
    val textWidth = remember(style, font) { font.measureTextWidth(style.headline) }
    val retry = style == ConnectionToast.RETRY
    NodeCanvas(modifier.size(CARD_WIDTH * k, 58f * k), live = retry) { x, y, w, h ->
        val r = 11f * k
        shadow(x, y, w, h, r, PolyShadow(CardShadow, 16f * k, 0f, 6f * k, 0f))
        image(art, x, y, w, h)
        if (hovered) rectStroke(x, y, w, h, Title.withAlpha(0.27f), k, r)
        val left = x + 56.5f * k
        text(style.headline, left, y + 40f * k, Title, font)
        if (retry) {
            // Three soft pulses during the normal four-second toast. Hover pauses them with the timer.
            val phase = (1f - timeLeft()) * 6 * PI
            for (i in 0..2) {
                val alpha = 0.68f + 0.32f * cos(phase - i * PI / 2).toFloat()
                val radius = 1.17f * k
                val cx = left + textWidth + (3f + i * 4f) * k
                rect(cx - radius, y + 38.85f * k - radius, radius * 2, radius * 2, Dots.withAlpha(alpha), radius)
            }
            if (showStatus) {
                text("View status", x + 100f * k, y + 22f * k, if (hovered) Title else Dots, PolyFont("poppins-medium", 8.5f * k))
            }
        }
    }
}
