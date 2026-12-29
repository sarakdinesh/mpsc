package com.universalremote.protocols.ir

import com.universalremote.core.model.DeviceCommand

/** A button's infrared code, either as protocol fields or as raw timings when no known protocol describes it. */
sealed interface IrSignal : DeviceCommand {
    val carrierHz: Int
}

/** A code in one of the supported protocols. Field layouts are documented on [IrProtocol]. */
data class IrCode(val protocol: IrProtocol, val address: Int, val command: Int) : IrSignal {
    init {
        require(address in 0..protocol.maxAddress) { "${protocol.name}: address $address out of range" }
        require(command in 0..protocol.maxCommand) { "${protocol.name}: command $command out of range" }
    }

    override val carrierHz: Int get() = protocol.carrierHz
}

/** Alternating mark/space durations in microseconds, starting with a mark. */
data class RawIr(override val carrierHz: Int, val timings: List<Int>) : IrSignal {
    init {
        require(carrierHz in CARRIER_RANGE) { "Carrier $carrierHz Hz is not plausible for consumer IR" }
        require(timings.size >= 2) { "A raw signal needs at least one mark and one space" }
        require(timings.all { it > 0 }) { "Raw timings must be positive" }
    }

    companion object {
        val CARRIER_RANGE = 20_000..60_000
    }
}

/**
 * Ready-to-send timings. Both arrays alternate mark/space, have even length and end in the gap that separates this
 * transmission from the next, so they can be sent back to back.
 *
 * @property first what a single button press sends
 * @property repeat what is sent, over and over, while the button stays down
 */
class IrTransmission(val carrierHz: Int, val first: IntArray, val repeat: IntArray) {
    init {
        require(first.size % 2 == 0 && repeat.size % 2 == 0) { "Transmissions must end in a space" }
    }
}
