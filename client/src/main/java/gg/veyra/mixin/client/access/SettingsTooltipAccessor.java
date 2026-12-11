package gg.veyra.mixin.client.access;

//? if > 1.8.9 {
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
//? if >= 26.4
//import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Tooltip.class)
public interface SettingsTooltipAccessor {
    //? if >= 26.4 {
    /*@Accessor("messages")
    List<Component> veyra$messages();
    *///?} else {
    @Accessor("message")
    Component veyra$message();
    //?}
}
//?}
