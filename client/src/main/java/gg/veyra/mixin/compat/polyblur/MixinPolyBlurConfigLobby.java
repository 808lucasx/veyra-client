package gg.veyra.mixin.compat.polyblur;

import gg.veyra.client.lobby.LobbyScene;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "org.polyfrost.polyblur.client.PolyBlurConfig", remap = false)
public class MixinPolyBlurConfigLobby {
    @Inject(method = "isEnabled", at = @At("HEAD"), cancellable = true, remap = false, require = 0, expect = 0)
    private void veyra$sharpLobby(CallbackInfoReturnable<Boolean> cir) {
        if (LobbyScene.terrainActive() || LobbyScene.INSTANCE.showing()) cir.setReturnValue(false);
    }
}
