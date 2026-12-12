package gg.veyra.mixin.client;

//? if > 1.8.9 {
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gg.veyra.client.features.ShortPlants;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Hides the upper half of tall grass, large ferns and other two-block plants so they are only one block high. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MixinShortPlants {
    @ModifyReturnValue(method = "getRenderShape", at = @At("RETURN"))
    private RenderShape veyra$shortPlantsRender(RenderShape original) {
        return ShortPlants.hides((BlockState) (Object) this) ? RenderShape.INVISIBLE : original;
    }

    @ModifyReturnValue(
        method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
        at = @At("RETURN")
    )
    private VoxelShape veyra$shortPlantsOutline(VoxelShape original, BlockGetter level, BlockPos pos, CollisionContext context) {
        return ShortPlants.hides((BlockState) (Object) this) ? Shapes.empty() : original;
    }
}
//?}
