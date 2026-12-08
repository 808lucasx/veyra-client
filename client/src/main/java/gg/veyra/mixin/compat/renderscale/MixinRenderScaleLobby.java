package gg.veyra.mixin.compat.renderscale;

//? if >= 1.21.4 {
import gg.veyra.client.lobby.LobbyScene;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "dev.zelo.renderscale.RenderScale", remap = false)
public abstract class MixinRenderScaleLobby {
    @Unique private boolean veyra$lobbyNative;
    @Unique private boolean veyra$targetReady;
    @Unique private boolean veyra$skippedScale;

    @Shadow public abstract void resizeRenderTarget();

    @Inject(method = "getRenderScaleFactor", at = @At("HEAD"), cancellable = true, require = 0)
    private void veyra$nativeLobby(CallbackInfoReturnable<Double> cir) {
        if (LobbyScene.showing()) cir.setReturnValue(1.0);
    }

    @Inject(method = "setShouldScale", at = @At("HEAD"), cancellable = true, require = 0)
    private void veyra$keepLobbyTarget(boolean shouldScale, CallbackInfo ci) {
        if (shouldScale) {
            veyra$skippedScale = veyra$targetReady && LobbyScene.showing();
            veyra$targetReady = true;
            if (veyra$skippedScale) ci.cancel();
        } else if (veyra$skippedScale) {
            veyra$skippedScale = false;
            ci.cancel();
        }
    }

    @Inject(method = "updateDynamicScale", at = @At("RETURN"), require = 0)
    private void veyra$resizeForLobby(CallbackInfo ci) {
        boolean lobby = LobbyScene.showing();
        if (lobby == veyra$lobbyNative) return;
        veyra$lobbyNative = lobby;
        resizeRenderTarget();
    }
}
//?}
