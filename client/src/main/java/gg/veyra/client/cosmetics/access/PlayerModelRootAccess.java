package gg.veyra.client.cosmetics.access;

//? if > 1.8.9 {
import net.minecraft.client.model.geom.ModelPart;

public interface PlayerModelRootAccess {
    ModelPart veyra$root();
}
//?} else {
/*import net.minecraft.client.render.model.ModelPart;

public interface PlayerModelRootAccess {
    ModelPart veyra$root();

    void veyra$resetPart(ModelPart part);

    void veyra$copyRest(ModelPart part, float[] out);

    void veyra$markPosed();

    void veyra$resetPose();
}
*///?}
