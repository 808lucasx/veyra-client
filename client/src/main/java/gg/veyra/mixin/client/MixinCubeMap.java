package gg.veyra.mixin.client;

//? if > 1.8.9 {
import net.minecraft.client.renderer.CubeMap;
import org.spongepowered.asm.mixin.Mixin;

//? if >= 1.21.11 {
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//? if >= 26.4 {
/*import net.minecraft.client.renderer.texture.TextureHandle;
*///?} else {
import net.minecraft.client.renderer.texture.AbstractTexture;
//?}
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import gg.veyra.client.gui.panorama.CustomPanorama;
import org.spongepowered.asm.mixin.injection.At;
//?}

@Mixin(CubeMap.class)
public class MixinCubeMap {
    //? if >= 1.21.11 {
    //? if >= 26.4 {
    /*@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureManager;getTexture(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/texture/TextureHandle;"))
    private TextureHandle veyra$swapPanoramaCubeMap(TextureManager manager, Identifier original, Operation<TextureHandle> operation) {
    *///?} else {
    @WrapOperation(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/TextureManager;getTexture(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/texture/AbstractTexture;"
        )
    )
    private AbstractTexture veyra$swapPanoramaCubeMap(TextureManager manager, Identifier original, Operation<AbstractTexture> operation) {
    //?}
        return operation.call(manager, CustomPanorama.cubeMapTexture(original));
    }
    //?}
}
//?}
