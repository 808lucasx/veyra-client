package gg.veyra.mixin.client.pets;

import gg.veyra.client.cosmetics.render.CosmeticBody;
import gg.veyra.client.pets.PetOwnerParts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >= 1.21.11 {
import net.minecraft.client.model.player.PlayerCapeModel;
import net.minecraft.client.model.player.PlayerModel;
//?} elif > 1.8.9 {
/*import net.minecraft.client.model.PlayerModel;
*///?}

//? if >= 1.21.10 {
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
//?} elif > 1.8.9 {
/*import net.minecraft.world.entity.LivingEntity;
*///?} else {
/*import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import net.minecraft.client.render.model.entity.HumanoidModel;
import net.minecraft.client.render.model.entity.PlayerModel;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;
import gg.veyra.client.emotes.playback.EmotePoser;
*///?}

//? if > 1.8.9 {
@Mixin(value = PlayerModel.class, priority = 1500)
//?} else {
/*@Mixin(value = HumanoidModel.class, priority = 1500)
*///?}
public class MixinPetOwnerParts {
    //? if >= 1.21.10 {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("RETURN"))
    private void veyra$capturePetOwner(AvatarRenderState state, CallbackInfo ci) {
        PetOwnerParts.capture(state.id, (PlayerModel) (Object) this);
        // the cape hangs from the body of a model of its own
        if (!((Object) this instanceof PlayerCapeModel)) CosmeticBody.hide(state.id, (PlayerModel) (Object) this);
    }
    //?} elif > 1.8.9 {
    /*@Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("RETURN"))
    private void veyra$capturePetOwner(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float yRot, float xRot, CallbackInfo ci) {
        if (entity == null) return;
        PetOwnerParts.capture(entity.getId(), (PlayerModel) (Object) this);
        CosmeticBody.hide(entity.getId(), (PlayerModel) (Object) this);
    }
    *///?} else {
    /*@Inject(method = "setupAnimation", at = @At("RETURN"))
    private void veyra$capturePetOwner(float walkAnimationProgress, float walkAnimationSpeed, float bob, float yaw, float pitch, float scale, Entity entity, CallbackInfo ci) {
        if (!((Object) this instanceof PlayerModel)) return;
        if (entity instanceof ClientPlayerEntity) CosmeticBody.hide((ClientPlayerEntity) entity, (PlayerModel) (Object) this);
        if (EmotePoser.firstPersonHand || !(entity instanceof PlayerEntity)) return;
        PetOwnerParts.capture(entity.getNetworkId(), (PlayerModel) (Object) this);
    }
    *///?}
}
