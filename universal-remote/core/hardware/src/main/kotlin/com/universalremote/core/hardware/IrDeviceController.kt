package com.universalremote.core.hardware

import com.universalremote.core.database.user.IrBridge
import com.universalremote.core.model.CommandResult
import com.universalremote.core.model.ConnectionType
import com.universalremote.core.model.ControllerState
import com.universalremote.core.model.DeviceController
import com.universalremote.protocols.ir.IrEncoder
import com.universalremote.protocols.ir.IrSignal
import javax.inject.Inject
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Sends IR presses in order, paced so that one signal has left the LED before the next begins. */
class IrDeviceController(
    private val transmitter: IrTransmitter,
    private val nanoTime: () -> Long = System::nanoTime,
) : DeviceController<IrSignal> {
    override val state: StateFlow<ControllerState> = MutableStateFlow(
        if (transmitter.isAvailable) ControllerState.READY else ControllerState.UNAVAILABLE,
    )
    override val confirmsCommands = false

    private val mutex = Mutex()
    private var toggle = false

    override suspend fun press(command: IrSignal): CommandResult = mutex.withLock { sendFirst(command) }

    override suspend fun hold(command: IrSignal): CommandResult = mutex.withLock {
        // The same toggle bit is used for the whole hold; that is how a receiver knows the key is still down.
        val result = sendFirst(command)
        if (result is CommandResult.Failed) return@withLock result
        val transmission = IrEncoder.encode(command, toggle)
        while (currentCoroutineContext().isActive) {
            val repeated = send(transmission.carrierHz, transmission.repeat)
            if (repeated is CommandResult.Failed) return@withLock repeated
        }
        result
    }

    private suspend fun sendFirst(command: IrSignal): CommandResult {
        toggle = !toggle
        val transmission = IrEncoder.encode(command, toggle)
        return send(transmission.carrierHz, transmission.first)
    }

    private suspend fun send(carrierHz: Int, pattern: IntArray): CommandResult {
        val start = nanoTime()
        val result = transmitter.transmit(carrierHz, pattern)
        if (result !is CommandResult.Failed) {
            // Most phones block until the pattern is out, some return at once. Wait out whatever is left.
            val remainingMs = pattern.sumOf { it.toLong() } / 1000 - (nanoTime() - start) / 1_000_000
            if (remainingMs > 0) delay(remainingMs)
        }
        return result
    }
}

/** Creates the controller for a device's chosen connection. */
class ControllerFactory @Inject constructor(private val builtIn: BuiltInIrTransmitter) {
    fun create(connection: ConnectionType, bridge: IrBridge?): DeviceController<IrSignal> =
        IrDeviceController(
            when (connection) {
                ConnectionType.BUILT_IN_IR -> builtIn
                ConnectionType.TASMOTA_IR_BRIDGE -> TasmotaIrTransmitter(bridge?.host?.let(LanAddress::parse))
            },
        )
}
