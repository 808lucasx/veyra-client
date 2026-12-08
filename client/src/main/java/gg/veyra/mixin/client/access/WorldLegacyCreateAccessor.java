package gg.veyra.mixin.client.access;

//? if = 1.8.9 {
/*import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.world.CreateWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CreateWorldScreen.class)
public interface WorldLegacyCreateAccessor {
    @Accessor("parent")
    Screen veyraParent();

    @Accessor("worldName")
    String veyraWorldName();

    @Accessor("seed")
    String veyraSeed();

    @Accessor("gameModeName")
    String veyraGameModeName();

    @Accessor("structures")
    boolean veyraStructures();

    @Accessor("allowCommands")
    boolean veyraAllowCommands();

    @Accessor("generatorType")
    int veyraGeneratorType();

    @Accessor("worldName")
    void veyraSetWorldName(String value);

    @Accessor("seed")
    void veyraSetSeed(String value);

    @Accessor("gameModeName")
    void veyraSetGameModeName(String value);

    @Accessor("structures")
    void veyraSetStructures(boolean value);

    @Accessor("allowCommands")
    void veyraSetAllowCommands(boolean value);

    @Accessor("cheatsEnabled")
    void veyraSetCheatsEnabled(boolean value);

    @Accessor("bonusChest")
    void veyraSetBonusChest(boolean value);

    @Accessor("hardcore")
    void veyraSetHardcore(boolean value);

    @Accessor("generatorType")
    void veyraSetGeneratorType(int value);
}
*///?}
