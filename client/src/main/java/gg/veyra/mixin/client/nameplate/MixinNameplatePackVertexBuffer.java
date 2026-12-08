package gg.veyra.mixin.client.nameplate;

//? if > 1.8.9 && < 1.21.5 {
/*import com.mojang.blaze3d.vertex.VertexBuffer;
import org.joml.Matrix4f;
import gg.veyra.client.nameplate.material.NameplateShaderPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.ShaderInstance;

@Mixin(VertexBuffer.class)
public class MixinNameplatePackVertexBuffer {
    @Inject(
        method = "_drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/ShaderInstance;)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;draw()V")
    )
    private void veyra$drawIntoShaderPack(Matrix4f modelView, Matrix4f projection, ShaderInstance shader, CallbackInfo ci) {
        NameplateShaderPacks.redirect(shader);
    }

    @Inject(
        method = "_drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/ShaderInstance;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShaderInstance;clear()V")
    )
    private void veyra$restoreAfterDraw(Matrix4f modelView, Matrix4f projection, ShaderInstance shader, CallbackInfo ci) {
        NameplateShaderPacks.restore();
    }
}
*///?}
