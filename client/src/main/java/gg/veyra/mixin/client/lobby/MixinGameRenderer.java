package gg.veyra.mixin.client.lobby;

//? if > 1.8.9 {
//? if >= 26.1 {
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
//?}
import net.minecraft.client.renderer.GameRenderer;
import gg.veyra.client.lobby.LobbyScene;
//? if < 26.3 {
/*import gg.veyra.client.lobby.LobbySky;
import gg.veyra.mixin.client.access.GameRendererAccessor;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class MixinGameRenderer {
    //? if >= 26.1 {
    @ModifyExpressionValue(method = "extract", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;level:Lnet/minecraft/client/multiplayer/ClientLevel;"))
    private ClientLevel veyra$embeddedLobbyOwnsLevel(ClientLevel original) {
        return LobbyScene.ownsFrame() ? null : original;
    }

    // Publish the current camera and avatar positions before Compose samples the tags.
    //? if >= 26.2 {
    @Inject(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V"))
    //?} else {
    /*@Inject(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;extractGui(Lnet/minecraft/client/DeltaTracker;ZZ)V"))
    *///?}
    private void veyra$extractLobby(DeltaTracker deltaTracker, boolean advanceGameTime, CallbackInfo ci) {
        if (advanceGameTime) LobbyScene.extractLobby((GameRenderer) (Object) this, deltaTracker);
    }
    //?}

    @Inject(method = "render", at = @At("HEAD"))
    private void veyra$beginLobbyRender(CallbackInfo ci) {
        LobbyScene.onRenderHead();
    }

    //? if >= 1.21.8 {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;endFrame()V"))
    //?} else {
    /*@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V", shift = At.Shift.AFTER))
    *///?}
    private void veyra$endLobbyRender(CallbackInfo ci) {
        LobbyScene.onLevelRendered();
    }

    //? if < 26.1 {
    /*@Inject(method = "render", at = @At("RETURN"))
    private void veyra$captureLobbyFrame(CallbackInfo ci) {
        LobbyScene.onLevelRendered();
    }
    *///?}

    //? if >= 26.3 {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;applyPostEffects()V"))
    private void veyra$drawLobbyHolograms(CallbackInfo ci) {
        LobbyScene.drawHolograms((GameRenderer) (Object) this);
    }
    //?}

    //? if >= 26.2 && < 26.3 {
    /*@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;render", shift = At.Shift.AFTER), require = 0)
    *///?} elif >= 26.1 && < 26.2 {
    /*@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel", shift = At.Shift.AFTER), require = 0)
    *///?} elif >= 1.21.10 && < 26.1 {
    /*@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V", shift = At.Shift.AFTER), require = 0)
    *///?} elif < 1.21.4 {
    /*@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V", shift = At.Shift.AFTER), require = 0)
    *///?}
    //? if < 26.3 {
    /*private void veyra$processLobbyPost(CallbackInfo ci) {
        veyra$lobbyPostDone = true;
        veyra$lobbyPost();
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void veyra$processLobbyPostFallback(CallbackInfo ci) {
        if (!veyra$lobbyPostDone) veyra$lobbyPost();
        veyra$lobbyPostDone = false;
    }

    @Unique
    private boolean veyra$lobbyPostDone;

    @Unique
    private void veyra$lobbyPost() {
        GameRenderer renderer = (GameRenderer) (Object) this;
        if (!LobbyScene.terrainActive()) return;
        LobbyScene.drawHolograms(renderer);
        //? if < 26.1
        /^LobbyScene.onLevelDrawn(renderer, true);^/
        //? if >= 1.21.4 {
        /^LobbySky.INSTANCE.process(renderer, ((GameRendererAccessor) renderer).veyra$resourcePool());
        ^///?} else {
        /^LobbySky.INSTANCE.process(renderer);
        ^///?}
    }

    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void veyra$hideLobbyHand(CallbackInfo ci) {
        if (LobbyScene.terrainActive()) ci.cancel();
    }

    //? if < 1.21.4 {
    /^@Inject(method = "reloadShaders", at = @At("HEAD"))
    private void veyra$reloadLobbyChain(CallbackInfo ci) {
        LobbySky.reload();
    }
    ^///?}
    *///?}
}
//?} else {
/*import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.texture.DynamicTexture;
import org.joml.Vector4f;
import gg.veyra.client.gui.pausescreen.PauseStage;
import gg.veyra.client.lobby.LobbyLegacyRender;
import gg.veyra.client.lobby.LobbyScene;
import gg.veyra.client.lobby.LobbySky;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class MixinGameRenderer {
    @Shadow
    private float fogRed;

    @Shadow
    private float fogGreen;

    @Shadow
    private float fogBlue;

    @Shadow
    private boolean lightMapDirty;

    @Shadow
    private float lightMapFlicker;

    @Shadow
    @Final
    private int[] lightMapPixels;

    @Shadow
    @Final
    private DynamicTexture lightmapTexture;

    @Inject(method = "render(FJ)V", at = @At("HEAD"))
    private void veyra$beginLobbyRender(float tickDelta, long startTime, CallbackInfo ci) {
        LobbyScene.onRenderHead(tickDelta);
    }

    @Inject(method = "render(FJ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/GameRenderer;renderWorld(FJ)V", shift = At.Shift.AFTER))
    private void veyra$processLobbyPost(float tickDelta, long startTime, CallbackInfo ci) {
        GameRenderer renderer = (GameRenderer) (Object) this;
        if (!LobbyScene.terrainActive()) return;
        LobbyScene.onLevelDrawn(renderer, false);
        LobbySky.INSTANCE.process(renderer);
    }

    @Inject(method = "render(IFJ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/world/WorldRenderer;render(Lnet/minecraft/client/render/block/BlockLayer;DILnet/minecraft/entity/Entity;)I", ordinal = 0, shift = At.Shift.AFTER))
    private void veyra$lobbyTerrainDrawn(int anaglyphRenderPass, float tickDelta, long renderTimeLimit, CallbackInfo ci) {
        LobbyScene.onTerrainDrawn();
    }

    @Inject(method = "render(FJ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/Screen;render(IIF)V"))
    private void veyra$endLobbyRender(float tickDelta, long startTime, CallbackInfo ci) {
        if (LobbyScene.terrainActive()) LobbyLegacyRender.restoreGuiState((GameRenderer) (Object) this);
        LobbyScene.onLevelRendered();
    }

    @Inject(method = "render(FJ)V", at = @At("RETURN"))
    private void veyra$finishLobbyFrame(float tickDelta, long startTime, CallbackInfo ci) {
        LobbyScene.onLevelRendered();
    }

    @Inject(method = "render(IFJ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/platform/GlStateManager;clear(I)V", ordinal = 1))
    private void veyra$captureLobbyDepth(int anaglyphRenderPass, float tickDelta, long renderTimeLimit, CallbackInfo ci) {
        if (!LobbyScene.terrainActive()) return;
        LobbyScene.drawHolograms(tickDelta);
        LobbySky.captureDepth();
    }

    @Inject(method = "reload", at = @At("HEAD"))
    private void veyra$reloadLobbyChain(CallbackInfo ci) {
        LobbySky.reload();
    }

    @ModifyReturnValue(method = "getFov", at = @At("RETURN"))
    private float veyra$lobbyFov(float original) {
        return PauseStage.fov(LobbyScene.cameraFov(original));
    }

    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void veyra$hideLobbyHand(CallbackInfo ci) {
        if (LobbyScene.terrainActive()) ci.cancel();
    }

    @Inject(method = "renderAxisIndicators", at = @At("HEAD"), cancellable = true)
    private void veyra$hideLobbyAxes(CallbackInfo ci) {
        if (LobbyScene.terrainActive()) ci.cancel();
    }

    @Inject(method = "applyViewBobbing", at = @At("HEAD"), cancellable = true)
    private void veyra$stillLobbyCamera(CallbackInfo ci) {
        if (LobbyScene.terrainActive()) ci.cancel();
    }

    @Inject(method = "updateLightMap", at = @At("HEAD"), cancellable = true)
    private void veyra$lobbyLightmap(float tickDelta, CallbackInfo ci) {
        if (!LobbyScene.terrainActive()) return;
        ci.cancel();
        if (!lightMapDirty) return;
        lightMapDirty = false;
        LobbySky.INSTANCE.legacyLightmap(Minecraft.getInstance().world, lightMapPixels, lightMapFlicker, tickDelta);
        lightmapTexture.upload();
    }

    @Inject(method = "setupClearColor", at = @At("RETURN"))
    private void veyra$lobbyFogColor(float tickDelta, CallbackInfo ci) {
        if (!LobbyScene.terrainActive()) return;
        Vector4f tinted = LobbySky.fogColor(new Vector4f(fogRed, fogGreen, fogBlue, 1f));
        fogRed = tinted.x;
        fogGreen = tinted.y;
        fogBlue = tinted.z;
        GlStateManager.clearColor(fogRed, fogGreen, fogBlue, 0f);
    }

    @Inject(method = "setupFog", at = @At("RETURN"))
    private void veyra$shapeLobbyFog(int mode, float tickDelta, CallbackInfo ci) {
        if (!LobbyScene.terrainActive() || mode == -1) return;
        GlStateManager.fogStart(LobbyScene.terrainFogStart());
        GlStateManager.fogEnd(LobbyScene.terrainFogEnd());
    }
}
*///?}
