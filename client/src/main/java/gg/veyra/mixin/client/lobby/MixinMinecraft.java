package gg.veyra.mixin.client.lobby;

//? if > 1.8.9 {
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.main.GameConfig;
import net.minecraft.client.multiplayer.ClientLevel;
import gg.veyra.client.lobby.LobbyCapture;
import gg.veyra.client.lobby.LobbyScene;
import gg.veyra.client.lobby.StartupOverlay;
import gg.veyra.client.gui.pausescreen.PauseRouter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MixinMinecraft {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void veyra$noteQuickPlay(GameConfig config, CallbackInfo ci) {
        StartupOverlay.noteQuickPlay(config.quickPlay.isEnabled());
    }

    @Inject(method = "runTick", at = @At("HEAD"))
    private void veyra$stepLobbyClock(boolean advanceGameTime, CallbackInfo ci) {
        LobbyScene.onFrameStart();
    }

    //? if >= 26.2 {
    @ModifyExpressionValue(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;isPausing()Z"))
    //?} else {
    /*@ModifyExpressionValue(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;isPauseScreen()Z"))
    *///?}
    private boolean veyra$holdPause(boolean original) {
        return original || PauseRouter.holdsPause();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void veyra$tickLobby(CallbackInfo ci) {
        LobbyScene.onClientTick();
        LobbyCapture.onClientTick();
    }

    //? if >= 1.21.10 {
    @Inject(method = "setLevel", at = @At("HEAD"))
    private void veyra$releaseLobby(ClientLevel level, CallbackInfo ci) {
        LobbyScene.stop();
    }
    //?} else {
    /*@Inject(method = "setLevel", at = @At("HEAD"))
    private void veyra$releaseLobby(CallbackInfo ci) {
        LobbyScene.stop();
    }
    *///?}

    //? if >= 1.21.11 {
    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
    private void veyra$captureOnLeave(Screen screen, boolean keepResourcePacks, boolean stopSound, CallbackInfo ci) {
        if (((Minecraft) (Object) this).isRunning()) LobbyCapture.onLeave();
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("RETURN"))
    private void veyra$landLeaveCapture(Screen screen, boolean keepResourcePacks, boolean stopSound, CallbackInfo ci) {
        LobbyCapture.drain();
    }
    //?} else {
    /*@Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V", at = @At("HEAD"))
    private void veyra$captureOnLeave(Screen screen, boolean keepResourcePacks, CallbackInfo ci) {
        if (((Minecraft) (Object) this).isRunning()) LobbyCapture.onLeave();
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V", at = @At("RETURN"))
    private void veyra$landLeaveCapture(Screen screen, boolean keepResourcePacks, CallbackInfo ci) {
        LobbyCapture.drain();
    }
    *///?}

    //? if >= 1.21.11 {
    @Inject(method = "updateLevelInEngines(Lnet/minecraft/client/multiplayer/ClientLevel;Z)V", at = @At("HEAD"))
    private void veyra$releaseLobbyEngines(ClientLevel level, boolean stopSound, CallbackInfo ci) {
        if (level == null) LobbyScene.stop();
    }
    //?} else {
    /*@Inject(method = "updateLevelInEngines", at = @At("HEAD"))
    private void veyra$releaseLobbyEngines(ClientLevel level, CallbackInfo ci) {
        if (level == null) LobbyScene.stop();
    }
    *///?}

    @Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
    private void veyra$noLobbyPause(CallbackInfo ci) {
        if (LobbyScene.terrainActive()) ci.cancel();
    }
}
//?} else {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.io.File;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.chat.ChatGui;
import net.minecraft.client.render.pipeline.RenderTarget;
import net.minecraft.client.render.platform.GLX;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;
import org.polyfrost.compose.minecraft.screen.ComposeScreen;
import gg.veyra.client.gui.pausescreen.PauseRouter;
import gg.veyra.client.lobby.LobbyCapture;
import gg.veyra.client.lobby.LobbyScene;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

@Mixin(Minecraft.class)
public class MixinMinecraft {
    @Shadow
    volatile boolean running;

    @Unique
    private Runnable veyra$pendingScreenshot;

    @WrapOperation(method = "handleGuiKeyBindings", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Screenshot;take(Ljava/io/File;IILnet/minecraft/client/render/pipeline/RenderTarget;)Lnet/minecraft/text/Text;"))
    private Text veyra$deferComposeScreenshot(File dir, int width, int height, RenderTarget target, Operation<Text> original) {
        Minecraft self = (Minecraft) (Object) this;
        if (!(self.screen instanceof ComposeScreen)) return original.call(dir, width, height, target);
        veyra$pendingScreenshot = () -> {
            Text message = original.call(dir, width, height, target);
            if (message != null) self.gui.getChat().addMessage(message);
        };
        return null;
    }

    @WrapWithCondition(method = "handleGuiKeyBindings", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/chat/ChatGui;addMessage(Lnet/minecraft/text/Text;)V"))
    private boolean veyra$skipDeferredScreenshotMessage(ChatGui chat, Text message) {
        return message != null;
    }

    @Inject(method = "runGame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/pipeline/RenderTarget;draw(II)V", shift = At.Shift.AFTER))
    private void veyra$takeDeferredScreenshot(CallbackInfo ci) {
        Runnable pending = veyra$pendingScreenshot;
        if (pending == null) return;
        veyra$pendingScreenshot = null;
        pending.run();
    }

    @Inject(method = "runGame", at = @At("HEAD"))
    private void veyra$stepLobbyClock(CallbackInfo ci) {
        LobbyScene.onFrameStart();
    }

    @ModifyExpressionValue(method = "runGame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/Screen;shouldPauseGame()Z"))
    private boolean veyra$holdPause(boolean original) {
        return original || PauseRouter.holdsPause();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void veyra$tickLobby(CallbackInfo ci) {
        LobbyScene.onClientTick();
        LobbyCapture.onClientTick();
    }

    @Inject(method = "setWorld(Lnet/minecraft/client/world/ClientWorld;Ljava/lang/String;)V", at = @At("HEAD"))
    private void veyra$releaseLobby(ClientWorld world, String message, CallbackInfo ci) {
        LobbyScene.stop();
    }

    @Inject(method = "setWorld(Lnet/minecraft/client/world/ClientWorld;Ljava/lang/String;)V", at = @At("HEAD"))
    private void veyra$captureOnLeave(ClientWorld world, String message, CallbackInfo ci) {
        if (world == null && running) LobbyCapture.onLeave();
    }

    @Inject(method = "setWorld(Lnet/minecraft/client/world/ClientWorld;Ljava/lang/String;)V", at = @At("RETURN"))
    private void veyra$landLeaveCapture(ClientWorld world, String message, CallbackInfo ci) {
        if (world == null) LobbyCapture.drain();
    }

    @Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
    private void veyra$noLobbyPause(CallbackInfo ci) {
        if (LobbyScene.terrainActive()) ci.cancel();
    }

    @Inject(method = "runGame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/pipeline/RenderTarget;draw(II)V"))
    private void veyra$disableExtraTextureUnitsBeforeBlit(CallbackInfo ci) {
        for (int unit = 1; unit <= 3; unit++) {
            GlStateManager.activeTexture(GLX.GL_TEXTURE0 + unit);
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GlStateManager.disableTexture();
        }
        GlStateManager.activeTexture(GLX.GL_TEXTURE0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }
}
*///?}
