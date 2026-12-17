package gg.veyra.mixin.client;

//? if >= 26.4 {
/*import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import gg.veyra.client.utils.DynamicTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// keeps release closing Veyra's dynamic textures like it did before 26.4
@Mixin(TextureManager.class)
public class MixinTextureManager {
    @Inject(method = "release", at = @At("TAIL"))
    private void veyra$closeDynamicTexture(Identifier location, CallbackInfo ci) {
        DynamicTexture.released(location);
    }
}
*///?}
