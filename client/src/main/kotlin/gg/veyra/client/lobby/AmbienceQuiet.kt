package gg.veyra.client.lobby

import net.minecraft.client.Minecraft
import org.polyfrost.oneconfig.internal.ui.sound.UiSounds
import gg.veyra.client.VeyraLobbyConfig
import gg.veyra.client.media.SystemMedia
import gg.veyra.client.utils.ClientPlatform

object AmbienceQuiet {
    private const val CHECK_TICKS = 10

    private var ticks = 0
    private var watching = false

    @JvmStatic
    var quiet = false
        private set

    fun tick() {
        if (++ticks < CHECK_TICKS) return
        ticks = 0
        val watch = VeyraLobbyConfig.muteAmbienceDuringMedia && SystemMedia.supported() && menusOpen()
        if (watch != watching) {
            watching = watch
            if (watch) SystemMedia.acquire() else SystemMedia.release()
        }
        val now = VeyraLobbyConfig.lobbyMusicMuted || watching && SystemMedia.playing()
        if (now == quiet) return
        quiet = now
        runCatching { (UiSounds as Any as UiAmbienceAccess).`veyra$setQuiet`(now) }
    }

    private fun menusOpen(): Boolean = Minecraft.getInstance().level == null || ClientPlatform.currentScreen() != null
}
