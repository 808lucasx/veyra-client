package gg.veyra.mixin.compat.lambdynlights;

import net.minecraft.client.Minecraft;
import gg.veyra.api.lobby.LobbyApi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "dev.lambdaurora.lambdynlights.LambDynLights", remap = false)
public class MixinLambDynLights {
    @Inject(method = "onEndLevelTick", at = @At("HEAD"), cancellable = true, remap = false, require = 0, expect = 0)
    private void veyra$skipLobbyTick(CallbackInfo ci) {
        if (veyra$outsideWorld()) ci.cancel();
    }

    @Inject(method = "addLightSource", at = @At("HEAD"), cancellable = true, remap = false, require = 0, expect = 0)
    private void veyra$skipLobbySource(CallbackInfo ci) {
        if (veyra$outsideWorld()) ci.cancel();
    }

    @Inject(method = "getDynamicLightLevel", at = @At("HEAD"), cancellable = true, remap = false, require = 0, expect = 0)
    private void veyra$noLobbyLight(CallbackInfoReturnable<Double> cir) {
        if (veyra$outsideWorld()) cir.setReturnValue(0.0);
    }

    @Unique
    private static boolean veyra$outsideWorld() {
        //? if > 1.8.9 {
        return LobbyApi.isRendering() || Minecraft.getInstance().level == null;
        //?} else {
        /*return LobbyApi.isRendering() || Minecraft.getInstance().world == null;
        *///?}
    }
}
