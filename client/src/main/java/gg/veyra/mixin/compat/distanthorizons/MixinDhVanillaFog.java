package gg.veyra.mixin.compat.distanthorizons;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

//? if dh {
import gg.veyra.compat.distanthorizons.DhLobbyGuard;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//?}

@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.common.commonMixins.MixinVanillaFogCommon", remap = false)
public abstract class MixinDhVanillaFog {
    //? if dh {
    //? if >= 1.21.6 {
    @Inject(method = "cancelFog()Z", at = @At("HEAD"), cancellable = true, remap = false, require = 0, expect = 0)
    //?} else {
    /*@Inject(method = "cancelFog", at = @At("HEAD"), cancellable = true, remap = false, require = 0, expect = 0)
    *///?}
    private static void veyra$keepLobbyFog(CallbackInfoReturnable<Boolean> cir) {
        if (DhLobbyGuard.skipRender()) {
            cir.setReturnValue(false);
        }
    }
    //?}
}
