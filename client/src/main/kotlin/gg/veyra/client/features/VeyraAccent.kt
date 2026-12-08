package gg.veyra.client.features

import org.apache.logging.log4j.LogManager
import org.polyfrost.compose.render.PolyColor
import org.polyfrost.design.ui.internal.themes.updateAccent
import org.polyfrost.oneconfig.internal.ThemeConfig
import gg.veyra.client.VeyraConfig

/**
 * Veyra's accent colour. OneConfig ships a blue default; on first start Veyra replaces it with
 * its own violet once, so a colour the player picks later is never overwritten.
 */
object VeyraAccent {
    const val ARGB: Int = 0xFF7C3AED.toInt()
    private const val ONECONFIG_DEFAULT: Int = 0xFF2B4BFF.toInt()

    private val logger = LogManager.getLogger("Veyra/Accent")

    fun initialize() {
        if (VeyraConfig.veyraAccentApplied) return
        runCatching {
            if (ThemeConfig.accentColor.argb == ONECONFIG_DEFAULT) {
                val colour = PolyColor(ARGB)
                val config = ThemeConfig.INSTANCE
                val property = config?.getTree()?.getProp("accentColor")
                if (config != null && property != null) {
                    property.setAs(colour)
                    config.save()
                } else {
                    ThemeConfig.accentColor = colour
                }
                updateAccent()
            }
            VeyraConfig.veyraAccentApplied = true
            VeyraConfig.save()
        }.onFailure { logger.warn("Could not apply the Veyra accent colour", it) }
    }
}
