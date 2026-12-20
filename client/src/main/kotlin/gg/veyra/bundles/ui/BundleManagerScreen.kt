@file:OptIn(ExperimentalOneConfigUiApi::class, ExperimentalDesignUiApi::class)

package gg.veyra.bundles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import org.polyfrost.design.ui.ExperimentalDesignUiApi
import org.polyfrost.design.ui.components.Checkbox
import org.polyfrost.design.ui.components.ControlSize
import org.polyfrost.design.ui.components.ControlStyle
import org.polyfrost.design.ui.components.DialogTitle
import org.polyfrost.design.ui.components.EmptyState
import org.polyfrost.design.ui.components.ProgressBar
import org.polyfrost.design.ui.components.SegmentedChips
import org.polyfrost.design.ui.components.Select
import org.polyfrost.design.ui.components.StatusTone
import org.polyfrost.design.ui.components.Switch
import org.polyfrost.design.ui.components.Text
import org.polyfrost.design.ui.components.TextButton
import org.polyfrost.design.ui.components.ToastHost
import org.polyfrost.design.ui.components.Toasts
import org.polyfrost.design.ui.theme.PolyTheme
import gg.veyra.bundles.api.BundleService
import gg.veyra.bundles.api.BundleService.BundleView
import gg.veyra.bundles.api.BundleService.Choice
import gg.veyra.bundles.api.BundleService.FileView
import gg.veyra.bundles.api.BundleService.Leaving
import gg.veyra.bundles.api.BundleService.Snapshot
import gg.veyra.bundles.api.BundleService.UpdateMode
import org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi
import org.polyfrost.oneconfig.api.ui.v1.platform.OneConfigComposeScreen
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private enum class ManagerTab { BUNDLES, YOUR_MODS }

private val TIME_FORMAT = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault())

internal class BundleManagerScreen(parent: Screen?) : OneConfigComposeScreen(previous = parent, renderMode = RenderMode.Continuous) {
    @Composable
    override fun Content() {
        val service = BundleState.service()
        val snapshot = BundleState.snapshot.value
        Dialog(onDismiss = ::dismiss, width = 720.dp) {
            DialogTitle(tr("veyra.ui.manager.title"))
            if (service == null || snapshot == null) {
                EmptyState(tr("veyra.ui.unavailable.title"), text = tr("veyra.ui.unavailable.text"))
            } else {
                Manager(service, snapshot)
            }
            Buttons { TextButton(tr("veyra.ui.done"), ::dismiss, style = ControlStyle.Primary) }
        }
        ToastHost()
    }
}

@Composable
private fun ColumnScope.Manager(service: BundleService, snapshot: Snapshot) {
    var checking by remember { mutableStateOf(false) }
    val busy = snapshot.busy() || checking
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Secondary(
            if (snapshot.lastCheck() > 0) tr("veyra.ui.manager.last_check", TIME_FORMAT.format(Instant.ofEpochMilli(snapshot.lastCheck())))
            else tr("veyra.ui.manager.never_checked"),
            Modifier.weight(1f),
        )
        TextButton(tr("veyra.ui.manager.check_now"), {
            checking = true
            service.checkNow().whenComplete { _, error ->
                Minecraft.getInstance().execute {
                    checking = false
                    BundleState.refresh()
                    if (error != null) Toasts.show(tr("veyra.ui.manager.check_failed", error.cause?.message ?: error.message ?: ""), StatusTone.Danger)
                }
            }
        }, enabled = !busy, size = ControlSize.Compact)
    }
    if (busy) ProgressBar(null, Modifier.fillMaxWidth())
    if (snapshot.restartNeeded()) {
        Panel {
            Text(tr("veyra.ui.manager.restart"), color = PolyTheme.current.warning)
        }
    }
    var tab by remember { mutableStateOf(ManagerTab.BUNDLES) }
    SegmentedChips(ManagerTab.entries, tab, { tab = it }, label = {
        when (it) {
            ManagerTab.BUNDLES -> tr("veyra.ui.manager.tab.bundles")
            ManagerTab.YOUR_MODS -> tr("veyra.ui.manager.tab.your_mods", snapshot.userUpdates().size)
        }
    })
    when (tab) {
        ManagerTab.BUNDLES -> BundlesTab(service, snapshot)
        ManagerTab.YOUR_MODS -> UserModsTab(service, snapshot)
    }
}

private class DisableRequest(val name: String, val leaving: Leaving, val apply: (List<String>) -> Unit)

private fun checkDependents(
    service: BundleService, bundle: String, key: String?, choice: Choice, name: String,
    ask: (DisableRequest) -> Unit, apply: (List<String>) -> Unit,
) {
    val screen = currentScreen()
    service.leaving(bundle, key, choice).whenComplete { leaving, error ->
        Minecraft.getInstance().execute {
            if (currentScreen() === screen) {
                when {
                    error != null -> Toasts.show(tr("veyra.ui.disable.failed"), StatusTone.Danger)
                    leaving.dependents().isEmpty() -> apply(emptyList())
                    else -> ask(DisableRequest(name, leaving, apply))
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.BundlesTab(service: BundleService, snapshot: Snapshot) {
    val bundles = snapshot.bundles().filter { !it.hidden() }.sortedWith(compareBy({ it.category().orEmpty() }, { it.name() }))
    if (bundles.isEmpty()) {
        EmptyState(tr("veyra.ui.manager.no_bundles"))
        return
    }
    var request by remember { mutableStateOf<DisableRequest?>(null) }
    ScrollBody {
        bundles.forEach { BundleCard(service, it) { pending -> request = pending } }
    }
    request?.let { pending ->
        val dependents = pending.leaving.dependents()
        Dialog(onDismiss = { request = null }) {
            DialogTitle(tr("veyra.ui.disable.title", pending.name))
            Secondary(tr("veyra.ui.disable.description"))
            ScrollBody { dependents.forEach { Heading(it.name()) } }
            Buttons {
                TextButton(tr("veyra.ui.cancel"), { request = null })
                TextButton(tr("veyra.ui.disable.anyway"), {
                    request = null
                    pending.apply(emptyList())
                }, style = ControlStyle.Danger)
                TextButton(tr("veyra.ui.disable.all"), {
                    request = null
                    pending.apply(dependents.map { it.path() })
                }, style = ControlStyle.Primary)
            }
        }
    }
}

@Composable
private fun BundleCard(service: BundleService, bundle: BundleView, ask: (DisableRequest) -> Unit) {
    var expanded by remember(bundle.name()) { mutableStateOf(false) }
    val files = bundle.files().filter { !it.hidden() }
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Heading(bundle.name())
                Secondary(
                    listOfNotNull(
                        bundle.category()?.takeIf { it.isNotBlank() },
                        tr("veyra.ui.bundle.files", files.size),
                        tr(if (bundle.enabled()) "veyra.ui.bundle.taken" else "veyra.ui.bundle.turned_down"),
                    ).joinToString(" · "),
                )
            }
            if (files.isNotEmpty()) {
                TextButton(tr(if (expanded) "veyra.ui.bundle.hide_files" else "veyra.ui.bundle.show_files"), { expanded = !expanded }, size = ControlSize.Compact)
            }
            Switch(bundle.enabled(), { enabled ->
                if (enabled) service.setBundleEnabled(bundle.name(), true)
                else checkDependents(service, bundle.name(), null, Choice.DISABLED, bundle.name(), ask) {
                    service.setBundleEnabled(bundle.name(), false, it)
                }
            }, stateLabel = false)
        }
        if (expanded) files.forEach { FileControls(service, it, bundle.enabled(), ask) }
    }
}

@Composable
private fun FileControls(service: BundleService, file: FileView, bundleEnabled: Boolean, ask: (DisableRequest) -> Unit) {
    FileRow(file) {
        val set = { choice: Choice ->
            if (choice == Choice.ENABLED) service.setFileChoice(file.bundle(), file.key(), choice)
            else {
                val name = file.name().takeUnless { it.isNullOrBlank() } ?: file.path().substringAfterLast('/')
                checkDependents(service, file.bundle(), file.key(), choice, name, ask) {
                    service.setFileChoice(file.bundle(), file.key(), choice, it)
                }
            }
        }
        if (file.choice() == Choice.REMOVED) {
            Secondary(tr("veyra.ui.file.removed"))
            TextButton(tr("veyra.ui.file.restore"), { set(Choice.ENABLED) }, enabled = bundleEnabled, size = ControlSize.Compact)
        } else {
            if (!file.installed() && file.choice() == Choice.ENABLED) Secondary(tr("veyra.ui.file.pending"))
            Switch(file.choice() == Choice.ENABLED, { set(if (it) Choice.ENABLED else Choice.DISABLED) }, enabled = bundleEnabled, stateLabel = false)
            TextButton(tr("veyra.ui.file.delete"), { set(Choice.REMOVED) }, enabled = bundleEnabled, style = ControlStyle.Danger, size = ControlSize.Compact)
        }
    }
}

@Composable
private fun ColumnScope.UserModsTab(service: BundleService, snapshot: Snapshot) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("veyra.ui.update_mode.title"), Modifier.weight(1f))
        Select(snapshot.updateMode(), UpdateMode.entries, service::setUpdateMode, Modifier.width(240.dp), label = { it.label() })
    }
    val updates = snapshot.userUpdates()
    if (updates.isEmpty()) {
        EmptyState(tr("veyra.ui.updates.none"))
        return
    }
    val selected = remember { mutableStateListOf<String>() }
    val hashes = updates.map { it.hash() }.toSet()
    val chosen = selected.filter { it in hashes }
    ScrollBody {
        updates.forEach { update ->
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(update.hash() in selected, { if (it) selected += update.hash() else selected -= update.hash() })
                    UpdateSummary(update, Modifier.weight(1f))
                }
            }
        }
    }
    Buttons {
        TextButton(tr("veyra.ui.updates.decline"), { service.declineUserUpdates(chosen); selected.clear() }, enabled = chosen.isNotEmpty())
        TextButton(tr("veyra.ui.updates.update_selected"), { service.applyUserUpdates(chosen); selected.clear() }, enabled = chosen.isNotEmpty())
        TextButton(tr("veyra.ui.updates.update_all"), { service.applyUserUpdates(updates.map { it.hash() }) }, style = ControlStyle.Primary)
    }
}
