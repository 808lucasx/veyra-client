package gg.veyra.compat.capes

import gg.veyra.client.cosmetics.capes.CapeLook
import gg.veyra.client.cosmetics.capes.CapeProvider
import gg.veyra.client.cosmetics.capes.CapeSource
import gg.veyra.client.cosmetics.capes.CapeTarget
import gg.veyra.client.cosmetics.capes.CapeTier

//? if > 1.8.9 {
import net.minecraft.client.Minecraft
//?}

internal object WynntilsCapeSource : CapeSource {
    override val provider = CapeProvider.WYNNTILS
    override val tier = CapeTier.VIEW_ONLY

    override fun available(): Boolean = WynntilsCapes.available()

    override fun capeFor(target: CapeTarget): CapeLook {
        //? if > 1.8.9 {
        val player = Minecraft.getInstance().level?.getPlayerByUUID(target.id) ?: return CapeLook.None
        return if (WynntilsCapes.drawsCape(player)) CapeLook.Below else CapeLook.None
        //?} else {
        /*return CapeLook.None
        *///?}
    }
}
