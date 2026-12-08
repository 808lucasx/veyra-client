package gg.veyra.mixin.client;

//? if = 1.8.9 {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.options.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.resource.language.I18n;
import gg.veyra.client.VeyraScreensConfig;
import gg.veyra.compat.CeraCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OptionsScreen.class)
public abstract class MixinOptionsScreen extends Screen {
    @Unique
    private static final int[] veyra$REMOVED_BUTTONS = {107, 104};

    @Unique
    private static final int[] veyra$GRID_BUTTONS = {110, 106, 101, 100, 102, 103, 105, CeraCompat.SHADER_PACKS_BUTTON_ID, 8675309};

    @Unique
    private static final int veyra$BROADCAST_BUTTON = 107;

    @Unique
    private static final int veyra$DONE_BUTTON = 200;

    @Unique
    private static final int veyra$HEADER = 61;

    @Unique
    private static final int veyra$FOOTER = 33;

    @Unique
    private static final int veyra$TITLE_Y = (veyra$HEADER - (9 + 8 + 20)) / 2;

    @Unique
    private static final int veyra$TOP_ROW_Y = veyra$TITLE_Y + 9 + 8;

    @ModifyExpressionValue(method = "render", at = @At(value = "CONSTANT", args = "intValue=15"))
    private int veyra$modernTitleY(int y) {
        return VeyraScreensConfig.getModernOptionsLayout() ? veyra$TITLE_Y : y;
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void veyra$removeDeadSettings(CallbackInfo ci) {
        veyra$addShaderPacksButton();
        if (!VeyraScreensConfig.getModernOptionsLayout()) return;
        for (int id : veyra$REMOVED_BUTTONS) {
            for (int i = 0; i < this.buttons.size(); i++) {
                if (this.buttons.get(i).id == id) {
                    this.buttons.remove(i);
                    break;
                }
            }
        }

        for (ButtonWidget button : this.buttons) {
            if (button.y == this.height / 6 - 12) {
                button.x += button.x < this.width / 2 ? 1 : -1;
                button.y = veyra$TOP_ROW_Y;
            }
        }

        int count = 0;
        for (ButtonWidget button : this.buttons) {
            for (int id : veyra$GRID_BUTTONS) {
                if (button.id == id) count++;
            }
        }
        int gridTop = Math.min(veyra$HEADER + 30, this.height - veyra$FOOTER - 24 * ((count + 1) / 2));

        int slot = 0;
        for (int id : veyra$GRID_BUTTONS) {
            for (ButtonWidget button : this.buttons) {
                if (button.id != id) continue;
                button.x = this.width / 2 - 154 + slot % 2 * 158;
                button.y = gridTop + 24 * (slot / 2);
                slot++;
                break;
            }
        }

        for (ButtonWidget button : this.buttons) {
            if (button.id == veyra$DONE_BUTTON) {
                button.y = this.height - veyra$FOOTER + (veyra$FOOTER - 20) / 2;
                break;
            }
        }
    }

    @Inject(method = "buttonClicked", at = @At("HEAD"))
    private void veyra$openShaderPacks(ButtonWidget button, CallbackInfo ci) {
        if (button.id != CeraCompat.SHADER_PACKS_BUTTON_ID || !button.active) return;
        Screen screen = CeraCompat.shaderPacksScreen(this);
        if (screen != null) this.minecraft.openScreen(screen);
    }

    @Unique
    private void veyra$addShaderPacksButton() {
        if (!CeraCompat.hasShaderPacks()) return;
        int x = this.width / 2 + 5;
        int y = this.height / 6 + 72 - 6;
        for (int i = 0; i < this.buttons.size(); i++) {
            ButtonWidget button = this.buttons.get(i);
            if (button.id == veyra$BROADCAST_BUTTON) {
                x = button.x;
                y = button.y;
                this.buttons.remove(i);
                break;
            }
        }
        this.buttons.add(new ButtonWidget(CeraCompat.SHADER_PACKS_BUTTON_ID, x, y, 150, 20, I18n.translate("veyra.options.shaderPacks")));
    }
}
*///?}
