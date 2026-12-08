package gg.veyra.mixin.client.access;

//? if > 1.8.9 {
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Camera.class)
public interface CameraAccessor {
    @Accessor("position")
    void veyra$setPosition(Vec3 position);

    @Accessor("eyeHeight")
    void veyra$setEyeHeight(float eyeHeight);

    @Accessor("eyeHeightOld")
    void veyra$setEyeHeightOld(float eyeHeightOld);
}
//?}
