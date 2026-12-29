package com.universalremote.features.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.universalremote.core.database.user.DeviceRepository
import com.universalremote.core.database.user.IrBridge
import com.universalremote.core.hardware.HardwareInspector
import com.universalremote.core.hardware.HardwareReport
import com.universalremote.core.hardware.LanAddress
import com.universalremote.core.hardware.TasmotaIrTransmitter
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface BridgeCheck {
    data object Ok : BridgeCheck
    data class Failed(val reason: String) : BridgeCheck
}

data class ConnectionsState(
    val report: HardwareReport? = null,
    val bridges: List<IrBridge> = emptyList(),
    /** Result per bridge id; missing while the check is running. */
    val checks: Map<Long, BridgeCheck> = emptyMap(),
)

@HiltViewModel
class ConnectionsViewModel @Inject constructor(
    private val devices: DeviceRepository,
    private val inspector: HardwareInspector,
) : ViewModel() {
    private val report = MutableStateFlow<HardwareReport?>(null)
    private val checks = MutableStateFlow<Map<Long, BridgeCheck>>(emptyMap())

    val state = combine(report, devices.bridges, checks, ::ConnectionsState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConnectionsState())

    fun refresh() {
        report.value = inspector.inspect()
        checks.value = emptyMap()
        viewModelScope.launch { devices.bridges.first().forEach { launch { check(it.id, it.host) } } }
    }

    fun addBridge(name: String, host: String) {
        viewModelScope.launch { check(devices.addBridge(name, host), host) }
    }

    fun deleteBridge(id: Long) {
        viewModelScope.launch { devices.deleteBridge(id) }
    }

    private suspend fun check(id: Long, host: String) {
        val problem = TasmotaIrTransmitter(LanAddress.parse(host)).check()
        checks.update { it + (id to if (problem == null) BridgeCheck.Ok else BridgeCheck.Failed(problem)) }
    }
}
