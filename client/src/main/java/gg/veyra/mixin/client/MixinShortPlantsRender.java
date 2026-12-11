package gg.veyra.mixin.client;

//? if = 1.8.9 {
/*import gg.veyra.client.VeyraShortPlantsConfig;
import net.minecraft.block.DoublePlantBlock;
import net.minecraft.block.state.BlockState;
import net.minecraft.client.render.block.BlockRenderDispatcher;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Skips the upper half of tall grass, large ferns and other two-block plants so they are only one block high.
@Mixin(BlockRenderDispatcher.class)
public abstract class MixinShortPlantsRender {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void veyra$shortPlants(BlockState state, BlockPos pos, WorldView world, BufferBuilder buffer, CallbackInfoReturnable<Boolean> cir) {
        if (VeyraShortPlantsConfig.getEnabled()
            && state.getBlock() instanceof DoublePlantBlock
            && state.get(DoublePlantBlock.HALF) == DoublePlantBlock.Half.UPPER) {
            cir.setReturnValue(false);
        }
    }
}
*///?}
