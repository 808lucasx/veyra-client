package gg.veyra.mixin.client.access;

//? if > 1.8.9 {
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MouseHandler.class)
public interface MouseHandlerAccessor {
    @Accessor("xpos")
    double veyra$xpos();

    @Accessor("ypos")
    double veyra$ypos();

    @Accessor("xpos")
    void veyra$setXpos(double xpos);

    @Accessor("ypos")
    void veyra$setYpos(double ypos);
}
//?}
