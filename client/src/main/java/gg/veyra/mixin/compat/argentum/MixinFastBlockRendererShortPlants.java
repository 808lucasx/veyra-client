package gg.veyra.mixin.compat.argentum;

//? if = 1.8.9 {
/*import com.llamalad7.mixinextras.sugar.Local;
import gg.veyra.client.features.ShortPlants;
import net.minecraft.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Argentum builds chunks without BlockRenderDispatcher.render, which MixinShortPlantsRender hooks.
@Pseudo
@Mixin(targets = "dev.rdh.argentum.impl.render.terrain.compile.pipeline.FastBlockRenderer", remap = false)
public abstract class MixinFastBlockRendererShortPlants {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private void veyra$shortPlants(CallbackInfo ci, @Local(argsOnly = true) BlockState state) {
        if (ShortPlants.hides(state)) ci.cancel();
    }
}
*///?}
