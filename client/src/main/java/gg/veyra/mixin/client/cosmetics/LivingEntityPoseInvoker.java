package gg.veyra.mixin.client.cosmetics;

//? if = 1.21.1 {
/*import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntityRenderer.class)
public interface LivingEntityPoseInvoker {
    @Invoker("setupRotations")
    void veyra$setupRotations(LivingEntity entity, PoseStack poseStack, float bob, float bodyRot, float partialTick, float scale);

    @Invoker("scale")
    void veyra$scale(LivingEntity entity, PoseStack poseStack, float partialTick);

    @Invoker("getBob")
    float veyra$getBob(LivingEntity entity, float partialTick);

    @Invoker("getAttackAnim")
    float veyra$getAttackAnim(LivingEntity entity, float partialTick);
}
*///?} elif = 1.8.9 {
/*import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.living.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntityRenderer.class)
public interface LivingEntityPoseInvoker {
    @Invoker("getAttackAnimationProgress")
    float veyra$getAttackAnimationProgress(LivingEntity entity, float tickDelta);

    @Invoker("getRotatedAngle")
    float veyra$getRotatedAngle(float previous, float current, float tickDelta);

    @Invoker("getBob")
    float veyra$getBob(LivingEntity entity, float tickDelta);
}
*///?}
