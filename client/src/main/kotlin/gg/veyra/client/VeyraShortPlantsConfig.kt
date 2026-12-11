package gg.veyra.client

import org.polyfrost.oneconfig.api.config.v1.Config
import org.polyfrost.oneconfig.api.config.v1.annotations.MasterToggle
import gg.veyra.VeyraConstants
import gg.veyra.client.features.ShortPlants

/** Short Plants: a mod card with its own on/off switch that hides the upper half of two-block plants. */
object VeyraShortPlantsConfig : Config(
    "${VeyraConstants.ID}-short-plants.json",
    "Short Plants",
    Category.QOL,
) {
    @JvmStatic
    @MasterToggle
    var enabled = false

    init {
        addCallback("enabled") { ShortPlants.rebuild() }
    }
}
