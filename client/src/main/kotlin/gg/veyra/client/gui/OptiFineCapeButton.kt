package gg.veyra.client.gui

import org.polyfrost.oneconfig.api.notifications.v1.Notifications
import gg.veyra.client.cosmetics.capes.CapeProvider
import gg.veyra.client.gui.wardrobe.openCapeEditor

//? if > 1.8.9 {
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.network.chat.Component
//?}

/**
 * OptiFine's "OptiFine Cape..." button on the Skin Customization screen: signs in to optifine.net
 * with the Minecraft account and opens its cape editor, then reloads the cape on return.
 */
object OptiFineCapeButton {
    const val LABEL = "OptiFine Cape..."
    private const val HINT = "Change or move your OptiFine cape on optifine.net"

    @JvmStatic
    fun press() {
        openCapeEditor(CapeProvider.OPTIFINE) { status ->
            runCatching { Notifications.info("OptiFine", status) }
        }
    }

    //? if > 1.8.9 {
    @JvmStatic
    fun create(width: Int): Button =
        Button.builder(Component.literal(LABEL)) { press() }
            .tooltip(Tooltip.create(Component.literal(HINT)))
            .width(width)
            .build()
    //?} else {
    /*const val LEGACY_BUTTON_ID = 0x4F465343
    *///?}
}
