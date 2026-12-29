package com.universalremote.core.database

import com.universalremote.core.model.DeviceCommand
import com.universalremote.protocols.androidtv.TvCommand
import com.universalremote.protocols.ir.IrCode
import com.universalremote.protocols.ir.IrProtocol
import com.universalremote.protocols.ir.IrSignal
import com.universalremote.protocols.ir.RawIr

/**
 * How a button's command is stored. An IR signal is either the three protocol fields or carrier + timings, never both.
 * TV commands use [protocol] to say which kind they are.
 */
data class SignalColumns(
    val protocol: String?,
    val address: Int?,
    val command: Int?,
    val carrierHz: Int?,
    val timings: String?,
) {
    fun toCommand(): DeviceCommand = when (protocol) {
        TV_KEY -> TvCommand.Key(requireNotNull(command))
        TV_APP -> TvCommand.OpenApp(requireNotNull(timings))
        else -> toIrSignal()
    }

    fun toIrSignal(): IrSignal = if (protocol != null) {
        IrCode(IrProtocol.valueOf(protocol), requireNotNull(address), requireNotNull(command))
    } else {
        RawIr(requireNotNull(carrierHz), requireNotNull(timings).split(' ').map { it.toInt() })
    }

    companion object {
        private const val TV_KEY = "ANDROID_TV_KEY"
        private const val TV_APP = "ANDROID_TV_APP"

        fun of(command: DeviceCommand) = when (command) {
            is IrCode -> SignalColumns(command.protocol.name, command.address, command.command, null, null)
            is RawIr -> SignalColumns(null, null, null, command.carrierHz, command.timings.joinToString(" "))
            is TvCommand.Key -> SignalColumns(TV_KEY, null, command.code, null, null)
            is TvCommand.OpenApp -> SignalColumns(TV_APP, null, null, null, command.link)
            else -> throw IllegalArgumentException("Can't store $command")
        }
    }
}
