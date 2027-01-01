package gg.veyra.mixin.compat.skinlayers;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.veyra.compat.IdentitySortKeys;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = "org.polyfrost.skinlayers.SkullLayerBinder$trimReady$$inlined$sortedBy$1", remap = false)
public class MixinSkullCacheComparator {
    @Unique
    private final IdentitySortKeys veyra$sortKeys = new IdentitySortKeys();

    @WrapOperation(
            method = "compare(Ljava/lang/Object;Ljava/lang/Object;)I",
            at = @At(value = "INVOKE", target = "Lorg/polyfrost/skinlayers/SkullLayerBinder$Baked;getUsed()J", remap = false),
            remap = false,
            require = 0,
            expect = 0
    )
    private long veyra$freezeLastUsed(@Coerce Object baked, Operation<Long> original) {
        // Argentum can update this volatile timestamp on a render worker during TimSort.
        return veyra$sortKeys.get(baked, () -> original.call(baked));
    }
}
