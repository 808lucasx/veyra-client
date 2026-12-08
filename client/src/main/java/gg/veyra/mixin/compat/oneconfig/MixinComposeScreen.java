package gg.veyra.mixin.compat.oneconfig;

//? if = 1.8.9 {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.polyfrost.compose.minecraft.screen.ComposeScreen;
import gg.veyra.client.gui.MenuPanorama;
import gg.veyra.client.gui.VeyraLobbyScreen;
import gg.veyra.client.lobby.LobbyScene;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ComposeScreen.class, remap = false)
public abstract class MixinComposeScreen {
    @Shadow
    private TitleScreen panorama;

    @Inject(method = "render", at = @At("HEAD"), remap = true)
    private void veyra$drawBackdrop(int mouseX, int mouseY, float tickDelta, CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        if (LobbyScene.showing() || self instanceof VeyraLobbyScreen) {
            panorama = null;
            return;
        }
        if (MenuPanorama.drawComposeBackdrop(self)) {
            panorama = null;
        } else if (panorama == null && Minecraft.getInstance().world == null) {
            panorama = MenuPanorama.legacyPanorama();
        }
    }
}
*///?}
