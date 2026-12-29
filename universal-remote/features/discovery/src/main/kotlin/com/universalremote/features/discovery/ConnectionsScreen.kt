package com.universalremote.features.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.universalremote.core.database.user.IrBridge
import com.universalremote.core.hardware.HardwareReport
import com.universalremote.core.hardware.LanAddress
import com.universalremote.core.ui.AppTopBar
import com.universalremote.core.ui.InfoRow
import com.universalremote.core.ui.SectionTitle

@Composable
fun ConnectionsRoute(onBack: () -> Unit, viewModel: ConnectionsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Wi-Fi or NFC may have been switched while the user was in system settings.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    ConnectionsScreen(state, onBack, viewModel::refresh, viewModel::addBridge, viewModel::deleteBridge)
}

@Composable
fun ConnectionsScreen(
    state: ConnectionsState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onAddBridge: (String, String) -> Unit,
    onDeleteBridge: (Long) -> Unit,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            AppTopBar("Connections", onBack = onBack, actions = {
                IconButton(onClick = onRefresh) { Icon(Icons.Rounded.Refresh, contentDescription = "Check again") }
            })
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()), Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val report = state.report ?: return@Column

                SectionTitle("Can control devices")
                StatusRow(
                    icon = Icons.Rounded.SettingsRemote,
                    title = "Phone IR blaster",
                    detail = if (report.hasIrBlaster) irDetail(report.irCarrierRanges) else "This phone has none. Use a Wi-Fi IR bridge instead.",
                    status = if (report.hasIrBlaster) Status.READY else Status.MISSING,
                )
                state.bridges.forEach { bridge -> BridgeRow(bridge, state.checks[bridge.id], onDeleteBridge) }
                OutlinedButton(onClick = { adding = true }, Modifier.fillMaxWidth()) { Text("Add a Wi-Fi IR bridge") }

                SectionTitle("Other hardware on this phone", Modifier.padding(top = 16.dp))
                Text(
                    "Android TVs are controlled over Wi-Fi and everything else by infrared. Bluetooth and NFC aren't used yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusRow(
                    Icons.Rounded.Wifi, "Wi-Fi",
                    if (report.onLocalNetwork) "Connected. Used for Android TVs and Wi-Fi IR bridges." else "Not connected. Needed for Android TVs and Wi-Fi IR bridges.",
                    if (report.onLocalNetwork) Status.READY else Status.OFF,
                )
                StatusRow(
                    Icons.Rounded.Bluetooth, "Bluetooth",
                    when {
                        report.hasBluetoothLe -> "Classic and Low Energy"
                        report.hasBluetooth -> "Classic only"
                        else -> "Not on this phone"
                    },
                    if (report.hasBluetooth) Status.UNUSED else Status.MISSING,
                )
                StatusRow(
                    Icons.Rounded.Nfc, "NFC",
                    if (report.hasNfc) "Tag reader found" else "Not on this phone",
                    if (report.hasNfc) Status.UNUSED else Status.MISSING,
                )
            }
        }
    }
    if (adding) {
        AddBridgeDialog(onDismiss = { adding = false }) { name, host ->
            adding = false
            onAddBridge(name, host)
        }
    }
}

private enum class Status(val label: String) { READY("Ready"), OFF("Off"), UNUSED("Not used yet"), MISSING("Not available"), FAILED("Problem") }

@Composable
private fun StatusRow(icon: ImageVector, title: String, detail: String, status: Status) {
    val colors = MaterialTheme.colorScheme
    InfoRow(
        title = title,
        subtitle = detail,
        icon = icon,
        iconContainer = if (status == Status.READY) colors.primaryContainer else colors.surfaceContainerHighest,
        iconContent = if (status == Status.READY) colors.onPrimaryContainer else colors.onSurfaceVariant,
        trailing = { StatusLabel(status) },
    )
}

@Composable
private fun StatusLabel(status: Status) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (status) {
        Status.READY -> colors.primaryContainer to colors.onPrimaryContainer
        Status.FAILED -> colors.errorContainer to colors.onErrorContainer
        else -> colors.surfaceContainerHigh to colors.onSurfaceVariant
    }
    Surface(shape = MaterialTheme.shapes.small, color = container, contentColor = content) {
        Text(status.label, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun BridgeRow(bridge: IrBridge, check: BridgeCheck?, onDelete: (Long) -> Unit) {
    InfoRow(
        title = bridge.name,
        subtitle = (check as? BridgeCheck.Failed)?.let { "${bridge.host}: ${it.reason}" } ?: "Wi-Fi IR bridge at ${bridge.host}",
        icon = Icons.Rounded.Router,
        trailing = {
            when (check) {
                BridgeCheck.Ok -> StatusLabel(Status.READY)
                is BridgeCheck.Failed -> StatusLabel(Status.FAILED)
                null -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
            IconButton(onClick = { onDelete(bridge.id) }) { Icon(Icons.Rounded.Delete, contentDescription = "Remove ${bridge.name}") }
        },
    )
}

@Composable
private fun AddBridgeDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("IR bridge") }
    var host by rememberSaveable { mutableStateOf("") }
    val valid = LanAddress.parse(host) != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a Wi-Fi IR bridge") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Works with IR transmitters running Tasmota's IR firmware (tasmota-ir) on your home network.")
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(
                    host, { host = it },
                    label = { Text("IP address") },
                    placeholder = { Text("192.168.1.50") },
                    singleLine = true,
                    isError = host.isNotEmpty() && !valid,
                    supportingText = { Text("Your router's device list shows it.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(name, host) }, enabled = valid && name.isNotBlank()) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun irDetail(ranges: List<IntRange>): String {
    if (ranges.isEmpty()) return "Found. The phone doesn't say which frequencies it supports."
    val text = ranges.map { if (it.first == it.last) kilohertz(it.first) else "${kilohertz(it.first)}–${kilohertz(it.last)}" }
    return "Supports ${text.distinct().joinToString(", ")} kHz"
}

private fun kilohertz(hertz: Int): String = (hertz / 1000.0).toString().removeSuffix(".0")
