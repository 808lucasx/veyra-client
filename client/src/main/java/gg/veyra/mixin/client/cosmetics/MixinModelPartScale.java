package gg.veyra.mixin.client.cosmetics;

//? if = 1.8.9 {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.client.render.platform.GlStateManager;
import gg.veyra.client.cosmetics.access.ModelPartScaleAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelPart.class)
public class MixinModelPartScale implements ModelPartScaleAccess {
    @Unique
    private float veyra$scaleX = 1f;

    @Unique
    private float veyra$scaleY = 1f;

    @Unique
    private float veyra$scaleZ = 1f;

    @Override
    public float veyra$scaleX() {
        return veyra$scaleX;
    }

    @Override
    public float veyra$scaleY() {
        return veyra$scaleY;
    }

    @Override
    public float veyra$scaleZ() {
        return veyra$scaleZ;
    }

    @Override
    public void veyra$setScale(float x, float y, float z) {
        veyra$scaleX = x;
        veyra$scaleY = y;
        veyra$scaleZ = z;
    }

    @Unique
    private boolean veyra$replaced;

    @Override
    public void veyra$setReplaced(boolean replaced) {
        veyra$replaced = replaced;
    }

    @ModifyExpressionValue(method = "transform", at = @At(value = "FIELD", target = "Lnet/minecraft/client/render/model/ModelPart;visible:Z"))
    private boolean veyra$carryReplaced(boolean visible) {
        return visible || veyra$replaced;
    }

    @Unique
    private boolean veyra$scaled() {
        return veyra$scaleX != 1f || veyra$scaleY != 1f || veyra$scaleZ != 1f;
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/platform/GlStateManager;callList(I)V"))
    private void veyra$scaleBoxes(int list, Operation<Void> original) {
        if (!veyra$scaled()) {
            original.call(list);
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.scalef(veyra$scaleX, veyra$scaleY, veyra$scaleZ);
        original.call(list);
        GlStateManager.popMatrix();
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/model/ModelPart;render(F)V"))
    private void veyra$scaleChildren(ModelPart child, float scale, Operation<Void> original) {
        if (!veyra$scaled()) {
            original.call(child, scale);
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.scalef(veyra$scaleX, veyra$scaleY, veyra$scaleZ);
        original.call(child, scale);
        GlStateManager.popMatrix();
    }

    @Inject(method = "transform", at = @At("TAIL"))
    private void veyra$scaleTransform(float scale, CallbackInfo ci) {
        if (veyra$scaled()) GlStateManager.scalef(veyra$scaleX, veyra$scaleY, veyra$scaleZ);
    }
}
*///?}
