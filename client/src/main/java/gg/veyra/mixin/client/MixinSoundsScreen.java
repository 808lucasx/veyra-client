package gg.veyra.mixin.client;

//? if = 1.8.9 {
/*import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.options.SoundsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.sound.SoundCategory;
import gg.veyra.compat.SoundTweaksCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundsScreen.class)
public abstract class MixinSoundsScreen extends Screen {
    @Unique
    private static final int veyra$SOUNDTWEAKS_BUTTON = 0x504C5555;

    @Inject(method = "init", at = @At("TAIL"))
    private void veyra$addSoundTweaksButton(CallbackInfo ci) {
        if (!SoundTweaksCompat.available()) return;
        int row = 1 + SoundCategory.values().length / 2;
        this.buttons.add(new ButtonWidget(veyra$SOUNDTWEAKS_BUTTON, this.width / 2 - 155, this.height / 6 - 12 + 24 * row, 310, 20, I18n.translate(SoundTweaksCompat.BUTTON_KEY)));
    }

    @Inject(method = "buttonClicked", at = @At("HEAD"))
    private void veyra$openSoundTweaks(ButtonWidget button, CallbackInfo ci) {
        if (button.active && button.id == veyra$SOUNDTWEAKS_BUTTON) SoundTweaksCompat.openFrom(this);
    }
}
*///?}
