package com.universalremote.protocols.androidtv

import java.io.Closeable
import java.io.IOException
import javax.net.SocketFactory
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What a TV says about itself. */
data class TvInfo(val vendor: String, val model: String)

/**
 * An open remote control session with a paired Android TV or Google TV.
 *
 * The TV speaks first: it announces its features, activates the session and reports whether it's on. After that it pings
 * every few seconds and drops phones that don't answer.
 */
class AndroidTvConnection private constructor(private val socket: SSLSocket) : Closeable {
    /** Identifies this TV on later connections. */
    val fingerprint: String = socket.serverCertificate.fingerprint()

    @Volatile
    var info = TvInfo("", "")
        private set

    @Volatile
    var isOpen = true
        private set

    private val ready = CompletableDeferred<Unit>()
    private var heardFromTv = false
    private var features = OUR_FEATURES

    /** TVs don't acknowledge commands. A normal return means the command was handed to an open connection. */
    suspend fun send(command: TvCommand) = withContext(Dispatchers.IO) {
        write {
            when (command) {
                is TvCommand.Key -> message(KEY_INJECT) {
                    int(1, command.code)
                    int(2, DIRECTION_SHORT)
                }
                is TvCommand.OpenApp -> message(APP_LINK) { string(1, command.link) }
            }
        }
    }

    private fun write(build: ProtoWriter.() -> Unit) {
        val message = framed(proto(build))
        try {
            synchronized(socket) {
                socket.outputStream.write(message)
                socket.outputStream.flush()
            }
        } catch (e: IOException) {
            close()
            throw TvException.Unreachable(e)
        }
    }

    private fun readUntilClosed() {
        val problem = try {
            while (true) {
                val message = socket.inputStream.readFramed() ?: break
                heardFromTv = true
                handle(message)
            }
            null
        } catch (e: IOException) {
            e
        }
        close()
        // A TV that doesn't know this phone completes the handshake and then hangs up without a word.
        val rejected = !heardFromTv && (problem == null || problem is SSLException)
        ready.completeExceptionally(if (rejected) TvException.NotPaired(problem) else TvException.Unreachable(problem))
    }

    private fun handle(message: ProtoMessage) {
        when {
            message.has(CONFIGURE) -> {
                val offer = message.message(CONFIGURE)
                val device = offer.message(2)
                info = TvInfo(vendor = device.string(2), model = device.string(1))
                features = offer.int(1) and OUR_FEATURES
                write {
                    message(CONFIGURE) {
                        int(1, features)
                        message(2) {
                            int(3, 1)
                            string(4, "1")
                            string(5, "atvremote")
                            string(6, "1.0.0")
                        }
                    }
                }
            }
            message.has(SET_ACTIVE) -> write { message(SET_ACTIVE) { int(1, features) } }
            message.has(PING_REQUEST) -> {
                val id = message.message(PING_REQUEST).int(1)
                write { message(PING_RESPONSE) { int(1, id) } }
            }
            message.has(START) -> ready.complete(Unit)
        }
    }

    override fun close() {
        isOpen = false
        socket.closeInBackground()
    }

    companion object {
        const val PORT = 6466
        private const val READY_TIMEOUT_MS = 8_000L

        /** TVs ping every five seconds, so a longer silence means the connection is dead. */
        private const val SILENCE_TIMEOUT_MS = 16_000

        /** Ping, keys, power, volume and app links. Text input is left out: it makes some TVs show a keyboard notice. */
        private const val OUR_FEATURES = 1 or 2 or 32 or 64 or 512

        private const val CONFIGURE = 1
        private const val SET_ACTIVE = 2
        private const val PING_REQUEST = 8
        private const val PING_RESPONSE = 9
        private const val KEY_INJECT = 10
        private const val START = 40
        private const val APP_LINK = 90
        private const val DIRECTION_SHORT = 3

        /**
         * Connects and waits until the TV accepts commands.
         *
         * @param expectedFingerprint the paired TV's fingerprint, or null right after pairing
         */
        suspend fun open(
            host: String,
            identity: TvIdentity,
            expectedFingerprint: String?,
            port: Int = PORT,
            sockets: SocketFactory = SocketFactory.getDefault(),
        ): AndroidTvConnection {
            val connection = withContext(Dispatchers.IO) {
                AndroidTvConnection(connectTls(host, port, identity, SILENCE_TIMEOUT_MS, sockets))
            }
            try {
                if (expectedFingerprint != null && connection.fingerprint != expectedFingerprint) throw TvException.IdentityChanged()
                thread(name = "tv-reader", isDaemon = true) { connection.readUntilClosed() }
                withTimeoutOrNull(READY_TIMEOUT_MS) { connection.ready.await() } ?: throw TvException.Unreachable()
                return connection
            } catch (e: Throwable) {
                connection.close()
                throw e
            }
        }
    }
}
