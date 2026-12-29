package com.universalremote.protocols.androidtv

import java.io.IOException
import java.net.InetSocketAddress
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.SocketFactory
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

internal const val CONNECT_TIMEOUT_MS = 4_000

/** Opens an encrypted connection that identifies this phone with [identity]. */
internal fun connectTls(
    host: String,
    port: Int,
    identity: TvIdentity,
    readTimeoutMs: Int,
    sockets: SocketFactory,
): SSLSocket {
    val plain = sockets.createSocket()
    try {
        plain.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
        plain.tcpNoDelay = true
        plain.soTimeout = readTimeoutMs
        val socket = sslContext(identity).socketFactory.createSocket(plain, host, port, true) as SSLSocket
        socket.startHandshake()
        return socket
    } catch (e: SSLException) {
        plain.close()
        throw TvException.NotPaired(e)
    } catch (e: IOException) {
        plain.close()
        throw TvException.Unreachable(e)
    }
}

private fun sslContext(identity: TvIdentity): SSLContext {
    val password = CharArray(0)
    val keys = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
        load(null, null)
        setKeyEntry("remote", identity.privateKey, password, arrayOf(identity.certificate))
    }
    val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keys, password) }
    return SSLContext.getInstance("TLS").apply { init(keyManagers.keyManagers, arrayOf(AcceptSelfSigned), SecureRandom()) }
}

/**
 * TVs use self-signed certificates, so there is no authority to check. Pairing proves the certificate instead: the code
 * on the TV's screen is derived from it. Later connections compare the certificate's [fingerprint].
 */
private object AcceptSelfSigned : X509TrustManager {
    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

/** Closing a TLS socket may write a goodbye message, which Android forbids on the main thread. */
internal fun SSLSocket.closeInBackground() {
    thread(name = "tv-close") { runCatching { close() } }
}

internal val SSLSocket.serverCertificate: X509Certificate get() = session.peerCertificates.first() as X509Certificate

internal fun X509Certificate.fingerprint(): String =
    MessageDigest.getInstance("SHA-256").digest(encoded).joinToString("") { "%02x".format(it) }
