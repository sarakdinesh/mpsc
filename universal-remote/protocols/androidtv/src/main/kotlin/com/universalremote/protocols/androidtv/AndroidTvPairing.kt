package com.universalremote.protocols.androidtv

import java.io.Closeable
import java.io.IOException
import java.math.BigInteger
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import javax.net.SocketFactory
import javax.net.ssl.SSLSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pairing with an Android TV or Google TV. [start] makes the TV show a six-character code, and [finish] sends back proof
 * that the user read it.
 */
class AndroidTvPairing private constructor(private val socket: SSLSocket, private val identity: TvIdentity) : Closeable {
    /** Throws [TvException.WrongCode] without contacting the TV if [code] can't be right, so the user can correct it. */
    suspend fun finish(code: String) = withContext(Dispatchers.IO) {
        val secret = secretFor(code, identity.certificate, socket.serverCertificate) ?: throw TvException.WrongCode()
        exchange(SECRET_ACK) { message(SECRET) { bytes(1, secret) } }
        close()
    }

    /** Sends a message and waits for the TV's answer, which must contain [expectedReply]. */
    private fun exchange(expectedReply: Int, build: ProtoWriter.() -> Unit) {
        try {
            socket.outputStream.write(
                framed(
                    proto {
                        int(PROTOCOL_VERSION, 2)
                        int(STATUS, STATUS_OK)
                        build()
                    },
                ),
            )
            socket.outputStream.flush()
            val reply = socket.inputStream.readFramed()
            if (reply == null || reply.int(STATUS) != STATUS_OK || !reply.has(expectedReply)) throw TvException.PairingFailed()
        } catch (e: IOException) {
            close()
            throw e as? TvException ?: TvException.PairingFailed(e)
        }
    }

    override fun close() = socket.closeInBackground()

    companion object {
        const val PORT = 6467
        const val CODE_LENGTH = 6
        private const val REPLY_TIMEOUT_MS = 10_000

        private const val PROTOCOL_VERSION = 1
        private const val STATUS = 2
        private const val STATUS_OK = 200
        private const val PAIRING_REQUEST = 10
        private const val PAIRING_REQUEST_ACK = 11
        private const val OPTIONS = 20
        private const val CONFIGURATION = 30
        private const val CONFIGURATION_ACK = 31
        private const val SECRET = 40
        private const val SECRET_ACK = 41
        private const val HEXADECIMAL = 3
        private const val ROLE_INPUT = 1

        /** @param phoneName shown on the TV while pairing */
        suspend fun start(
            host: String,
            identity: TvIdentity,
            phoneName: String,
            port: Int = PORT,
            sockets: SocketFactory = SocketFactory.getDefault(),
        ): AndroidTvPairing =
            withContext(Dispatchers.IO) {
                val socket = try {
                    connectTls(host, port, identity, REPLY_TIMEOUT_MS, sockets)
                } catch (e: TvException.NotPaired) {
                    throw TvException.PairingFailed(e)
                }
                AndroidTvPairing(socket, identity).apply {
                    val encoding: ProtoWriter.() -> Unit = {
                        int(1, HEXADECIMAL)
                        int(2, CODE_LENGTH)
                    }
                    exchange(PAIRING_REQUEST_ACK) {
                        message(PAIRING_REQUEST) {
                            string(1, "atvremote")
                            string(2, phoneName)
                        }
                    }
                    exchange(OPTIONS) {
                        message(OPTIONS) {
                            message(1, encoding)
                            int(3, ROLE_INPUT)
                        }
                    }
                    exchange(CONFIGURATION_ACK) {
                        message(CONFIGURATION) {
                            message(1, encoding)
                            int(2, ROLE_INPUT)
                        }
                    }
                }
            }

        /**
         * The code is one check byte followed by two secret bytes. Hashing both certificates with the secret proves that
         * nobody sits between the phone and the TV. Returns null if the check byte doesn't match.
         */
        internal fun secretFor(code: String, client: X509Certificate, server: X509Certificate): ByteArray? {
            if (code.length != CODE_LENGTH || code.any { it !in "0123456789abcdefABCDEF" }) return null
            val bytes = code.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            val hash = MessageDigest.getInstance("SHA-256").run {
                for (certificate in listOf(client, server)) {
                    val key = certificate.publicKey as? RSAPublicKey ?: throw TvException.PairingFailed()
                    update(key.modulus.magnitude())
                    update(key.publicExponent.magnitude())
                }
                update(bytes, 1, 2)
                digest()
            }
            return hash.takeIf { it[0] == bytes[0] }
        }

        /** Big-endian without the sign byte Java adds. */
        private fun BigInteger.magnitude(): ByteArray = toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
    }
}
