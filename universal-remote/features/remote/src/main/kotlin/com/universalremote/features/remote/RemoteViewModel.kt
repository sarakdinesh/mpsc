package com.universalremote.features.remote

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.universalremote.core.database.SettingsRepository
import com.universalremote.core.database.user.Device
import com.universalremote.core.database.user.DeviceRepository
import com.universalremote.core.database.user.RemoteButton
import com.universalremote.core.hardware.ControllerFactory
import com.universalremote.core.model.CommandResult
import com.universalremote.core.model.ControllerState
import com.universalremote.core.model.DeviceController
import com.universalremote.core.model.VerificationStatus
import com.universalremote.protocols.ir.IrSignal
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface RemoteUiState {
    data object Loading : RemoteUiState

    /** The device was deleted. */
    data object Gone : RemoteUiState

    data class Ready(
        val device: Device,
        val layout: RemoteLayout,
        val canSend: Boolean,
        val askIfItWorks: Boolean,
        val error: String?,
        val vibrate: Boolean,
    ) : RemoteUiState
}

@HiltViewModel
class RemoteViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val devices: DeviceRepository,
    settings: SettingsRepository,
    controllers: ControllerFactory,
) : ViewModel() {
    val deviceId: Long = checkNotNull(savedState[DEVICE_ID])

    private val error = MutableStateFlow<String?>(null)
    private val pressed = MutableStateFlow(false)
    private val questionDismissed = MutableStateFlow(false)
    private var active: Job? = null

    private class Loaded(val device: Device, val layout: RemoteLayout, val controller: DeviceController<IrSignal>)

    private val loaded: StateFlow<Result<Loaded?>?> = devices.device(deviceId)
        .distinctUntilChanged()
        .map { device ->
            Result.success(
                device?.let {
                    Loaded(it, RemoteLayout(it.activeProfile?.buttons.orEmpty()), controllers.create(it.summary.connection, it.bridge))
                },
            )
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val state: StateFlow<RemoteUiState> = combine(
        loaded, error, settings.settings, pressed, questionDismissed,
    ) { result, error, settings, pressed, dismissed ->
        if (result == null) return@combine RemoteUiState.Loading
        val remote = result.getOrNull() ?: return@combine RemoteUiState.Gone
        RemoteUiState.Ready(
            device = remote.device,
            layout = remote.layout,
            canSend = remote.controller.state.value == ControllerState.READY,
            askIfItWorks = pressed && !dismissed && error == null &&
                remote.device.activeProfile?.status == VerificationStatus.UNTESTED,
            error = error,
            vibrate = settings.vibrate,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RemoteUiState.Loading)

    fun press(button: RemoteButton) = send { it.press(button.signal) }

    fun startHold(button: RemoteButton) = send { it.hold(button.signal) }

    fun stopHold() {
        active?.cancel()
    }

    private fun send(action: suspend (DeviceController<IrSignal>) -> CommandResult) {
        val controller = loaded.value?.getOrNull()?.controller ?: return
        val job = viewModelScope.launch {
            val result = action(controller)
            error.value = (result as? CommandResult.Failed)?.error?.message
            if (result !is CommandResult.Failed) recordUse()
        }
        active = job
    }

    private suspend fun recordUse() {
        if (!pressed.value) {
            pressed.value = true
            devices.markUsed(deviceId)
        }
    }

    /** The user's answer to "does this remote work?". */
    fun answerWorks(works: Boolean) {
        questionDismissed.value = true
        val profile = loaded.value?.getOrNull()?.device?.activeProfile ?: return
        if (works) viewModelScope.launch { devices.setUserVerified(profile.id, true) }
    }

    fun dismissError() {
        error.value = null
    }

    companion object {
        const val DEVICE_ID = "deviceId"
    }
}
