package gg.veyra.client.gui.toast

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import org.polyfrost.compose.composables.NodeBox
import org.polyfrost.compose.composables.NodeCanvas
import org.polyfrost.compose.composables.NodeColumn
import org.polyfrost.compose.composables.NodeRow
import org.polyfrost.compose.composables.NodeText
import org.polyfrost.compose.composables.PolyModifier
import org.polyfrost.compose.composables.absoluteAt
import org.polyfrost.compose.composables.align
import org.polyfrost.compose.composables.background
import org.polyfrost.compose.composables.border
import org.polyfrost.compose.composables.fade
import org.polyfrost.compose.composables.fill
import org.polyfrost.compose.composables.height
import org.polyfrost.compose.composables.margin
import org.polyfrost.compose.composables.padding
import org.polyfrost.compose.composables.size
import org.polyfrost.compose.composables.tag
import org.polyfrost.compose.composables.width
import org.polyfrost.compose.layout.PolyAlign
import org.polyfrost.compose.render.PolyColor
import org.polyfrost.compose.render.PolyFont
import org.polyfrost.compose.render.PolyGradient
import org.polyfrost.compose.render.PolyShadow
import org.polyfrost.compose.render.RenderContext
import org.polyfrost.oneconfig.api.notifications.v1.Notification
import org.polyfrost.oneconfig.api.notifications.v1.NotificationAction
import org.polyfrost.oneconfig.api.notifications.v1.NotificationState
import org.polyfrost.oneconfig.api.notifications.v1.NotificationTheme
import org.polyfrost.oneconfig.api.notifications.v1.NotificationType
import org.polyfrost.oneconfig.api.notifications.v1.NotificationsManager
import kotlin.math.ceil

// Sizes are in toast units: one unit is one physical pixel once density() has run (see below).
internal const val CARD_WIDTH = 232f
private const val PAD_LEFT = 10f
private const val PAD_TOP = 10f
private const val PAD_RIGHT = 12f
private const val PAD_BOTTOM = 11f
private const val RADIUS = 10f
private const val BADGE = 26f
private const val BADGE_RADIUS = 8f
private const val GLYPH = 13f
private const val BADGE_GAP = 10f
private const val EDGE = 12f
private const val STACK_GAP = 6f
private const val STRIP = 2f
private const val TEXT_WIDTH = CARD_WIDTH - PAD_LEFT - PAD_RIGHT - BADGE - BADGE_GAP

private const val EYEBROW_SIZE = 8.5f
private const val HEADLINE_SIZE = 11f
private const val BODY_SIZE = 10f
private const val ACTION_SIZE = 9.5f
private const val MAX_LINES = 4

// Toasts never grow past what a 720p-tall layout would show at 1x, scaled to the window
private const val REFERENCE_HEIGHT = 720f

private const val ENTER_NANOS = 360_000_000L
private const val EXIT_NANOS = 240_000_000L
private const val PROGRESS_LINGER_NANOS = 600_000_000L

private const val BRAND = "Veyra"

private val CardTop = PolyColor.hex("#1C212B").withAlpha(0.95f)
private val CardBottom = PolyColor.hex("#12151C").withAlpha(0.95f)
private val EdgeTop = PolyColor.hex("#FFFFFF").withAlpha(0.13f)
private val EdgeBottom = PolyColor.hex("#FFFFFF").withAlpha(0.04f)
private val Shadow = PolyColor.hex("#000000").withAlpha(0.5f)
private val Headline = PolyColor.hex("#F1F4F9")
private val Body = PolyColor.hex("#A4ACB9")
private val StripTrack = PolyColor.hex("#FFFFFF").withAlpha(0.05f)
private val SubtleFill = PolyColor.hex("#FFFFFF").withAlpha(0.07f)
private val SubtleBorder = PolyColor.hex("#FFFFFF").withAlpha(0.09f)
private val SubtleText = PolyColor.hex("#E3E8EF")
private val DarkInk = PolyColor.hex("#101318")

/**
 * Veyra's look for OneConfig's in-game notification toasts. OneConfig still owns the queue, the timing
 * rules and the mouse handling; MixinNotificationsRenderer only swaps the composable it renders. The card
 * is compact, slides in from the screen edge and carries the notification type in a tinted badge, a soft
 * glow and a thin countdown strip along its bottom edge.
 */
object VeyraToasts {
    @JvmStatic
    val content: @Composable () -> Unit = { ToastStack() }
}

@Composable
private fun ToastStack() {
    val width = ToastBridge.viewportWidth()
    val height = ToastBridge.viewportHeight()
    if (width <= 0f || height <= 0f) return
    val k = density(ToastBridge.viewportScale(), height)

    NodeBox(PolyModifier.width(width).height(height)) {
        NodeColumn(
            gap = STACK_GAP * k,
            modifier = PolyModifier.width(width).align(PolyAlign.BottomRight).margin(bottom = EDGE * k),
        ) {
            for (notification in NotificationsManager.active) {
                key(notification.id) { Toast(notification, k) }
            }
        }
    }
}

/**
 * OneConfig draws toasts at half the GUI scale, which makes them huge at high GUI scales and tiny at 1x.
 * This returns the factor that brings the effective scale back to between 1x and what suits the window's
 * height, so the card stays a similar share of the screen whatever the GUI scale.
 */
internal fun density(scale: Float, viewHeight: Float): Float {
    if (scale <= 0f || viewHeight <= 0f) return 1f
    val ceiling = (viewHeight * scale / REFERENCE_HEIGHT).coerceAtLeast(0.75f)
    val effective = scale.coerceIn(minOf(1f, ceiling), ceiling)
    return effective / scale
}

@Composable
private fun Toast(notification: Notification, k: Float) {
    // 1 = fully off screen to the right, 0 = resting; slightly below 0 while it settles
    var slide by remember { mutableFloatStateOf(1f) }
    val alpha = remember { mutableFloatStateOf(0f) }
    val opaque by remember { derivedStateOf { alpha.floatValue >= 1f } }
    val fadeAlpha = remember { { alpha.floatValue } }
    val timeLeft = remember { mutableFloatStateOf(1f) }
    val progress = remember { mutableFloatStateOf(notification.progressOrNull() ?: 0f) }

    LaunchedEffect(notification.id) {
        val enterStart = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val t = ((now - enterStart).coerceAtLeast(0L).toFloat() / ENTER_NANOS).coerceIn(0f, 1f)
            slide = 1f - easeOutBack(t)
            alpha.floatValue = easeOutCubic((t * 1.6f).coerceAtMost(1f))
            notification.progressOrNull()?.let { progress.floatValue = it }
            if (t >= 1f) break
        }
        slide = 0f
        alpha.floatValue = 1f

        var revision = notification.state.revision
        var remaining = durationNanos(notification)
        var completedAt = -1L
        var last = withFrameNanos { it }
        while (!notification.state.dismissRequested) {
            val now = withFrameNanos { it }
            val dt = now - last
            last = now
            val state = notification.state
            if (state.revision != revision) {
                revision = state.revision
                remaining = durationNanos(notification)
                completedAt = -1L
            }
            if (tracksProgress(notification, state)) {
                val value = notification.progressOrNull(state)
                if (value != null) progress.floatValue = value
                if (value == null || value < 1f) {
                    completedAt = -1L
                } else {
                    if (completedAt < 0L) completedAt = now
                    if (now - completedAt >= PROGRESS_LINGER_NANOS) break
                }
                continue
            }
            completedAt = -1L
            if (notification.persistent) continue
            if (!state.hovered) remaining -= dt
            timeLeft.floatValue = (remaining.toFloat() / durationNanos(notification)).coerceIn(0f, 1f)
            if (remaining <= 0L) break
        }
        timeLeft.floatValue = 0f

        val exitStart = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val t = ((now - exitStart).coerceAtLeast(0L).toFloat() / EXIT_NANOS).coerceIn(0f, 1f)
            slide = easeInCubic(t)
            alpha.floatValue = 1f - easeInQuad(t)
            if (t >= 1f) break
        }
        NotificationsManager.dismiss(notification)
    }

    val state = notification.state
    val accent = accentOf(state.type)
    val hasProgress = tracksProgress(notification, state)
    val showTimer = !hasProgress && !notification.persistent && notification.actions.isEmpty()
    val strip: (() -> Float)? = when {
        hasProgress -> ({ progress.floatValue })
        showTimer -> ({ timeLeft.floatValue })
        else -> null
    }
    val hovered = state.hovered
    val travel = (CARD_WIDTH + EDGE) * k

    NodeBox(modifier = PolyModifier.align(PolyAlign.Right).margin(right = EDGE * k - slide * travel)) {
        val connection = ConnectionToast.from(notification)
        val art = connection?.artwork
        if (connection != null && art != null) {
            ConnectionCard(
                connection, art,
                PolyModifier.tag(ToastBridge.bodyTag(notification)).fade(if (opaque) null else fadeAlpha),
                k, hovered, notification.onClick != null,
            ) { timeLeft.floatValue }
            return@NodeBox
        }
        NodeColumn(
            gap = 8f * k,
            modifier = PolyModifier
                .width(CARD_WIDTH * k)
                .padding(left = PAD_LEFT * k, top = PAD_TOP * k, right = PAD_RIGHT * k, bottom = PAD_BOTTOM * k)
                .tag(ToastBridge.bodyTag(notification))
                .fade(if (opaque) null else fadeAlpha),
        ) {
            // Absolute children don't count towards the card's size; this one fills the content box and
            // draws the whole card behind the content, padding included
            NodeCanvas(PolyModifier.absoluteAt(0f, 0f).fill(), live = strip != null) { x, y, w, h ->
                drawCard(x, y, w + (PAD_LEFT + PAD_RIGHT) * k, h + (PAD_TOP + PAD_BOTTOM) * k, k, accent, hovered, strip?.invoke())
            }
            NodeRow(gap = BADGE_GAP * k) {
                Badge(notification, state.type, accent, k)
                ToastText(state, accent, k)
            }
            if (notification.actions.isNotEmpty()) {
                NodeRow(gap = 6f * k, modifier = PolyModifier.margin(left = (BADGE + BADGE_GAP) * k)) {
                    for (action in notification.actions) ActionPill(notification, action, state.type, accent, k)
                }
            }
        }
    }
}

private fun RenderContext.drawCard(x: Float, y: Float, w: Float, h: Float, k: Float, accent: PolyColor, hovered: Boolean, strip: Float?) {
    val r = RADIUS * k
    shadow(x, y, w, h, r, PolyShadow(Shadow, 18f * k, 0f, 6f * k, 0f))
    val top = if (hovered) CardTop.lighten(0.05f) else CardTop
    rectGradient(x, y, w, h, PolyGradient.vertical(top, CardBottom), r)
    // the type's colour washes in from behind the badge
    rectGradient(x, y, w * 0.6f, h, PolyGradient.horizontal(accent.withAlpha(if (hovered) 0.2f else 0.14f), accent.withAlpha(0)), r)
    if (strip != null) {
        val thickness = STRIP * k
        save()
        clipRRect(x, y, w, h, r)
        rect(x, y + h - thickness, w, thickness, StripTrack)
        val filled = w * strip.coerceIn(0f, 1f)
        if (filled > 0f) {
            rectGradient(x, y + h - thickness, filled, thickness, PolyGradient.horizontal(accent.withAlpha(0.55f), accent))
        }
        restore()
    }
    val edge = if (hovered) accent.withAlpha(0.45f) else EdgeTop
    rectStrokeGradient(x, y, w, h, edge, EdgeBottom, k.coerceAtLeast(1f), r)
}

@Composable
private fun Badge(notification: Notification, type: NotificationType, accent: PolyColor, k: Float) {
    val custom = notification.icon
    val size = BADGE * k
    if (custom != null) {
        NodeCanvas(PolyModifier.size(size, size).align(PolyAlign.Top)) { x, y, w, h ->
            val s = minOf(w / custom.width, h / custom.height)
            image(custom, x + (w - custom.width * s) / 2f, y + (h - custom.height * s) / 2f, custom.width * s, custom.height * s)
        }
        return
    }
    val path = iconPath(notification, type)
    NodeCanvas(PolyModifier.size(size, size).align(PolyAlign.Top)) { x, y, w, h ->
        val r = BADGE_RADIUS * k
        rectGradient(x, y, w, h, PolyGradient.vertical(accent.withAlpha(0.26f), accent.withAlpha(0.12f)), r)
        rectStroke(x, y, w, h, accent.withAlpha(0.32f), k.coerceAtLeast(1f), r)
        val glyph = GLYPH * k
        val pixels = ceil(glyph * ToastBridge.viewportScale() * 2f).toInt()
        val mask = ToastBridge.mask(path, pixels) ?: return@NodeCanvas
        image(mask, x + (w - glyph) / 2f, y + (h - glyph) / 2f, glyph, glyph, 0f, 0f, 1f, 1f, accent.lighten(0.15f))
    }
}

@Composable
private fun ToastText(state: NotificationState, accent: PolyColor, k: Float) {
    val titleFont = NotificationTheme.fontTitle
    val bodyFont = NotificationTheme.fontBody
    // Most Veyra toasts are titled "Veyra": show that as a small label and let the message lead
    val branded = state.title.isBlank() || state.title.equals(BRAND, ignoreCase = true)
    NodeColumn(gap = 3f * k) {
        if (branded) {
            NodeText(BRAND.uppercase(), color = accent.lighten(0.1f), fontSize = EYEBROW_SIZE * k, font = titleFont)
            Lines(state.message, Headline, HEADLINE_SIZE * k, titleFont, k)
        } else {
            Lines(state.title, Headline, HEADLINE_SIZE * k, titleFont, k)
            Lines(state.message, Body, BODY_SIZE * k, bodyFont, k)
        }
    }
}

@Composable
private fun Lines(text: String, color: PolyColor, size: Float, font: String?, k: Float) {
    if (text.isBlank()) return
    val lines = remember(text, size, font) {
        wrapText(text, TEXT_WIDTH * k, if (font != null) PolyFont(font, size) else PolyFont.default(size))
    }
    NodeColumn(gap = 1f * k) {
        for (line in lines) NodeText(line, color = color, fontSize = size, font = font)
    }
}

@Composable
private fun ActionPill(notification: Notification, action: NotificationAction, type: NotificationType, accent: PolyColor, k: Float) {
    val hovered = action.enabled && ToastBridge.hoveredAction() === action
    val fill = when {
        action.primary -> if (hovered) accent.lighten(0.12f) else accent
        else -> if (hovered) SubtleFill.lighten(0.08f) else SubtleFill
    }
    val ink = when {
        !action.primary -> SubtleText
        type == NotificationType.WARNING -> DarkInk
        else -> PolyColor.WHITE
    }
    val dim = if (action.enabled) 1f else NotificationTheme.disabledAlpha
    var modifier = PolyModifier
        .background(fill.multiplyAlpha(dim), 6f * k)
        .padding(horizontal = 9f * k, vertical = 4f * k)
        .tag(ToastBridge.actionTag(notification, action))
    if (!action.primary) modifier = modifier.border(SubtleBorder, k.coerceAtLeast(1f), 6f * k)
    NodeBox(modifier = modifier) {
        NodeText(action.label, color = ink.multiplyAlpha(dim), fontSize = ACTION_SIZE * k, font = NotificationTheme.fontTitle)
    }
}

private fun accentOf(type: NotificationType): PolyColor = when (type) {
    NotificationType.SUCCESS -> NotificationTheme.success
    NotificationType.ERROR -> NotificationTheme.error
    NotificationType.WARNING -> NotificationTheme.warning
    NotificationType.PROGRESS -> NotificationTheme.accent.lighten(0.1f)
    NotificationType.INFO -> NotificationTheme.info
}

private fun iconPath(notification: Notification, type: NotificationType): String {
    notification.iconName?.let { name ->
        if (name.endsWith(".svg")) return if (name.startsWith("/")) name else "/$name"
        val folder = NotificationTheme.iconFolder
        return if (folder != null) "/assets/oneconfig/ico/$folder/$name.svg" else "/assets/oneconfig/ico/$name.svg"
    }
    // bare glyphs read better inside the badge than OneConfig's circled icons
    val glyph = when (type) {
        NotificationType.SUCCESS -> "tick"
        NotificationType.ERROR -> "close"
        NotificationType.WARNING -> "warning"
        NotificationType.PROGRESS -> "refresh"
        NotificationType.INFO -> "bell"
    }
    return "/assets/oneconfig/ico/$glyph.svg"
}

private fun tracksProgress(notification: Notification, state: NotificationState): Boolean =
    !state.progressEnded && (state.progressValue != null || notification.progress != null)

private fun durationNanos(notification: Notification): Long =
    notification.durationMillis.coerceIn(1L, Long.MAX_VALUE / 1_000_000L) * 1_000_000L

internal fun wrapText(text: String, maxWidth: Float, font: PolyFont, maxLines: Int = MAX_LINES): List<String> {
    if (text.isEmpty()) return emptyList()
    if (font.measureTextWidth(text) <= maxWidth) return listOf(text)
    val lines = ArrayList<String>()
    var current = ""
    for (word in text.split(' ')) {
        val candidate = if (current.isEmpty()) word else "$current $word"
        if (current.isEmpty() || font.measureTextWidth(candidate) <= maxWidth) {
            current = candidate
        } else {
            lines += current
            current = word
        }
    }
    if (current.isNotEmpty()) lines += current
    if (lines.size <= maxLines) return lines
    val kept = lines.subList(0, maxLines).toMutableList()
    var last = kept.last()
    while (last.isNotEmpty() && font.measureTextWidth("$last…") > maxWidth) last = last.dropLast(1)
    kept[kept.lastIndex] = last.trimEnd() + "…"
    return kept
}

private fun easeOutCubic(t: Float): Float {
    val x = 1f - t
    return 1f - x * x * x
}

private fun easeInCubic(t: Float): Float = t * t * t

private fun easeInQuad(t: Float): Float = t * t

// A gentle overshoot (about 4%) so the card settles instead of stopping dead
private fun easeOutBack(t: Float): Float {
    val c1 = 0.9f
    val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}
