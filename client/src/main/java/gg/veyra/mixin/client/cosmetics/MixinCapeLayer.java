//~ identifier
package gg.veyra.mixin.client.cosmetics;

//? if > 1.8.9 {
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.resources.Identifier;
import gg.veyra.client.cosmetics.CachedCape;
import gg.veyra.client.cosmetics.CosmeticAssetCache;
import gg.veyra.client.cosmetics.render.CapeLayers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
//? if >= 1.21.11 {
import gg.veyra.client.cosmetics.access.AvatarEmoteRenderAccess;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import gg.veyra.compat.EntityModelFeaturesCompat;
//?} else {
/*import gg.veyra.client.cosmetics.access.PlayerEmotesAccess;
import net.minecraft.client.player.AbstractClientPlayer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
*///?}
//? if >= 1.21.11 && < 26.3 {
/*import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
*///?}

@Mixin(CapeLayer.class)
public abstract class MixinCapeLayer {
    //? if < 1.21.11 {
    /*@Unique
    private static final int veyra$FULL_BRIGHT = 0xF000F0;
    *///?}

    @Unique
    private RenderType veyra$glow;

    @Unique
    private CachedCape veyra$shaded;

    //? if >= 1.21.11 {
    @WrapMethod(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V")
    private void veyra$followRoot(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot, Operation<Void> original) {
        poseStack.pushPose();
        try {
            // PlayerCapeModel runs PlayerModel.setupAnim and inherits both root and body.
            boolean posed = state instanceof AvatarEmoteRenderAccess access && access.veyra$boundEmoteController().isActive();
            if (!posed && !EntityModelFeaturesCompat.animatesRoot(((RenderLayer<?, ?>) (Object) this).getParentModel())) {
                ((RenderLayer<?, ?>) (Object) this).getParentModel().root().translateAndRotate(poseStack);
            }
            original.call(poseStack, collector, light, state, yRot, xRot);
        } finally {
            poseStack.popPose();
        }
    }

    @WrapOperation(method = "submit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;entitySolid(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    //?} else {
    /*@WrapMethod(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V")
    private void veyra$followTorso(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float walk, float speed, float delta, float age, float yaw, float pitch, Operation<Void> original) {
        if (!(player instanceof PlayerEmotesAccess access) || !access.veyra$emoteController().isActive()) {
            original.call(pose, buffers, light, player, walk, speed, delta, age, yaw, pitch);
            return;
        }
        pose.pushPose();
        try {
            ((PlayerModel<?>) ((RenderLayer<?, ?>) (Object) this).getParentModel()).body.translateAndRotate(pose);
            original.call(pose, buffers, light, player, walk, speed, delta, age, yaw, pitch);
        } finally {
            pose.popPose();
        }
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderType;entitySolid(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/RenderType;"))
    *///?}
    private RenderType veyra$capeType(Identifier texture, Operation<RenderType> original) {
        CachedCape cape = CosmeticAssetCache.capeForTexture(texture);
        veyra$glow = CapeLayers.glowType(cape);
        RenderType type = cape != null ? CapeLayers.capeType(texture, cape) : original.call(texture);
        veyra$shaded = CapeLayers.shaded(cape, type);
        return type;
    }

    //? if >= 26.3 {
    @WrapOperation(method = "submit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;III)V"))
    private void veyra$capeGlow(SubmitNodeCollector collector, Model<?> model, Object state, PoseStack pose, RenderType type, int light, int overlay, int outline, Operation<Void> original) {
        original.call(collector, model, state, pose, type, light, CapeLayers.shaderOverlay(veyra$shaded, ((AvatarRenderState) state).id, overlay), outline);
    //?} elif >= 1.21.11 {
    /*@WrapOperation(method = "submit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private void veyra$capeGlow(SubmitNodeCollector collector, Model<?> model, Object state, PoseStack pose, RenderType type, int light, int overlay, int outline, ModelFeatureRenderer.CrumblingOverlay crumbling, Operation<Void> original) {
        original.call(collector, model, state, pose, type, light, CapeLayers.shaderOverlay(veyra$shaded, ((AvatarRenderState) state).id, overlay), outline, crumbling);
    *///?}
    //? if >= 1.21.11 {
        RenderType glow = veyra$glow;
        veyra$glow = null;
        if (glow != null) CapeLayers.submitGlow(collector, model, state, pose, glow, overlay);
    }
    //?} else {
    /*@WrapOperation(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/PlayerModel;renderCloak(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"))
    private void veyra$capeGlow(PlayerModel<?> model, PoseStack pose, VertexConsumer buffer, int light, int overlay, Operation<Void> original, @Local(argsOnly = true) MultiBufferSource buffers, @Local(argsOnly = true) AbstractClientPlayer player) {
        original.call(model, pose, buffer, light, CapeLayers.shaderOverlay(veyra$shaded, player, overlay));
        RenderType glow = veyra$glow;
        veyra$glow = null;
        if (glow != null) original.call(model, pose, buffers.getBuffer(glow), veyra$FULL_BRIGHT, overlay);
    }
    *///?}
}
//?}
