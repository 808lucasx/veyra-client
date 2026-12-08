package gg.veyra.mixin.client.nameplate.render;

//? if >= 1.21.4 {
import net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState;
import gg.veyra.client.nameplate.render.DisplayTagBinding;
import gg.veyra.client.nameplate.render.DisplayTagState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(TextDisplayEntityRenderState.class)
public class MixinDisplayTagState implements DisplayTagState {
    @Unique
    private DisplayTagBinding veyra$displayTagBinding;

    @Override
    public DisplayTagBinding veyra$displayTag() {
        return veyra$displayTagBinding;
    }

    @Override
    public void veyra$setDisplayTag(DisplayTagBinding binding) {
        veyra$displayTagBinding = binding;
    }
}
//?}
