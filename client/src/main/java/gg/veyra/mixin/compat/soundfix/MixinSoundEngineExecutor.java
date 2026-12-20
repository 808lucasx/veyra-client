package gg.veyra.mixin.compat.soundfix;

//? if = 1.8.9 {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.concurrent.locks.LockSupport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "io.github.moehreag.soundfix.sounds.SoundEngineExecutor", remap = false)
public class MixinSoundEngineExecutor {
    @WrapOperation(
            // SoundFix 1.1 uses flush and 1.2 uses shutDown. Only one exists in each release.
            method = {"flush()V", "shutDown()V"},
            at = @At(value = "INVOKE", target = "Ljava/lang/Thread;interrupt()V", ordinal = 0, remap = false),
            remap = false,
            require = 1
    )
    private void veyra$unparkInsteadOfInterrupt(Thread thread, Operation<Void> original) {
        LockSupport.unpark(thread);
    }
}
*///?}
