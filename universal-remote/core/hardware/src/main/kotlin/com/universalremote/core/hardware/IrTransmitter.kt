package com.universalremote.core.hardware

import com.universalremote.core.model.CommandResult

/** Something that can flash an IR LED: the phone itself or an external accessory. */
interface IrTransmitter {
    /** False when the hardware is absent. */
    val isAvailable: Boolean

    /**
     * Sends [pattern] (alternating mark/space, µs) once. Returns when the hardware has accepted it, which on some
     * phones is before the signal has finished; callers must allow for the pattern's duration themselves.
     */
    suspend fun transmit(carrierHz: Int, pattern: IntArray): CommandResult
}
