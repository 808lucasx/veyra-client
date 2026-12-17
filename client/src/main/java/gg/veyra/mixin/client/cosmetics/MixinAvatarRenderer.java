package gg.veyra.mixin.client.cosmetics;

//? if > 1.8.9 {
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import gg.veyra.client.lobby.LobbyAntics;
import gg.veyra.client.lobby.LobbyHerobrine;
import gg.veyra.client.lobby.LobbyHerobrineLayer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import gg.veyra.client.cosmetics.render.CosmeticBody;
import gg.veyra.client.cosmetics.render.CosmeticRenderLayer;
import gg.veyra.client.emotes.props.EmotePropLayer;
import gg.veyra.compat.EntityModelFeaturesCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import net.minecraft.client.model.geom.ModelPart;
import gg.veyra.client.cosmetics.render.FirstPersonHands;

//? if >= 1.21.11 {
import net.minecraft.client.model.player.PlayerModel;
//?}

//? if >= 1.21.10 {
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import gg.veyra.client.cosmetics.render.PreviewCapeLayer;
//?}

//? if >= 1.21.4 {
import gg.veyra.client.cosmetics.access.AvatarEmoteRenderAccess;
import gg.veyra.client.cosmetics.access.PlayerEmotesAccess;
import gg.veyra.client.cosmetics.signals.PlayerSignals;
import gg.veyra.client.cosmetics.signals.PlayerSignalsRenderAccess;
import gg.veyra.client.emotes.playback.EmoteController;
import gg.veyra.client.gui.pausescreen.PauseAvatar;
import gg.veyra.client.lobby.LobbyAvatar;
import gg.veyra.compat.NotEnoughAnimationsCompat;
//?}

//? if >= 1.21.10 {
import gg.veyra.client.gui.preview.PlayerPreviewRenderer;
//?}

//? if < 1.21.11 {
/*import net.minecraft.client.model.PlayerModel;
*///?}

//? if < 1.21.10 {
/*import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
*///?}

//? if = 1.21.1 {
/*import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import gg.veyra.client.emotes.duo.MarkerGhost;
import gg.veyra.client.gui.pausescreen.PauseAvatar;
*///?}

//? if >= 1.21.10 {
@Mixin(AvatarRenderer.class)
//?} else {
/*@Mixin(PlayerRenderer.class)
*///?}
public class MixinAvatarRenderer {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void veyra$addEffectLayer(EntityRendererProvider.Context context, boolean slimSteve, CallbackInfo ci) {
        EntityModelFeaturesCompat.register();
        LivingEntityRendererInvoker invoker = (LivingEntityRendererInvoker) this;

        //? if >= 1.21.10 {
        @SuppressWarnings("unchecked")
        RenderLayerParent<AvatarRenderState, PlayerModel> parent =
            (RenderLayerParent<AvatarRenderState, PlayerModel>) this;
        //?} else {
        /*@SuppressWarnings("unchecked")
        RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent =
            (RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>) this;
        *///?}

        invoker.veyra$invokeAddLayer(new EmotePropLayer(parent));
        //? if >= 1.21.10 {
        invoker.veyra$invokeAddLayer(new CosmeticRenderLayer(parent, context.getEquipmentAssets()));
        //?} else
        /*invoker.veyra$invokeAddLayer(new CosmeticRenderLayer(parent));*/
        invoker.veyra$invokeAddLayer(new LobbyHerobrineLayer(parent));

        //? if >= 1.21.10 {
        if (FabricLoader.getInstance().isModLoaded("waveycapes")) {
            invoker.veyra$layers().add(
                new PreviewCapeLayer(parent, context.getModelSet(), context.getEquipmentAssets()));
        }
        //?}
    }
//?}

    //? if >= 1.21.4 {
    @Inject(
        method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
        at = @At("RETURN")
    )
    private void veyra$bindEmoteState(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
        PauseAvatar.apply(entity, state);
        if (entity instanceof LobbyAvatar || PlayerPreviewRenderer.isPreviewEntity(entity)) {
            NotEnoughAnimationsCompat.detach(state);
        }
        if (!(state instanceof AvatarEmoteRenderAccess renderAccess)) {
            return;
        }

        EmoteController controller = entity instanceof PlayerEmotesAccess playerAccess
            ? playerAccess.veyra$emoteController()
            : null;

        if (controller != null) {
            renderAccess.veyra$bindEmoteController(controller);
        }
    }

    @Inject(
        method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
        at = @At("RETURN")
    )
    private void veyra$extractSignals(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
        if (state instanceof PlayerSignalsRenderAccess signalsAccess) {
            PlayerSignals.extract(entity, signalsAccess, partialTicks);
        }
    }
    //?}

    //? if >= 1.21.10 {
    @Inject(
        method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
        at = @At("HEAD")
    )
    private void veyra$leanHerobrine(AvatarRenderState state, PoseStack poseStack, float bodyRot, float scale, CallbackInfo ci) {
        LobbyHerobrine.lean(state.id, poseStack);
        LobbyAntics.spin(state.id, poseStack);
    }
    //?} elif > 1.8.9 {
    /*@Inject(
        method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
        at = @At("HEAD")
    )
    private void veyra$leanHerobrine(AbstractClientPlayer player, PoseStack poseStack, float bob, float bodyRot, float partialTick, float scale, CallbackInfo ci) {
        LobbyHerobrine.lean(player.getId(), poseStack);
        LobbyAntics.spin(player.getId(), poseStack);
    }

    @Inject(
        method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void veyra$hidePauseAvatarName(AbstractClientPlayer player, Component name, PoseStack poseStack, MultiBufferSource buffers, int light, float partialTick, CallbackInfo ci) {
        if (PauseAvatar.hidesName(player) || MarkerGhost.isGhost(player)) ci.cancel();
    }
    *///?}

    //? if >= 1.21.10 {
    //~ if >= 26.4 'renderHand' -> 'submitHand'
    @ModifyVariable(method = "renderHand", at = @At("HEAD"), argsOnly = true)
    private boolean veyra$hideCoveredSleeve(boolean sleeve, @Local(argsOnly = true) ModelPart arm) {
        return sleeve && !CosmeticBody.coversSleeve(arm == ((AvatarRenderer<?>) (Object) this).getModel().rightArm);
    }

    //~ if >= 26.4 'renderHand' -> 'submitHand'
    @Inject(method = "renderHand", at = @At("RETURN"))
    private void veyra$drawHandCosmetics(
        CallbackInfo ci,
        @Local(argsOnly = true) PoseStack poseStack,
        @Local(argsOnly = true) SubmitNodeCollector collector,
        @Local(argsOnly = true) int light,
        @Local(argsOnly = true) ModelPart arm
    ) {
        PlayerModel model = ((AvatarRenderer<?>) (Object) this).getModel();
        FirstPersonHands.submit(poseStack, collector, light, arm, arm == model.rightArm);
    }
    //?} elif > 1.8.9 {
    /*@Inject(method = "renderHand", at = @At("HEAD"))
    private void veyra$enterFirstPersonHand(CallbackInfo ci) {
        CosmeticBody.firstPerson = true;
    }

    @Inject(method = "renderHand", at = @At("RETURN"))
    private void veyra$exitFirstPersonHand(CallbackInfo ci) {
        CosmeticBody.firstPerson = false;
    }

    @Inject(method = "renderHand", at = @At("RETURN"))
    private void veyra$drawHandCosmetics(
        CallbackInfo ci,
        @Local(argsOnly = true) PoseStack poseStack,
        @Local(argsOnly = true) MultiBufferSource buffers,
        @Local(argsOnly = true) int light,
        @Local(argsOnly = true, ordinal = 0) ModelPart arm
    ) {
        PlayerModel<AbstractClientPlayer> model = ((PlayerRenderer) (Object) this).getModel();
        FirstPersonHands.render(poseStack, buffers, light, arm, arm == model.rightArm);
    }
    *///?}
//? if > 1.8.9
}

//? if = 1.8.9 {
/*import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.PlayerRenderer;
import gg.veyra.client.lobby.LobbyAntics;
import gg.veyra.client.lobby.LobbyHerobrine;
import gg.veyra.client.cosmetics.render.CosmeticRenderLayer;
import gg.veyra.client.cosmetics.render.FirstPersonHands;
import gg.veyra.client.cosmetics.render.CosmeticBody;
import gg.veyra.client.emotes.playback.EmotePoser;
import gg.veyra.client.emotes.props.EmotePropLayer;
import gg.veyra.client.lobby.LobbyHerobrineLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
public class MixinAvatarRenderer {
    @Inject(method = "<init>(Lnet/minecraft/client/render/entity/EntityRenderDispatcher;Z)V", at = @At("RETURN"))
    private void veyra$addCosmeticLayer(EntityRenderDispatcher dispatcher, boolean thinArms, CallbackInfo ci) {
        LivingEntityRendererInvoker invoker = (LivingEntityRendererInvoker) this;
        invoker.veyra$invokeAddLayer(new EmotePropLayer((PlayerRenderer) (Object) this));
        invoker.veyra$invokeAddLayer(new CosmeticRenderLayer((PlayerRenderer) (Object) this));
        invoker.veyra$invokeAddLayer(new LobbyHerobrineLayer((PlayerRenderer) (Object) this));
    }

    @Inject(method = {"renderRightArm", "renderLeftArm"}, at = @At("HEAD"))
    private void veyra$enterFirstPersonHand(CallbackInfo ci) {
        EmotePoser.firstPersonHand = true;
        CosmeticBody.firstPerson = true;
    }

    @Inject(method = {"renderRightArm", "renderLeftArm"}, at = @At("RETURN"))
    private void veyra$exitFirstPersonHand(CallbackInfo ci) {
        EmotePoser.firstPersonHand = false;
        CosmeticBody.firstPerson = false;
    }

    @Inject(method = "renderRightArm", at = @At("RETURN"))
    private void veyra$drawRightHandCosmetics(ClientPlayerEntity player, CallbackInfo ci) {
        FirstPersonHands.render(player, ((PlayerRenderer) (Object) this).getModel().rightArm, true);
    }

    @Inject(method = "renderLeftArm", at = @At("RETURN"))
    private void veyra$drawLeftHandCosmetics(ClientPlayerEntity player, CallbackInfo ci) {
        FirstPersonHands.render(player, ((PlayerRenderer) (Object) this).getModel().leftArm, false);
    }

    @Inject(method = "applyRotation(Lnet/minecraft/client/entity/living/player/ClientPlayerEntity;FFF)V", at = @At("HEAD"))
    private void veyra$leanHerobrine(ClientPlayerEntity player, float bob, float bodyYaw, float tickDelta, CallbackInfo ci) {
        LobbyHerobrine.lean(player.getNetworkId());
        LobbyAntics.spin(player.getNetworkId());
    }
}
*///?}
