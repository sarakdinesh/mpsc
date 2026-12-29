package com.universalremote.core.database

import com.universalremote.protocols.ir.IrCode
import com.universalremote.protocols.ir.IrProtocol
import com.universalremote.protocols.ir.IrSignal
import com.universalremote.protocols.ir.RawIr

/** How an [IrSignal] is stored: either the three protocol fields or carrier + timings, never both. */
data class SignalColumns(
    val protocol: String?,
    val address: Int?,
    val command: Int?,
    val carrierHz: Int?,
    val timings: String?,
) {
    fun toSignal(): IrSignal = if (protocol != null) {
        IrCode(IrProtocol.valueOf(protocol), requireNotNull(address), requireNotNull(command))
    } else {
        RawIr(requireNotNull(carrierHz), requireNotNull(timings).split(' ').map { it.toInt() })
    }

    companion object {
        fun of(signal: IrSignal) = when (signal) {
            is IrCode -> SignalColumns(signal.protocol.name, signal.address, signal.command, null, null)
            is RawIr -> SignalColumns(null, null, null, signal.carrierHz, signal.timings.joinToString(" "))
        }
    }
}
