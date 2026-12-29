package com.universalremote.features.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.universalremote.core.database.user.Device
import com.universalremote.core.database.user.DeviceRepository
import com.universalremote.core.database.user.RemoteProfile
import com.universalremote.core.hardware.BuiltInIrTransmitter
import com.universalremote.core.model.ConnectionType
import com.universalremote.core.model.VerificationStatus
import com.universalremote.core.ui.AppTopBar
import com.universalremote.core.ui.InfoRow
import com.universalremote.core.ui.SectionTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EditDeviceState(val device: Device, val transmitters: List<Transmitter>)

@HiltViewModel
class EditDeviceViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val devices: DeviceRepository,
    builtIn: BuiltInIrTransmitter,
) : ViewModel() {
    private val deviceId: Long = checkNotNull(savedState[SetupViewModel.DEVICE_ID])

    val state = combine(devices.device(deviceId), devices.bridges) { device, bridges ->
        device?.let {
            EditDeviceState(
                device = it,
                transmitters = buildList {
                    if (builtIn.isAvailable) add(Transmitter(ConnectionType.BUILT_IN_IR, null))
                    addAll(bridges.map { bridge -> Transmitter(ConnectionType.TASMOTA_IR_BRIDGE, bridge) })
                },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun saveDetails(name: String, room: String) {
        if (name.isBlank()) return
        // Called while the screen closes, so it must outlive the ViewModel's scope.
        viewModelScope.launch(NonCancellable) { devices.updateDetails(deviceId, name, room) }
    }

    fun setTransmitter(t: Transmitter) = act { devices.updateConnection(deviceId, t.connection, t.bridge?.id) }

    fun activate(profile: RemoteProfile) = act { devices.activateProfile(deviceId, profile.id) }

    fun deleteProfile(profile: RemoteProfile) = act { devices.deleteInactiveProfile(profile.id) }

    fun setVerified(profile: RemoteProfile, verified: Boolean) = act { devices.setUserVerified(profile.id, verified) }

    fun setFavorite(buttonId: Long, favorite: Boolean) = act { devices.setFavorite(buttonId, favorite) }

    fun duplicate(onDone: () -> Unit) = act {
        devices.duplicate(deviceId, "${state.value?.device?.summary?.name.orEmpty()} copy")
        onDone()
    }

    fun delete(onDone: () -> Unit) = act {
        devices.delete(deviceId)
        onDone()
    }

    private fun act(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}

@Composable
fun EditDeviceRoute(
    onBack: () -> Unit,
    onFindCodes: () -> Unit,
    onLeftDevice: () -> Unit,
    viewModel: EditDeviceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val current = state ?: return
    EditDeviceScreen(
        state = current,
        onBack = onBack,
        onSaveDetails = viewModel::saveDetails,
        onTransmitter = viewModel::setTransmitter,
        onActivate = viewModel::activate,
        onDeleteProfile = viewModel::deleteProfile,
        onVerified = viewModel::setVerified,
        onFavorite = viewModel::setFavorite,
        onFindCodes = onFindCodes,
        onDuplicate = { viewModel.duplicate(onLeftDevice) },
        onDelete = { viewModel.delete(onLeftDevice) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditDeviceScreen(
    state: EditDeviceState,
    onBack: () -> Unit,
    onSaveDetails: (String, String) -> Unit,
    onTransmitter: (Transmitter) -> Unit,
    onActivate: (RemoteProfile) -> Unit,
    onDeleteProfile: (RemoteProfile) -> Unit,
    onVerified: (RemoteProfile, Boolean) -> Unit,
    onFavorite: (Long, Boolean) -> Unit,
    onFindCodes: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val device = state.device
    var name by rememberSaveable { mutableStateOf(device.summary.name) }
    var room by rememberSaveable { mutableStateOf(device.summary.room) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Edits are kept however the screen is left, so there is no separate save button to miss.
    val save by rememberUpdatedState {
        if (name.trim() != device.summary.name || room.trim() != device.summary.room) onSaveDetails(name, room)
    }
    DisposableEffect(Unit) { onDispose { save() } }

    Scaffold(topBar = { AppTopBar("Edit remote", onBack = onBack) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()), Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, isError = name.isBlank())
                OutlinedTextField(room, { room = it }, Modifier.fillMaxWidth(), label = { Text("Room") }, singleLine = true)

                SectionTitle("Sends through", Modifier.padding(top = 12.dp))
                val tv = device.tv
                if (tv != null) {
                    InfoRow(title = "Wi-Fi", subtitle = "Android TV at ${tv.host}", icon = Icons.Rounded.Wifi)
                    OutlinedButton(onClick = onFindCodes, Modifier.fillMaxWidth()) { Text("Pair again") }
                } else {
                    CodesAndTransmitters(state, onTransmitter, onActivate, onDeleteProfile, onVerified, onFindCodes)
                }

                val buttons = device.activeProfile?.buttons.orEmpty()
                if (buttons.isNotEmpty()) {
                    SectionTitle("Favorite buttons", Modifier.padding(top = 12.dp))
                    Text(
                        "Favorites appear at the top of the remote.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        buttons.forEach { button ->
                            FilterChip(
                                selected = button.favorite,
                                onClick = { onFavorite(button.id, !button.favorite) },
                                label = { Text(button.label) },
                                leadingIcon = if (button.favorite) {
                                    { Icon(Icons.Rounded.Star, contentDescription = null, Modifier.size(18.dp)) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }

                OutlinedButton(onClick = onDuplicate, Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Duplicate remote") }
                TextButton(
                    onClick = { confirmDelete = true },
                    Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete remote") }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${device.summary.name}?") },
            text = { Text("Its codes and favorites are removed from this phone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** The choices that only infrared remotes have. */
@Composable
private fun ColumnScope.CodesAndTransmitters(
    state: EditDeviceState,
    onTransmitter: (Transmitter) -> Unit,
    onActivate: (RemoteProfile) -> Unit,
    onDeleteProfile: (RemoteProfile) -> Unit,
    onVerified: (RemoteProfile, Boolean) -> Unit,
    onFindCodes: () -> Unit,
) {
    val device = state.device
    state.transmitters.forEach { t ->
        InfoRow(
            title = t.name,
            icon = if (t.bridge == null) Icons.Rounded.SettingsRemote else Icons.Rounded.Router,
            onClick = { onTransmitter(t) },
            trailing = {
                RadioButton(
                    selected = t.connection == device.summary.connection && t.bridge?.id == device.bridge?.id,
                    onClick = null,
                )
            },
        )
    }
    if (state.transmitters.isEmpty()) Text("No transmitter is available. Add one under Connections.")

    SectionTitle("Code sets", Modifier.padding(top = 12.dp))
    device.profiles.forEach { profile ->
        InfoRow(
            title = profile.name,
            subtitle = "${count(profile.buttons.size, "button")} · ${profile.status.displayName} · ${profile.origin}",
            onClick = { onActivate(profile) },
            trailing = {
                if (!profile.active) {
                    IconButton(onClick = { onDeleteProfile(profile) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete ${profile.name}")
                    }
                }
                RadioButton(selected = profile.active, onClick = null)
            },
        )
    }
    device.activeProfile?.let { profile ->
        val verified = profile.status == VerificationStatus.USER_VERIFIED
        TextButton(onClick = { onVerified(profile, !verified) }) {
            Text(if (verified) "Mark as untested" else "I checked these codes and they work")
        }
    }
    OutlinedButton(onClick = onFindCodes, Modifier.fillMaxWidth()) { Text("Find other codes") }
}
