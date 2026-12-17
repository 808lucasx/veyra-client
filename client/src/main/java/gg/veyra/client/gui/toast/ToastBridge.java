package gg.veyra.client.gui.toast;

import org.polyfrost.compose.render.PolyBitmap;
import org.polyfrost.oneconfig.api.notifications.v1.Notification;
import org.polyfrost.oneconfig.api.notifications.v1.NotificationAction;
import org.polyfrost.oneconfig.api.notifications.v1.SvgMask;
import org.polyfrost.oneconfig.api.notifications.v1.ToastHit;
import org.polyfrost.oneconfig.api.notifications.v1.ToastInput;
import org.polyfrost.oneconfig.api.notifications.v1.ToastViewport;

/**
 * Reaches the parts of OneConfig's toast renderer that Kotlin marks {@code internal}: the viewport the
 * renderer lays toasts out in, and the hit tags its hover and click handling looks for. Java sees them as
 * the public classes they are in bytecode, so Veyra's toasts keep OneConfig's input handling unchanged.
 */
public final class ToastBridge {
    private ToastBridge() {
    }

    public static float viewportWidth() {
        return ToastViewport.INSTANCE.getWidth();
    }

    public static float viewportHeight() {
        return ToastViewport.INSTANCE.getHeight();
    }

    public static float viewportScale() {
        return ToastViewport.INSTANCE.getScale();
    }

    public static Object bodyTag(Notification notification) {
        return new ToastHit.Body(notification);
    }

    public static Object actionTag(Notification notification, NotificationAction action) {
        return new ToastHit.Action(notification, action);
    }

    public static NotificationAction hoveredAction() {
        return ToastInput.INSTANCE.getHoveredAction();
    }

    /** A white mask of the SVG at {@code resourcePath}, cached by OneConfig and tinted when drawn. */
    public static PolyBitmap mask(String resourcePath, int pixelSize) {
        return SvgMask.INSTANCE.get(resourcePath, pixelSize, -1);
    }
}
