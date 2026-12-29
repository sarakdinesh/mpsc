package com.universalremote.protocols.androidtv

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/** The key and self-signed certificate a TV remembers this phone by. Whoever holds the key can control the TV. */
class TvIdentity(val privateKey: PrivateKey, val certificate: X509Certificate) {
    companion object {
        fun create(): TvIdentity {
            val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            return TvIdentity(keys.private, selfSigned(keys))
        }

        fun parseCertificate(der: ByteArray): X509Certificate =
            CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate

        /** Neither the JDK nor Android has a public API for creating certificates, so this writes the few fields needed. */
        private fun selfSigned(keys: KeyPair): X509Certificate {
            val algorithm = sequence(oid(1, 2, 840, 113549, 1, 1, 11), tagged(0x05)) // sha256WithRSAEncryption
            val name = sequence(tagged(0x31, sequence(oid(2, 5, 4, 3), tagged(0x0C, "Universal Remote".encodeToByteArray()))))
            // Fixed dates: a TV whose clock is wrong must still accept the certificate.
            val validity = sequence(utcTime("200101000000Z"), utcTime("491231235959Z"))
            val basicConstraints = sequence(oid(2, 5, 29, 19), tagged(0x04, sequence(tagged(0x01, byteArrayOf(-1)))))
            val body = sequence(
                tagged(0xA0, integer(BigInteger.valueOf(2))), // version 3
                integer(BigInteger(63, SecureRandom()).add(BigInteger.ONE)),
                algorithm, name, validity, name, keys.public.encoded,
                tagged(0xA3, sequence(basicConstraints)),
            )
            val signature = Signature.getInstance("SHA256withRSA").run {
                initSign(keys.private)
                update(body)
                sign()
            }
            return parseCertificate(sequence(body, algorithm, tagged(0x03, byteArrayOf(0) + signature)))
        }

        private fun sequence(vararg parts: ByteArray) = tagged(0x30, *parts)

        private fun integer(value: BigInteger) = tagged(0x02, value.toByteArray())

        private fun utcTime(value: String) = tagged(0x17, value.encodeToByteArray())

        private fun oid(first: Int, second: Int, vararg rest: Int): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(first * 40 + second)
            for (part in rest) {
                val groups = generateSequence(part) { it ushr 7 }.takeWhile { it > 0 }.map { it and 0x7F }.toList().reversed()
                groups.forEachIndexed { i, group -> out.write(if (i < groups.lastIndex) group or 0x80 else group) }
            }
            return tagged(0x06, out.toByteArray())
        }

        private fun tagged(tag: Int, vararg parts: ByteArray): ByteArray {
            val length = parts.sumOf { it.size }
            val out = ByteArrayOutputStream()
            out.write(tag)
            if (length < 0x80) {
                out.write(length)
            } else {
                val bytes = BigInteger.valueOf(length.toLong()).toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
                out.write(0x80 or bytes.size)
                out.write(bytes)
            }
            parts.forEach(out::write)
            return out.toByteArray()
        }
    }
}
