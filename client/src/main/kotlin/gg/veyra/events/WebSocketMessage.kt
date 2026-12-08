package gg.veyra.events

import org.polyfrost.oneconfig.api.event.v1.events.Event
import gg.veyra.client.network.websocket.ClientboundPacket

class WebSocketMessage(val packet: ClientboundPacket) : Event