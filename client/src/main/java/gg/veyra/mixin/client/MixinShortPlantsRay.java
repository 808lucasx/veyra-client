package gg.veyra.mixin.client;

//? if = 1.8.9 {
/*import gg.veyra.client.VeyraShortPlantsConfig;
import net.minecraft.block.Block;
import net.minecraft.block.DoublePlantBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Lets the cursor pass through the hidden upper half of two-block plants.
@Mixin(Block.class)
public abstract class MixinShortPlantsRay {
    @Inject(method = "rayTrace", at = @At("HEAD"), cancellable = true)
    private void veyra$shortPlants(World world, BlockPos pos, Vec3d start, Vec3d end, CallbackInfoReturnable<HitResult> cir) {
        if (VeyraShortPlantsConfig.getEnabled()
            && (Object) this instanceof DoublePlantBlock
            && world.getBlockState(pos).get(DoublePlantBlock.HALF) == DoublePlantBlock.Half.UPPER) {
            cir.setReturnValue(null);
        }
    }
}
*///?}
