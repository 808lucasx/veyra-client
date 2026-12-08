@file:OptIn(ExperimentalOneConfigUiApi::class)

package gg.veyra.client.emotes

import net.minecraft.client.Minecraft
import org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeybindManager
import org.polyfrost.oneconfig.api.ui.v1.keybind.TextInputFocus
import gg.veyra.client.VeyraConfig
import gg.veyra.client.VeyraControllers
import gg.veyra.client.gui.EmoteWheelOverlay
import gg.veyra.client.gui.WheelOverlay
import gg.veyra.client.utils.ClientPlatform

object EmoteWheelKeybind {
    @Volatile
    private var keyHeld = false

    @Volatile
    private var controllerHeld = false

    fun isHeld(): Boolean = keyHeld || controllerHeld

    fun onKeybindState(pressed: Boolean) {
        keyHeld = pressed
        if (!pressed || WheelOverlay.isOpen) return
        if (Minecraft.getInstance().player != null && ClientPlatform.currentScreen() == null) {
            EmoteWheelOverlay.open()
            return
        }
        EmoteWheelOverlay.openOverLobby()
    }

    fun onControllerState(pressed: Boolean) {
        controllerHeld = pressed
        if (!pressed || WheelOverlay.isOpen) return
        if (Minecraft.getInstance().player == null || ClientPlatform.currentScreen() != null) return
        EmoteWheelOverlay.open()
    }

    fun isBound(): Boolean = VeyraConfig.emoteWheelKeybind.isBound

    fun claimsKey(key: Int, modifiers: Int): Boolean {
        val wheel = VeyraConfig.emoteWheelKeybind
        if (!wheel.isBound || wheel.keyCodes?.contains(key) != true || TextInputFocus.isTyping) return false
        return wheel.test(KeybindManager.heldKeys + key, emptySet(), (modifiers and MODIFIER_MASK).toByte())
    }

    fun claimsButton(button: Int): Boolean {
        val wheel = VeyraConfig.emoteWheelKeybind
        return wheel.isBound && !TextInputFocus.isTyping && KeybindManager.isTriggeredByMouse(wheel, button)
    }

    private const val MODIFIER_MASK = 0xF

    fun canBindController(): Boolean = VeyraControllers.canBindEmoteWheel()

    fun conflictingKeybindNames(): List<String> {
        val wheel = VeyraConfig.emoteWheelKeybind
        if (!wheel.isBound) return emptyList()
        return runCatching {
            KeybindManager.configKeybinds().asSequence()
                .mapNotNull { entry ->
                    if (entry.keybind === wheel || !wheel.conflictsWith(entry.keybind)) return@mapNotNull null
                    entry.title
                }
                .distinct()
                .toList()
        }.getOrDefault(emptyList())
    }
}
