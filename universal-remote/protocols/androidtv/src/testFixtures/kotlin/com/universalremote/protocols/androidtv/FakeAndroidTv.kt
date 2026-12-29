package com.universalremote.protocols.androidtv

import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.LinkedBlockingQueue
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

/** A TV that pairs with one phone and records the commands it receives. */
class FakeAndroidTv(private val identity: TvIdentity = TvIdentity.create()) : Closeable {
    private val context = SSLContext.getInstance("TLS").apply {
        val keys = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setKeyEntry("tv", identity.privateKey, CharArray(0), arrayOf(identity.certificate))
        }
        val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keys, CharArray(0)) }
        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
        }
        init(managers.keyManagers, arrayOf(trustAll), SecureRandom())
    }
    private val acceptors = mutableListOf<Thread>()
    private val pairing = listen(::pair)
    private val remote = listen(::control)
    val pairingPort get() = pairing.localPort
    val remotePort get() = remote.localPort
    val fingerprint: String = identity.certificate.fingerprint()

    val shownCodes = LinkedBlockingQueue<String>()
    val received = LinkedBlockingQueue<TvCommand>()
    val pongs = LinkedBlockingQueue<Int>()

    @Volatile
    var pairedPhone: X509Certificate? = null

    private fun listen(serve: (SSLSocket) -> Unit): SSLServerSocket {
        val server = context.serverSocketFactory.createServerSocket(0, 5, InetAddress.getLoopbackAddress()) as SSLServerSocket
        server.needClientAuth = true
        acceptors += thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = try { server.accept() as SSLSocket } catch (_: IOException) { return@thread }
                thread(isDaemon = true) { socket.use { runCatching { serve(it) } } }
            }
        }
        return server
    }

    private fun SSLSocket.send(build: ProtoWriter.() -> Unit) = outputStream.write(framed(proto(build)))

    private fun pair(socket: SSLSocket) {
        val phone = socket.serverCertificate // the peer, which here is the phone
        fun reply(field: Int) = socket.send { int(1, 2); int(2, 200); message(field) {} }
        while (true) {
            val message = socket.inputStream.readFramed() ?: return
            when {
                message.has(10) -> reply(11)
                message.has(20) -> reply(20)
                message.has(30) -> {
                    reply(31)
                    shownCodes += (0..255).map { "%02x1a2b".format(it) }
                        .first { AndroidTvPairing.secretFor(it, phone, identity.certificate) != null }.uppercase()
                }
                message.has(40) -> {
                    val expected = AndroidTvPairing.secretFor(lastCode(), phone, identity.certificate)
                    if (message.message(40).bytes(1).contentEquals(expected)) {
                        pairedPhone = phone
                        reply(41)
                    } else {
                        socket.send { int(1, 2); int(2, 402) }
                    }
                }
            }
        }
    }

    private var code = ""
    private fun lastCode() = code
    fun readCode(): String = shownCodes.take().also { code = it }

    private fun control(socket: SSLSocket) {
        if (socket.serverCertificate != pairedPhone) return
        socket.send { message(1) { int(1, 639); message(2) { string(1, "Fake 43"); string(2, "Thomson") } } }
        while (true) {
            val message = socket.inputStream.readFramed() ?: return
            when {
                message.has(1) -> socket.send { message(2) {} }
                message.has(2) -> {
                    socket.send { message(40) { int(1, 1) } }
                    socket.send { message(8) { int(1, 77) } }
                }
                message.has(9) -> pongs += message.message(9).int(1)
                message.has(10) -> {
                    check(message.message(10).int(2) == 3)
                    received += TvCommand.Key(message.message(10).int(1))
                }
                message.has(90) -> received += TvCommand.OpenApp(message.message(90).string(1))
            }
        }
    }

    override fun close() {
        pairing.close()
        remote.close()
        // The system keeps accepting connections until the blocked accept() calls have returned.
        acceptors.forEach { it.join(5_000) }
    }
}
