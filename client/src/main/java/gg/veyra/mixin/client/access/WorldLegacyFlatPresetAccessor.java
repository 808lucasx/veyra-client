package gg.veyra.mixin.client.access;

//? if = 1.8.9 {
/*import net.minecraft.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.gui.screen.menu.world.FlatWorldPresetsScreen$FlatWorldPreset")
public interface WorldLegacyFlatPresetAccessor {
    @Accessor("presetItem")
    Item veyraItem();

    @Accessor("presetName")
    String veyraName();

    @Accessor("presetLayers")
    String veyraLayers();
}
*///?}
