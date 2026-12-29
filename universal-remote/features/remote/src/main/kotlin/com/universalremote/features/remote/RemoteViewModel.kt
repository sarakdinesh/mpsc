package com.universalremote.features.remote

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.universalremote.core.database.SettingsRepository
import com.universalremote.core.database.user.Device
import com.universalremote.core.database.user.DeviceRepository
import com.universalremote.core.database.user.RemoteButton
import com.universalremote.core.hardware.ControllerFactory
import com.universalremote.core.model.CommandError
import com.universalremote.core.model.CommandResult
import com.universalremote.core.model.ControllerState
import com.universalremote.core.model.DeviceController
import com.universalremote.core.model.VerificationStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface RemoteUiState {
    data object Loading : RemoteUiState

    /** The device was deleted. */
    data object Gone : RemoteUiState

    data class Ready(
        val device: Device,
        val layout: RemoteLayout,
        val connection: ControllerState,
        val askIfItWorks: Boolean,
        val error: CommandError?,
        val vibrate: Boolean,
    ) : RemoteUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RemoteViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val devices: DeviceRepository,
    settings: SettingsRepository,
    controllers: ControllerFactory,
) : ViewModel() {
    val deviceId: Long = checkNotNull(savedState[DEVICE_ID])

    private data class Session(
        val error: CommandError? = null,
        val pressed: Boolean = false,
        val questionDismissed: Boolean = false,
    )

    private val session = MutableStateFlow(Session())
    private var active: Job? = null
    private var visible = false

    private class Loaded(val device: Device, val layout: RemoteLayout, val controller: DeviceController)

    private val loaded: StateFlow<Result<Loaded?>?> = devices.device(deviceId)
        .distinctUntilChanged()
        .runningFold<Device?, Result<Loaded?>?>(null) { previous, device ->
            val last = previous?.getOrNull()
            Result.success(
                device?.let {
                    // Changes such as "last used" must not cut an open connection.
                    val same = last != null && last.device.summary.connection == it.summary.connection &&
                        last.device.bridge == it.bridge && last.device.tv?.fingerprint == it.tv?.fingerprint
                    val controller = if (same) {
                        last.controller
                    } else {
                        last?.controller?.disconnect()
                        controllers.create(it.summary.connection, it.bridge, it.tv).also { new -> if (visible) connect(new) }
                    }
                    Loaded(it, RemoteLayout(it.activeProfile?.buttons.orEmpty()), controller)
                },
            )
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val connection = loaded.flatMapLatest { it?.getOrNull()?.controller?.state ?: flowOf(ControllerState.CONNECTING) }

    val state: StateFlow<RemoteUiState> = combine(
        loaded, connection, settings.settings, session,
    ) { result, connection, settings, session ->
        if (result == null) return@combine RemoteUiState.Loading
        val remote = result.getOrNull() ?: return@combine RemoteUiState.Gone
        RemoteUiState.Ready(
            device = remote.device,
            layout = remote.layout,
            connection = connection,
            askIfItWorks = session.pressed && !session.questionDismissed && session.error == null &&
                remote.device.activeProfile?.status == VerificationStatus.UNTESTED,
            error = session.error,
            vibrate = settings.vibrate,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RemoteUiState.Loading)

    /** The remote came into view. Connecting now makes the first press fast. */
    fun onVisible() {
        visible = true
        loaded.value?.getOrNull()?.controller?.let(::connect)
    }

    /** Leaves the TV alone while nobody is looking at the remote. */
    fun onHidden() {
        visible = false
        loaded.value?.getOrNull()?.controller?.disconnect()
    }

    fun retry() {
        loaded.value?.getOrNull()?.controller?.let(::connect)
    }

    private fun connect(controller: DeviceController) {
        viewModelScope.launch {
            val problem = controller.connect()
            session.update { it.copy(error = problem) }
        }
    }

    fun press(button: RemoteButton) = send { it.press(button.command) }

    fun startHold(button: RemoteButton) = send { it.hold(button.command) }

    fun stopHold() {
        active?.cancel()
    }

    private fun send(action: suspend (DeviceController) -> CommandResult) {
        val controller = loaded.value?.getOrNull()?.controller ?: return
        val job = viewModelScope.launch {
            val result = action(controller)
            session.update { it.copy(error = (result as? CommandResult.Failed)?.error) }
            if (result !is CommandResult.Failed) recordUse()
        }
        active = job
    }

    private suspend fun recordUse() {
        if (!session.value.pressed) {
            session.update { it.copy(pressed = true) }
            devices.markUsed(deviceId)
        }
    }

    /** The user's answer to "does this remote work?". */
    fun answerWorks(works: Boolean) {
        session.update { it.copy(questionDismissed = true) }
        val profile = loaded.value?.getOrNull()?.device?.activeProfile ?: return
        if (works) viewModelScope.launch { devices.setUserVerified(profile.id, true) }
    }

    fun dismissError() = session.update { it.copy(error = null) }

    override fun onCleared() = onHidden()

    companion object {
        const val DEVICE_ID = "deviceId"
    }
}
