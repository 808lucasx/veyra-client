@file:OptIn(ExperimentalDesignUiApi::class)

package gg.veyra.client.gui.gamesocial

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.polyfrost.design.ui.ExperimentalDesignUiApi
import org.polyfrost.design.ui.components.ControlSize
import org.polyfrost.design.ui.components.ControlStyle
import org.polyfrost.design.ui.components.Text
import org.polyfrost.design.ui.components.TextButton
import org.polyfrost.design.ui.components.IconButton
import org.polyfrost.design.ui.components.TooltipPlacement
import org.polyfrost.design.ui.theme.PolyTheme
import gg.veyra.client.gui.SocialGroupAvatar
import gg.veyra.client.gui.lobbyshell.BackButton
import gg.veyra.client.gui.lobbyshell.LeaveVoiceButton
import gg.veyra.client.gui.lobbyshell.LobbyIcons
import gg.veyra.client.gui.lobbyshell.PanelTitle
import gg.veyra.client.gui.lobbyshell.PartyButtons
import gg.veyra.client.gui.lobbyshell.PartySeats
import gg.veyra.client.gui.lobbyshell.PlayTogetherBanner
import gg.veyra.client.gui.lobbyshell.VoiceButtons
import gg.veyra.client.gui.lobbysocial.ConversationBody
import gg.veyra.client.gui.lobbysocial.LocalSocialLook
import gg.veyra.client.gui.lobbysocial.PartyIcons
import gg.veyra.client.gui.lobbysocial.SocialChatLink
import gg.veyra.client.gui.lobbysocial.SocialHost
import gg.veyra.client.gui.lobbysocial.SocialPageState
import gg.veyra.client.gui.lobbysocial.SocialSnapshot
import gg.veyra.client.gui.lobbysocial.VoiceModeChips
import gg.veyra.client.network.http.responses.LocationKind
import gg.veyra.client.network.http.responses.Party
import gg.veyra.client.party.PartyPresence
import gg.veyra.client.party.PartyRepository
import gg.veyra.client.party.PartyVoice
import gg.veyra.client.party.PlayTogether
import gg.veyra.client.social.GroupsRepository
import org.polyfrost.design.ui.components.Divider

private const val SEAT_COLUMNS = 4
private const val NARROW_SEAT_COLUMNS = 2

private val NarrowPane = 560.dp
private val Edge = 24.dp

@Composable
internal fun PartyPane(
    window: SocialWindowState,
    host: SocialHost,
    state: SocialPageState,
    snapshot: SocialSnapshot,
    party: Party,
    reconnecting: Boolean,
    modifier: Modifier,
) {
    val thread = snapshot.threads.firstOrNull { it.party && it.id == party.chatGroupId }
    LaunchedEffect(thread?.id) { thread?.let(state.source::open) }
    BoxWithConstraints(modifier) {
        val narrow = maxWidth < NarrowPane
        Column(Modifier.fillMaxSize()) {
            RoomHeader(window, party, narrow)
            Divider()
            PlayTogetherBanner(Modifier.padding(start = Edge, end = Edge, top = 16.dp))
            Box(Modifier.padding(start = Edge, end = Edge, top = 16.dp)) {
                PartySeats(host, party, if (narrow) NARROW_SEAT_COLUMNS else SEAT_COLUMNS, inviteSeat = true)
            }
            RoomVoice(window, party)
            Divider()
            RoomChat(thread?.id, snapshot, reconnecting)
        }
    }
}

@Composable
private fun ColumnScope.RoomChat(threadId: Int?, snapshot: SocialSnapshot, reconnecting: Boolean) {
    val groups by GroupsRepository.groups.collectAsState()
    val thread = snapshot.threads.firstOrNull { it.id == threadId }
    val group = groups.firstOrNull { it.id == threadId }
    val chat = SocialChatLink.active?.takeIf { it.id == threadId }
    if (thread == null || group == null || chat == null) {
        Spacer(Modifier.weight(1f))
        return
    }
    ConversationBody(chat, thread, group, "Message your party", "Reconnecting".takeIf { reconnecting })
}

@Composable
private fun RoomHeader(window: SocialWindowState, party: Party, narrow: Boolean) {
    val back = LocalSocialLook.current.backButton
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(horizontal = Edge),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (back) BackButton(window::closeParty)
        SocialGroupAvatar(party.members.map { it.player }, 34.dp, ringColor = Color.Transparent, grid = true)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PanelTitle("Party")
            Text("${party.members.size} of ${PartyRepository.MAX_MEMBERS} · ${party.members.count { it.online }} online", color = PolyTheme.current.mutedText, style = PolyTheme.current.typography.small, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
        }
        BringPartyButton(party)
        if (!narrow) TextButton(text = "Leave", onClick = { PartyRepository.leave() }, modifier = Modifier, size = ControlSize.Large)
        PartyButtons(party, window::showVoice)
        if (!back) IconButton(icon = LobbyIcons.CLOSE, contentDescription = "Close party", onClick = window::closeParty, modifier = Modifier.size(34.dp), tint = PolyTheme.current.textColor, tooltipPlacement = TooltipPlacement.BelowStart)
    }
}

@Composable
private fun BringPartyButton(party: Party) {
    val here = PartyPresence.local.location
    if (!PartyRepository.isLeader(party) || here.kind != LocationKind.Server) return
    val away = PartyRepository.others(party).any { it.online && it.state?.location?.key != here.key }
    val play = PlayTogether.active
    val running = play != null && play.stage != PlayTogether.Stage.DONE
    if (!away && !running) return
    TextButton(
        text = if (running) "Bringing party" else "Bring party here",
        onClick = PlayTogether::bringHere,
        modifier = Modifier,
        style = ControlStyle.Primary,
        enabled = !running,
        size = ControlSize.Large,
    )
}

@Composable
private fun RoomVoice(window: SocialWindowState, party: Party) {
    val voice by PartyVoice.ui.collectAsState()
    Row(
        Modifier.fillMaxWidth().padding(start = Edge, end = Edge, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Voice", style = PolyTheme.current.typography.body.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
        VoiceModeChips(party)
        Spacer(Modifier.weight(1f))
        if (!voice.inVoice || window.singlePane) VoiceButtons(party, leave = false)
        IconButton(icon = PartyIcons.SETTINGS, contentDescription = "Voice and devices", onClick = window::showVoice, modifier = Modifier.size(34.dp), tint = PolyTheme.current.textColor, tooltipPlacement = TooltipPlacement.BelowStart)
        if (voice.inVoice && window.singlePane) LeaveVoiceButton()
    }
}
