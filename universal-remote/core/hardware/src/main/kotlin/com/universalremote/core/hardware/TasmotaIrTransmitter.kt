package com.universalremote.core.hardware

import com.universalremote.core.model.CommandError
import com.universalremote.core.model.CommandResult
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/**
 * An IR transmitter running Tasmota's IR firmware (tasmota-ir), reached over the local network with its documented
 * HTTP command interface: `IRsend <carrier Hz>,<mark>,<space>,…`
 */
class TasmotaIrTransmitter(private val address: LanAddress?) : IrTransmitter {
    override val isAvailable: Boolean get() = address != null

    override suspend fun transmit(carrierHz: Int, pattern: IntArray): CommandResult {
        // The trailing gap is only pacing, which the caller handles. Timings are 16-bit in the firmware.
        val timings = pattern.dropLast(1).joinToString(",") { it.coerceAtMost(0xFFFF).toString() }
        return when (val reply = command("IRsend%20$carrierHz,$timings")) {
            is Reply.Error -> CommandResult.Failed(CommandError.Unreachable(reply.message))
            is Reply.Ok -> {
                val accepted = Regex("\"IRSend\"\\s*:\\s*\"Done\"", RegexOption.IGNORE_CASE).containsMatchIn(reply.body)
                // "Done" means the LED fired, not that the appliance reacted.
                if (accepted) CommandResult.Sent else CommandResult.Failed(CommandError.Rejected(reply.body.take(120)))
            }
        }
    }

    /** Checks that a Tasmota device answers; returns null when it does, otherwise what went wrong. */
    suspend fun check(): String? = when (val reply = command("Status%200")) {
        is Reply.Error -> reply.message
        is Reply.Ok -> if ("Status" in reply.body) null else "The device answered, but it isn't running Tasmota"
    }

    private sealed interface Reply {
        class Ok(val body: String) : Reply
        class Error(val message: String) : Reply
    }

    private suspend fun command(encoded: String): Reply {
        val address = address ?: return Reply.Error("not a home network address")
        return runInterruptible(Dispatchers.IO) {
            val url = URL("http", address.ip, address.port, "/cm?cmnd=$encoded")
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.instanceFollowRedirects = false
                if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                    Reply.Ok(connection.inputStream.bufferedReader().use { it.readText() })
                } else {
                    Reply.Error("the device answered with error ${connection.responseCode}")
                }
            } catch (e: IOException) {
                Reply.Error("no answer from $address")
            } finally {
                connection.disconnect()
            }
        }
    }

    private companion object {
        const val TIMEOUT_MS = 3_000
    }
}
