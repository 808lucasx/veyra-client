package gg.veyra

import gg.veyra.client.VeyraSentry
import gg.veyra.compat.ModConfigDefaults

//? if fabric || ornithe {
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint
//?}

class VeyraPreLaunch
//? if fabric || ornithe {
    : PreLaunchEntrypoint
//?}
{

    //? if fabric || ornithe {
    override
    //?}
    fun onPreLaunch() {
        VeyraSentry.markGameThread()
        VeyraSentry.initialize()
        ModConfigDefaults.apply()
    }

}
