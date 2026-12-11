package gg.veyra.mixin.client;

//? if > 1.8.9 {
import net.minecraft.client.gui.screens.Screen;
import gg.veyra.client.gui.MainMenuReplacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import gg.veyra.client.gui.screens.connection.TerrainCard;
import gg.veyra.compat.Mods;
import org.spongepowered.asm.mixin.Unique;

//? if >= 1.21.9 {
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.util.Util;
//?} else {
/*import java.util.function.BooleanSupplier;
*///?}

//? if >= 26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}

//? if >= 1.21.9 {
import net.minecraft.client.gui.screens.LevelLoadingScreen;
//?} else {
/*import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import org.spongepowered.asm.mixin.Final;
*///?}

//? if >= 1.21.9 {
@Mixin(LevelLoadingScreen.class)
//?} else {
/*@Mixin(ReceivingLevelScreen.class)
*///?}
public abstract class MixinLevelLoadingScreen {
    //? if >= 1.21.9 {
    @Shadow private LevelLoadingScreen.Reason reason;
    //?} else {
    /*@Shadow @Final private ReceivingLevelScreen.Reason reason;
    *///?}

    @Unique
    private TerrainCard.Claim veyra$card;

    //? if >= 1.21.9 {
    @Shadow private LevelLoadTracker loadTracker;

    @Shadow private float smoothedProgress;

    @Shadow private long lastNarration;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void veyra$claimCard(LevelLoadTracker tracker, LevelLoadingScreen.Reason reason, CallbackInfo ci) {
        veyra$card = TerrainCard.claim(reason == LevelLoadingScreen.Reason.OTHER);
    }
    //?} else {
    /*@Inject(method = "<init>", at = @At("RETURN"))
    private void veyra$claimCard(BooleanSupplier levelReceived, ReceivingLevelScreen.Reason reason, CallbackInfo ci) {
        veyra$card = TerrainCard.claim(reason == ReceivingLevelScreen.Reason.OTHER);
    }
    *///?}

    @Inject(
        //? if >= 26.1 {
        method = "extractRenderState",
        //?} else {
        /*method = "render",
        *///?}
        at = @At("HEAD"),
        cancellable = true
    )
    private void veyra$drawCard(
        //? if >= 26.1 {
        GuiGraphicsExtractor graphics,
        //?} else {
        /*GuiGraphics graphics,
        *///?}
        //? if >= 26.4 {
        /*CallbackInfo ci
        *///?} else {
        int mouseX, int mouseY, float tickDelta, CallbackInfo ci
        //?}
    ) {
        TerrainCard.Claim card = veyra$card;
        //? if >= 1.21.9 {
        if (card == null || reason != LevelLoadingScreen.Reason.OTHER) return;
        if (TerrainCard.draw(graphics, card, loadTracker.hasProgress() ? smoothedProgress : -1f)) {
            long now = Util.getMillis();
            if (now - lastNarration > 2000L) {
                lastNarration = now;
                ((Screen) (Object) this).triggerImmediateNarration(true);
            }
            ci.cancel();
        }
        //?} else {
        /*if (card == null || reason != ReceivingLevelScreen.Reason.OTHER) return;
        if (TerrainCard.draw(graphics, card, -1f)) ci.cancel();
        *///?}
    }

    @Inject(method = "onClose", at = @At("HEAD"))
    private void veyra$releaseCard(CallbackInfo ci) {
        veyra$card = null;
        TerrainCard.release();
    }

    @Inject(
        //? if >= 26.1 {
        method = "extractBackground",
        //?} else {
        /*method = "renderBackground",
        *///?}
        at = @At("HEAD"),
        cancellable = true
    )
    private void veyra$darkJoinBackground(
        //? if >= 26.1 {
        GuiGraphicsExtractor graphics,
        //?} else {
        /*GuiGraphics graphics,
        *///?}
        //? if >= 26.4 {
        /*CallbackInfo ci
        *///?} else {
        int mouseX, int mouseY, float tickDelta, CallbackInfo ci
        //?}
    ) {
        if (!MainMenuReplacement.enabled() || Mods.INSTANCE.getSmoothLoadingScreen()) return;
        //? if >= 1.21.9 {
        if (reason != LevelLoadingScreen.Reason.OTHER) return;
        //?} else {
        /*if (reason != ReceivingLevelScreen.Reason.OTHER) return;
        *///?}
        Screen self = (Screen) (Object) this;
        graphics.fill(0, 0, self.width, self.height, 0xFF0B1013);
        ci.cancel();
    }
}
//?} else {
/*import net.minecraft.client.gui.screen.menu.multiplayer.DownloadingTerrainScreen;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import gg.veyra.client.gui.screens.connection.TerrainCard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DownloadingTerrainScreen.class)
public class MixinLevelLoadingScreen {
    @Unique
    private TerrainCard.Claim veyra$card;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void veyra$claimCard(ClientPlayNetworkHandler networkHandler, CallbackInfo ci) {
        veyra$card = TerrainCard.claim(true);
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void veyra$drawCard(int mouseX, int mouseY, float tickDelta, CallbackInfo ci) {
        TerrainCard.Claim card = veyra$card;
        if (card != null && TerrainCard.draw(card, -1f)) ci.cancel();
    }
}
*///?}
