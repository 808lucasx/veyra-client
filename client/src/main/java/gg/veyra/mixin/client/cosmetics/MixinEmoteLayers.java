package gg.veyra.mixin.client.cosmetics;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import gg.veyra.client.cosmetics.access.PlayerEmotesAccess;
import gg.veyra.client.cosmetics.render.CosmeticBody;
import gg.veyra.client.emotes.playback.EmoteController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

//? if > 1.8.9 {
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
//?} else {
/*import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.layer.CapeLayer;
import net.minecraft.client.render.entity.layer.EntityRenderLayer;
import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import net.minecraft.entity.living.LivingEntity;
*///?}

//? if >= 1.21.10 {
import gg.veyra.client.cosmetics.access.AvatarEmoteRenderAccess;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
//?} elif > 1.8.9 {
/*import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
*///?}

/**
 * Leaves armour and held items out of the emotes that replace the player, whose bent limbs they cannot follow,
 * and the cape where Lunar does.
 */
@Mixin(LivingEntityRenderer.class)
public class MixinEmoteLayers {
    @Unique
    private static boolean veyra$cape(Object layer) {
        return layer instanceof CapeLayer || layer.getClass().getName().startsWith("dev.tr7zw.waveycapes.");
    }

    @Unique
    private static boolean veyra$draws(Object layer, EmoteController controller) {
        if (!controller.getBare()) return true;
        return veyra$cape(layer) ? controller.getShowsCape() : layer.getClass().getName().startsWith("gg.veyra.");
    }

    //? if >= 1.21.10 {
    @WrapWithCondition(
        //? if >= 26.1
        method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
        //? if < 26.1
        //method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/EntityRenderState;FF)V")
    )
    private boolean veyra$bareEmotes(RenderLayer<?, ?> layer, PoseStack poseStack, SubmitNodeCollector collector, int light, EntityRenderState state, float yRot, float xRot) {
        EmoteController controller = state instanceof AvatarEmoteRenderAccess access ? access.veyra$boundEmoteController() : null;
        if (state instanceof AvatarRenderState avatar && veyra$cape(layer) && CosmeticBody.replacesCape(avatar.id)) return false;
        return controller == null || veyra$draws(layer, controller);
    }
    //?} elif > 1.8.9 {
    /*@WrapWithCondition(
        method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V")
    )
    private boolean veyra$bareEmotes(RenderLayer<?, ?> layer, PoseStack poseStack, MultiBufferSource buffers, int light, Entity entity, float limbSwing, float limbSwingAmount, float partialTick, float age, float yRot, float xRot) {
        if (entity instanceof AbstractClientPlayer && veyra$cape(layer) && CosmeticBody.replacesCape(entity.getId())) return false;
        return !(entity instanceof PlayerEmotesAccess player) || veyra$draws(layer, player.veyra$emoteController());
    }
    *///?} else {
    /*@WrapWithCondition(
        method = "renderLayers",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/layer/EntityRenderLayer;render(Lnet/minecraft/entity/living/LivingEntity;FFFFFFF)V")
    )
    private boolean veyra$bareEmotes(EntityRenderLayer<?> layer, LivingEntity entity, float walkProgress, float walkSpeed, float tickDelta, float bob, float yaw, float pitch, float scale) {
        if (entity instanceof ClientPlayerEntity && veyra$cape(layer) && CosmeticBody.replacesCape((ClientPlayerEntity) entity)) return false;
        return !(entity instanceof PlayerEmotesAccess) || veyra$draws(layer, ((PlayerEmotesAccess) entity).veyra$emoteController());
    }
    *///?}
}
