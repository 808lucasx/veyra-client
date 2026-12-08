package gg.veyra.mixin.client.nameplate.render;

//? if >= 1.21.4 {
import gg.veyra.client.nameplate.render.NameTagBinding;
import gg.veyra.client.nameplate.render.NameTagState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

@Mixin(AvatarRenderState.class)
public class MixinNameTagState implements NameTagState {
    @Unique
    private NameTagBinding veyra$nameTagBinding;

    @Override
    public NameTagBinding veyra$nameTag() {
        return veyra$nameTagBinding;
    }

    @Override
    public void veyra$setNameTag(NameTagBinding binding) {
        veyra$nameTagBinding = binding;
    }
}
//?}
