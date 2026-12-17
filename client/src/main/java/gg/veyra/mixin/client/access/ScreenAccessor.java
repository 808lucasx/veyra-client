package gg.veyra.mixin.client.access;

//? if > 1.8.9 {
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
//? if >= 26.4 {
/*import org.spongepowered.asm.mixin.gen.Accessor;
import java.util.List;
*///?}

@Mixin(Screen.class)
public interface ScreenAccessor {
    @Invoker("addRenderableWidget")
    <T extends GuiEventListener & Renderable & NarratableEntry> T veyraAddRenderableWidget(T widget);

    //? if >= 26.4 {
    /*@Accessor("renderables")
    List<Renderable> veyra$renderables();
    *///?} else {
    @Invoker("addRenderableOnly")
    <T extends Renderable> T veyraAddRenderableOnly(T renderable);
    //?}
}
//?} else {
/*import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import java.util.List;

@Mixin(Screen.class)
public interface ScreenAccessor {
    @Accessor("buttons")
    List<ButtonWidget> veyra$buttons();

    @Invoker("buttonClicked")
    void veyra$buttonClicked(ButtonWidget button);
}
*///?}
