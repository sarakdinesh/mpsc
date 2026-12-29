package com.universalremote.core.model

import kotlinx.coroutines.flow.StateFlow

/** What is known after a command was sent. One-way links can only ever report [Sent]. */
sealed interface CommandResult {
    /** The signal left the transmitter. The appliance gives no confirmation. */
    data object Sent : CommandResult

    /** The appliance itself acknowledged the command. Only two-way protocols may return this. */
    data object Confirmed : CommandResult

    data class Failed(val error: CommandError) : CommandResult
}

sealed interface CommandError {
    val message: String

    data object NoTransmitter : CommandError {
        override val message = "This phone has no IR blaster. Connect a Wi-Fi IR bridge in Settings."
    }

    data class UnsupportedFrequency(val hertz: Int) : CommandError {
        override val message = "This transmitter can't send at ${hertz / 1000.0} kHz, which this button needs."
    }

    data class SignalTooLong(val micros: Long) : CommandError {
        override val message = "This signal is too long for Android's IR transmitter."
    }

    data class Unreachable(val detail: String) : CommandError {
        override val message = "Couldn't reach the IR bridge: $detail"
    }

    /** @property needsPairing true when only pairing again can solve it */
    data class Tv(override val message: String, val needsPairing: Boolean) : CommandError

    data class Rejected(val detail: String) : CommandError {
        override val message = "The transmitter rejected the command: $detail"
    }
}

enum class ControllerState { READY, CONNECTING, UNAVAILABLE }

/**
 * Common surface between the remote UI and every connection technology. The UI never knows whether a button is
 * infrared, network or Bluetooth; it only asks which commands exist and presses them.
 */
interface DeviceController {
    val state: StateFlow<ControllerState>

    /** True when the appliance can acknowledge commands. Infrared is always false. */
    val confirmsCommands: Boolean

    /** Sends one press. */
    suspend fun press(command: DeviceCommand): CommandResult

    /** Sends [command] repeatedly, the way a held-down button does, until the calling coroutine is cancelled. */
    suspend fun hold(command: DeviceCommand): CommandResult

    /** Prepares a connection so the first press is fast. Returns the problem if there is one. */
    suspend fun connect(): CommandError? = null

    /** Ends any open connection. The controller stays usable: the next press connects again. */
    fun disconnect() = Unit
}
