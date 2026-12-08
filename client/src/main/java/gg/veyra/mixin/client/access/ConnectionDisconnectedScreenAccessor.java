package gg.veyra.mixin.client.access;

//? if > 1.8.9 {
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DisconnectedScreen.class)
public interface ConnectionDisconnectedScreenAccessor {
    @Accessor("parent")
    Screen veyraParent();

    @Accessor("details")
    DisconnectionDetails veyraDetails();

    @Accessor("buttonText")
    Component veyraButtonText();
}
//?}
