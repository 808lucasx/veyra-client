package gg.veyra.bundles.ui

import androidx.compose.runtime.mutableStateOf
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import gg.veyra.bundles.BundleUpdater
import gg.veyra.bundles.api.BundleService
import gg.veyra.bundles.api.BundleService.Snapshot

internal object BundleState {
    private var listening: BundleService? = null

    val snapshot = mutableStateOf<Snapshot?>(null)

    val shown = HashSet<String>()

    fun service(): BundleService? {
        val service = BundleUpdater.startIfAllowed() ?: return null
        if (listening !== service) {
            listening = service
            service.addListener { Minecraft.getInstance().execute(::refresh) }
            refresh()
        }
        return service
    }

    private var waitingMenu = java.lang.ref.WeakReference<Screen>(null)

    fun waitForCatalog(menu: Screen?) {
        waitingMenu = java.lang.ref.WeakReference(menu)
    }

    fun refresh() {
        snapshot.value = BundleService.get()?.snapshot()
        val menu = waitingMenu.get() ?: return
        if (snapshot.value?.busy() != false) return
        waitingMenu.clear()
        if (currentScreen() === menu) (MenuPrompts().apply(menu) as? Screen)?.let(::openScreen)
    }

    fun current(): Snapshot? = service()?.let { snapshot.value }

    val onboarded: Boolean
        get() = snapshot.value?.onboarded() ?: true

    fun markOnboarded() {
        BundleService.get()?.markOnboarded()
    }
}

internal fun tr(key: String, vararg args: Any): String = Component.translatable(key, *args).string

internal fun openScreen(screen: Screen?) {
    val mc = Minecraft.getInstance()
    //? if >= 26.2 {
    mc.gui.setScreen(screen)
    //?} else {
    /*mc.setScreen(screen)
    *///?}
}

internal fun currentScreen(): Screen? {
    val mc = Minecraft.getInstance()
    //? if >= 26.2 {
    return mc.gui.screen()
    //?} else {
    /*return mc.screen
    *///?}
}
