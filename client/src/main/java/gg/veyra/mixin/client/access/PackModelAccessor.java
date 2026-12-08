package gg.veyra.mixin.client.access;

//? if > 1.8.9 {
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PackSelectionModel.class)
public interface PackModelAccessor {
    @Accessor("repository")
    PackRepository veyra$repository();

    @Accessor("output")
    Consumer<PackRepository> veyra$output();

    //? if >= 1.21.10 {
    @Mutable
    @Accessor("onListChanged")
    void veyra$setOnListChanged(Consumer<PackSelectionModel.EntryBase> callback);
    //?} else {
    /*@Mutable
    @Accessor("onListChanged")
    void veyra$setOnListChanged(Runnable callback);
    *///?}

    @Invoker("updateRepoSelectedList")
    void veyra$updateRepoSelectedList();
}
//?}
