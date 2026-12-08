package gg.veyra.mixin.client.cosmetics;

//? if >= 1.21.10 {
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
//?}

//? if >= 1.21.4 {
import gg.veyra.client.cosmetics.access.AvatarEmoteRenderAccess;
import gg.veyra.client.cosmetics.signals.PlayerSignalRecord;
import gg.veyra.client.cosmetics.signals.PlayerSignalsRenderAccess;
import gg.veyra.client.emotes.playback.EmoteController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
//?}

//? if >= 1.21.10 {
@Mixin(AvatarRenderState.class)
//?}
public class MixinAvatarRenderState
    //? if >= 1.21.4
    implements AvatarEmoteRenderAccess, PlayerSignalsRenderAccess
{
    //? if >= 1.21.4 {
    @Unique
    private EmoteController veyra$boundEmoteController;

    @Override
    public EmoteController veyra$boundEmoteController() {
        EmoteController controller = veyra$boundEmoteController;
        if (controller == null) {
            controller = new EmoteController();
            veyra$boundEmoteController = controller;
        }
        return controller;
    }

    @Override
    public void veyra$bindEmoteController(EmoteController controller) {
        veyra$boundEmoteController = controller;
    }

    @Unique
    private PlayerSignalRecord veyra$signals;

    @Override
    public PlayerSignalRecord veyra$signals() {
        return veyra$signals;
    }

    @Override
    public void veyra$setSignals(PlayerSignalRecord record) {
        veyra$signals = record;
    }
    //?}
}
