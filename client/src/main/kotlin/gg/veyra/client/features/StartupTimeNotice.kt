package gg.veyra.client.features

import net.minecraft.client.Minecraft
import org.polyfrost.oneconfig.api.event.v1.eventHandler
import org.polyfrost.oneconfig.api.event.v1.events.TickEvent
import org.polyfrost.oneconfig.api.notifications.v1.Notifications
import gg.veyra.client.VeyraConfig
import gg.veyra.client.lobby.StartupOverlay
import gg.veyra.client.utils.ClientPlatform
import gg.veyra.privacy.LauncherEnvironment
import java.lang.management.ManagementFactory
import java.util.Locale

object StartupTimeNotice {
    private var done = false

    fun register() {
        eventHandler { _: TickEvent.End -> check() }.register()
    }

    private fun check() {
        if (done || !loaded()) return
        done = true
        if (!VeyraConfig.startupTimeNotification) return
        val startMillis = runCatching { ManagementFactory.getRuntimeMXBean().startTime }.getOrNull() ?: return
        val seconds = (System.currentTimeMillis() - startMillis) / 1000.0
        runCatching { Notifications.info(setTitle(), String.format(Locale.ROOT, "Game loaded in %.1fs", seconds)) }
    }

    private fun loaded(): Boolean {
        if (StartupOverlay.active || ClientPlatform.currentScreen() == null) return false
        val mc = Minecraft.getInstance()
        //? if >= 26.2 {
        return mc.isGameLoadFinished && mc.gui.overlay() == null
        //?} elif > 1.8.9 {
        /*return mc.isGameLoadFinished && mc.overlay == null
        *///?} else {
        /*return mc != null
        *///?}
    }

    private fun setTitle(): String {
        return if (LauncherEnvironment.isOneClient) "Veyra" else "Veyra"
    }
    
}
