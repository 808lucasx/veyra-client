package gg.veyra.mixin.client.cosmetics;

//? if > 1.8.9 {
import gg.veyra.client.emotes.playback.EmoteController;
import gg.veyra.client.gui.pausescreen.PauseAvatar;
import gg.veyra.client.lobby.LobbyHerobrine;
import gg.veyra.client.render.PlayerRenderContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >= 1.21.11 {
import net.minecraft.client.model.player.PlayerModel;
//?}

//? if >= 1.21.10 {
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
//?}

//? if >= 1.21.4 {
import gg.veyra.client.cosmetics.access.AvatarEmoteRenderAccess;
//?}

//? if < 1.21.11 {
/*import net.minecraft.client.model.PlayerModel;
*///?}

//? if = 1.21.1 {
/*import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import gg.veyra.client.cosmetics.access.PlayerEmotesAccess;
import gg.veyra.client.cosmetics.access.PlayerModelRootAccess;
import org.spongepowered.asm.mixin.Unique;
*///?}

@Mixin(PlayerModel.class)
public class MixinPlayerModel
    //? if < 1.21.4
    //implements PlayerModelRootAccess
{

    //? if < 1.21.4 {
    /*@Unique
    private ModelPart veyra$root;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void veyra$captureRoot(ModelPart root, boolean thinArms, CallbackInfo ci) {
        veyra$root = root;
    }

    @Override
    public ModelPart veyra$root() {
        return veyra$root;
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void veyra$resetRoot(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float yRot, float xRot, CallbackInfo ci) {
        veyra$root.getAllParts().forEach(ModelPart::resetPose);
    }

    @Unique
    private boolean veyra$tilted;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("RETURN"))
    private void veyra$tiltHerobrine(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float yRot, float xRot, CallbackInfo ci) {
        PlayerModel model = (PlayerModel) (Object) this;
        float tilt = entity == null ? 0f : LobbyHerobrine.tilt(entity.getId());
        if (tilt == 0f && !veyra$tilted) return;
        veyra$tilted = tilt != 0f;
        model.head.zRot = tilt;
        model.hat.zRot = tilt;
    }
    *///?}

    //? if >= 1.21.10 {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("RETURN"))
    private void veyra$tiltHerobrine(AvatarRenderState state, CallbackInfo ci) {
        ((PlayerModel) (Object) this).head.zRot += LobbyHerobrine.tilt(state.id);
    }
    //?}

    //? if >= 1.21.10 {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("RETURN"))
    private void veyra$applyEmote(AvatarRenderState state, CallbackInfo ci) {
        PauseAvatar.breathe((PlayerModel) (Object) this, state);
    //?} else {
    /*@Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("RETURN"))
    private void veyra$applyEmote(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float yRot, float xRot, CallbackInfo ci) {
        PauseAvatar.breathe((PlayerModel) (Object) this, entity);
        if (!(entity instanceof AbstractClientPlayer player) || !(player instanceof PlayerEmotesAccess playerAccess))
            return;

        EmoteController controller = playerAccess.veyra$emoteController();
        if (!controller.isActive())
            return;

        PlayerModel model = (PlayerModel) (Object) this;
        controller.applyToModel(model, PlayerRenderContext.Companion.from(player, 0f, limbSwingAmount, ageInTicks));
        return;
    *///?}
        //? if >= 1.21.4 {
        if (!(state instanceof AvatarEmoteRenderAccess renderAccess))
            return;

        EmoteController controller = renderAccess.veyra$boundEmoteController();
        if (!controller.isActive())
            return;

        PlayerModel model = (PlayerModel) (Object) this;
        controller.applyToModel(model, PlayerRenderContext.Companion.from(state));
        //?}
    }
}
//?} else {
/*import net.minecraft.client.render.model.ModelPart;
import net.minecraft.client.render.model.entity.HumanoidModel;
import net.minecraft.entity.Entity;
import gg.veyra.client.cosmetics.access.ModelPartScaleAccess;
import gg.veyra.client.cosmetics.access.PlayerModelRootAccess;
import gg.veyra.client.emotes.playback.EmotePoser;
import gg.veyra.client.gui.pausescreen.PauseAvatar;
import gg.veyra.client.lobby.LobbyHerobrine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public abstract class MixinPlayerModel implements PlayerModelRootAccess {
    @Shadow public ModelPart head;
    @Shadow public ModelPart hat;
    @Shadow public ModelPart body;
    @Shadow public ModelPart rightArm;
    @Shadow public ModelPart leftArm;
    @Shadow public ModelPart rightLeg;
    @Shadow public ModelPart leftLeg;

    @Unique
    private ModelPart veyra$root;

    @Unique
    private float[] veyra$pivots;

    @Unique
    private boolean veyra$posed;

    @Unique
    private boolean veyra$tilted;

    @Unique
    private ModelPart[] veyra$parts() {
        return new ModelPart[]{head, hat, body, rightArm, leftArm, rightLeg, leftLeg};
    }

    @Override
    public ModelPart veyra$root() {
        if (veyra$root == null) {
            HumanoidModel model = (HumanoidModel) (Object) this;
            veyra$root = new ModelPart(model);
            model.parts.remove(veyra$root);
        }
        return veyra$root;
    }

    @Override
    public void veyra$resetPart(ModelPart part) {
        ModelPart[] parts = veyra$parts();
        for (int i = 0; i < parts.length; i++) {
            if (parts[i] == part) {
                part.x = veyra$pivots[i * 3];
                part.y = veyra$pivots[i * 3 + 1];
                part.z = veyra$pivots[i * 3 + 2];
                part.rotationX = part.rotationY = part.rotationZ = 0f;
                ((ModelPartScaleAccess) part).veyra$setScale(1f, 1f, 1f);
                return;
            }
        }
        if (part == veyra$root) {
            part.x = part.y = part.z = 0f;
            part.rotationX = part.rotationY = part.rotationZ = 0f;
            ((ModelPartScaleAccess) part).veyra$setScale(1f, 1f, 1f);
        }
    }

    @Override
    public void veyra$copyRest(ModelPart part, float[] out) {
        ModelPart[] parts = veyra$parts();
        for (int i = 0; i < parts.length; i++) {
            if (parts[i] == part && veyra$pivots != null) {
                out[0] = veyra$pivots[i * 3];
                out[1] = veyra$pivots[i * 3 + 1];
                out[2] = veyra$pivots[i * 3 + 2];
                return;
            }
        }
        out[0] = out[1] = out[2] = 0f;
    }

    @Override
    public void veyra$markPosed() {
        veyra$posed = true;
    }

    @Inject(method = "setupAnimation", at = @At("RETURN"))
    private void veyra$breathePauseAvatar(float walkAnimationProgress, float walkAnimationSpeed, float bob, float yaw, float pitch, float scale, Entity entity, CallbackInfo ci) {
        PauseAvatar.breathe((HumanoidModel) (Object) this, entity);
    }

    @Override
    public void veyra$resetPose() {
        veyra$capturePivots();
        veyra$posed = false;
        for (ModelPart part : veyra$parts()) veyra$resetPart(part);
        veyra$resetPart(veyra$root());
    }

    @Unique
    private void veyra$capturePivots() {
        if (veyra$pivots != null) return;
        ModelPart[] parts = veyra$parts();
        veyra$pivots = new float[parts.length * 3];
        for (int i = 0; i < parts.length; i++) {
            veyra$pivots[i * 3] = parts[i].x;
            veyra$pivots[i * 3 + 1] = parts[i].y;
            veyra$pivots[i * 3 + 2] = parts[i].z;
        }
    }

    @Inject(method = "setupAnimation", at = @At("HEAD"))
    private void veyra$resetEmotePose(float walkAnimationProgress, float walkAnimationSpeed, float bob, float yaw, float pitch, float scale, Entity entity, CallbackInfo ci) {
        veyra$capturePivots();
        if (veyra$posed) veyra$resetPose();
    }

    @Inject(method = "setupAnimation", at = @At("RETURN"))
    private void veyra$tiltHerobrine(float walkAnimationProgress, float walkAnimationSpeed, float bob, float yaw, float pitch, float scale, Entity entity, CallbackInfo ci) {
        float tilt = entity == null ? 0f : LobbyHerobrine.tilt(entity.getNetworkId());
        if (tilt == 0f && !veyra$tilted) return;
        veyra$tilted = tilt != 0f;
        head.rotationZ = tilt;
        hat.rotationZ = tilt;
    }

    @Inject(method = "setupAnimation", at = @At("RETURN"))
    private void veyra$applyEmote(float walkAnimationProgress, float walkAnimationSpeed, float bob, float yaw, float pitch, float scale, Entity entity, CallbackInfo ci) {
        EmotePoser.afterSetupAnimation((HumanoidModel) (Object) this, entity, walkAnimationSpeed, bob);
    }
}
*///?}
