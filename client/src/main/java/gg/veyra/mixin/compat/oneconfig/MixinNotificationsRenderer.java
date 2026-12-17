package gg.veyra.mixin.compat.oneconfig;

import gg.veyra.client.gui.toast.VeyraToasts;
import kotlin.jvm.functions.Function2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Renders OneConfig's notification toasts with Veyra's card (see {@link VeyraToasts}). Only the composable
 * handed to the toast runtime changes: OneConfig keeps the queue, the timing and the mouse handling.
 */
@Pseudo
@Mixin(targets = "org.polyfrost.oneconfig.api.notifications.v1.NotificationsRenderer", remap = false)
public abstract class MixinNotificationsRenderer {
    @ModifyArg(
        method = "runtime",
        at = @At(value = "INVOKE", target = "Lorg/polyfrost/compose/runtime/PolyComposeRuntime;setContent(Lkotlin/jvm/functions/Function2;)V", remap = false),
        remap = false,
        require = 0
    )
    private Function2<?, ?, ?> veyra$toasts(Function2<?, ?, ?> content) {
        return VeyraToasts.getContent();
    }
}
