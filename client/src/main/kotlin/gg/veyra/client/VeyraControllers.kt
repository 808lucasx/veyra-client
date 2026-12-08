package gg.veyra.client

import org.polyfrost.compose.host.controller.ControllerAction
import org.polyfrost.compose.host.controller.ControllerButton
import org.polyfrost.compose.host.controller.Controllers
import org.polyfrost.oneconfig.api.event.v1.eventHandler
import org.polyfrost.oneconfig.api.event.v1.events.TickEvent
import gg.veyra.client.emotes.EmoteWheelKeybind
import gg.veyra.client.gui.VeyraOneConfigIntegration
import gg.veyra.client.gui.WheelOverlay
import gg.veyra.client.party.PartyVoice
import gg.veyra.client.ping.PingInput
import gg.veyra.client.social.SocialOverlay

object VeyraControllers {
    private const val CATEGORY = "veyra.controller.category"

    private class Held(val action: ControllerAction, val onChange: (Boolean) -> Unit) {
        var down = false

        fun poll() {
            val now = action.isPressed
            if (now == down) return
            down = now
            onChange(now)
        }
    }

    private val held = ArrayList<Held>()
    private var emoteWheel: ControllerAction? = null

    fun initialize() {
        tap("open_socials", "openSocials") { SocialOverlay.toggle() }
        tap("open_wardrobe", "openWardrobe") { VeyraOneConfigIntegration.openCosmeticsFromKeybind() }
        tap("toggle_mute", "toggleMute") { PartyVoice.onToggleMuteKey() }
        tap("toggle_deafen", "toggleDeafen") { PartyVoice.onToggleDeafenKey() }
        tap("join_leave_voice", "joinLeaveVoice") { PartyVoice.onJoinLeaveKey() }
        emoteWheel = hold("emote_wheel", "emoteWheel") { EmoteWheelKeybind.onControllerState(it) }
        register("emote_wheel_next", "emoteWheelNext", radial = false, ControllerButton.B).onPress { WheelOverlay.page(1) }
        hold("ping", "ping") { PingInput.onControllerState(it) }
        hold("push_to_talk", "pushToTalk") { PartyVoice.onControllerPushToTalk(it) }
        eventHandler<TickEvent.End> { for (entry in held) entry.poll() }
    }

    fun canBindEmoteWheel(): Boolean = emoteWheel?.isRebindable == true

    private fun register(id: String, name: String, radial: Boolean, button: ControllerButton = ControllerButton.NONE): ControllerAction =
        Controllers.register("veyra:$id", "veyra.controller.$name", button, category = CATEGORY, radial = radial)

    private fun tap(id: String, name: String, run: () -> Unit) {
        register(id, name, radial = true).onPress { run() }
    }

    private fun hold(id: String, name: String, onChange: (Boolean) -> Unit): ControllerAction =
        register(id, name, radial = false).also { held += Held(it, onChange) }
}
