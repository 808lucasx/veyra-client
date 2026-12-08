package gg.veyra.client.nameplate

import gg.veyra.client.VeyraBadge
import gg.veyra.client.VeyraCosmeticsConfig
import gg.veyra.client.nameplate.engine.NameplateBundleInfo
import gg.veyra.client.nameplate.render.NameplateDrawSources
import gg.veyra.client.nameplate.render.NameplateDrawTag
import gg.veyra.client.network.http.responses.BodySlot
import java.util.UUID

object NameplateBadges {
    const val NONE: Int = NameplateDrawTag.BADGE_NONE
    const val RESERVE: Int = NameplateBundleInfo.BADGE_RESERVE
    const val CARRIED: Int = NameplateBundleInfo.BADGE_CARRIED
    const val PLACED: Int = NameplateBundleInfo.BADGE_PLACED

    @JvmStatic
    fun placement(wearer: UUID): Int {
        if (!VeyraCosmeticsConfig.isVisible(BodySlot.Nameplate, wearer)) return NONE
        val equip = NameplateWearers.resolve(wearer) ?: return NONE
        return try {
            NameplateDrawSources.current.badgePlacement(equip)
        } catch (e: RuntimeException) {
            NONE
        }
    }

    @JvmStatic
    fun shown(wearer: UUID): Boolean = VeyraBadge.shouldBadge(wearer)
}
