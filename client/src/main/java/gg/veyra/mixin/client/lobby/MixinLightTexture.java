package gg.veyra.mixin.client.lobby;

//? if < 1.21.11 && > 1.8.9 {
/*import net.minecraft.client.renderer.LightTexture;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.joml.Vector3f;
import gg.veyra.client.lobby.LobbySky;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import gg.veyra.client.lobby.LobbyScene;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(LightTexture.class)
public class MixinLightTexture {
    @ModifyVariable(method = "updateLightTexture", at = @At("STORE"), ordinal = 2)
    private float veyra$lobbySkyFactor(float factor) {
        return LobbyScene.terrainActive() ? LobbySky.skyLightFactor(factor) : factor;
    }

    @ModifyExpressionValue(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lorg/joml/Vector3f;lerp(Lorg/joml/Vector3fc;F)Lorg/joml/Vector3f;", ordinal = 0, remap = false))
    private Vector3f veyra$lobbySkyLight(Vector3f color) {
        return LobbyScene.terrainActive() ? new Vector3f(LobbySky.skyLightColor(color)) : color;
    }

    @ModifyExpressionValue(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LightTexture;notGamma(F)F", ordinal = 0))
    private float veyra$notGammaRed(float original, @Local(ordinal = 1) Vector3f color) {
        return LobbyScene.terrainActive() ? LobbySky.notGamma(color.x, color) : original;
    }

    @ModifyExpressionValue(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LightTexture;notGamma(F)F", ordinal = 1))
    private float veyra$notGammaGreen(float original, @Local(ordinal = 1) Vector3f color) {
        return LobbyScene.terrainActive() ? LobbySky.notGamma(color.y, color) : original;
    }

    @ModifyExpressionValue(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LightTexture;notGamma(F)F", ordinal = 2))
    private float veyra$notGammaBlue(float original, @Local(ordinal = 1) Vector3f color) {
        return LobbyScene.terrainActive() ? LobbySky.notGamma(color.z, color) : original;
    }
}
*///?}
