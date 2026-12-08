package gg.veyra.client.cosmetics.access;

//? if > 1.8.9 {
import gg.veyra.client.emotes.playback.EmoteController;

public interface AvatarEmoteRenderAccess {

    EmoteController veyra$boundEmoteController();

    void veyra$bindEmoteController(EmoteController controller);
}
//?}
