package gg.veyra.mixin.client.access;

//? if > 1.8.9 {
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.options.MouseSettingsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MouseSettingsScreen.class)
public interface SettingsGeneralMouseAccessor {
    @Invoker("options")
    static OptionInstance<?>[] veyra$options(Options options) {
        throw new AssertionError();
    }
}
//?}
