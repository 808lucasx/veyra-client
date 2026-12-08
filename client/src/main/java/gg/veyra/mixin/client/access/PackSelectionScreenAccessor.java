package gg.veyra.mixin.client.access;

//? if > 1.8.9 {
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PackSelectionScreen.class)
public interface PackSelectionScreenAccessor {
    @Accessor("model")
    PackSelectionModel veyra$model();

    @Accessor("packDir")
    Path veyra$packDir();

    @Accessor("ticksToReload")
    long veyra$ticksToReload();

    @Accessor("ticksToReload")
    void veyra$setTicksToReload(long ticks);

    @Invoker("closeWatcher")
    void veyra$closeWatcher();

    @Invoker("copyPacks")
    static void veyra$copyPacks(Minecraft minecraft, List<Path> files, Path targetDir) {
        throw new AssertionError();
    }
}
//?}
