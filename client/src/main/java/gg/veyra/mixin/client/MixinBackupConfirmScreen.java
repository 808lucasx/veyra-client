package gg.veyra.mixin.client;

//? if > 1.8.9 {
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BackupConfirmScreen.class)
public class MixinBackupConfirmScreen {
    @Shadow @Final @Mutable
    private Runnable onCancel;

    @Shadow @Final @Mutable
    protected BackupConfirmScreen.Listener onProceed;

    @Unique
    private boolean veyra$guarded;

    @Unique
    private boolean veyra$answered;

    @Inject(method = "<init>*", at = @At("RETURN"))
    private void veyra$answerOnce(CallbackInfo ci) {
        if (veyra$guarded) return;
        veyra$guarded = true;
        Runnable cancel = onCancel;
        BackupConfirmScreen.Listener proceed = onProceed;
        onCancel = () -> {
            if (veyra$claim()) cancel.run();
        };
        onProceed = (backup, eraseCache) -> {
            if (veyra$claim()) proceed.proceed(backup, eraseCache);
        };
    }

    @Unique
    private boolean veyra$claim() {
        if (veyra$answered) return false;
        veyra$answered = true;
        return true;
    }
}
//?}
