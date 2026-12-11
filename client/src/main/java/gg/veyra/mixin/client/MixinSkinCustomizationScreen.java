package gg.veyra.mixin.client;

import gg.veyra.client.gui.OptiFineCapeButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if > 1.8.9 {
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
//? if < 26.2
//import java.util.List;
//?} else {
/*import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.options.SkinCustomizationScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
*///?}

/** Adds OptiFine's "OptiFine Cape..." button, which opens the optifine.net cape editor. */
@Mixin(SkinCustomizationScreen.class)
//? if > 1.8.9 {
public abstract class MixinSkinCustomizationScreen extends OptionsSubScreen {
    private MixinSkinCustomizationScreen() {
        super(null, null, null);
    }

    @Inject(method = "addOptions", at = @At("TAIL"))
    private void veyra$addOptiFineCape(CallbackInfo ci) {
        //? if >= 26.2 {
        this.list.addBig(OptiFineCapeButton.create(310));
        //?} else {
        /*this.list.addSmall(List.of(OptiFineCapeButton.create(150)));
        *///?}
    }
}
//?} else {
/*public abstract class MixinSkinCustomizationScreen extends Screen {
    @Inject(method = "init", at = @At("RETURN"))
    private void veyra$addOptiFineCape(CallbackInfo ci) {
        for (ButtonWidget button : this.buttons) {
            if (button.id != 200) continue;
            this.buttons.add(new ButtonWidget(OptiFineCapeButton.LEGACY_BUTTON_ID, this.width / 2 - 100, button.y, OptiFineCapeButton.LABEL));
            button.y += 24;
            return;
        }
    }

    @Inject(method = "buttonClicked", at = @At("HEAD"), cancellable = true)
    private void veyra$openOptiFineCape(ButtonWidget button, CallbackInfo ci) {
        if (button.id != OptiFineCapeButton.LEGACY_BUTTON_ID || !button.active) return;
        OptiFineCapeButton.press();
        ci.cancel();
    }
}
*///?}
