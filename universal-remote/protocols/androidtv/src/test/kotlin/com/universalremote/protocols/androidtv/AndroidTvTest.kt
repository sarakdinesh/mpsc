package com.universalremote.protocols.androidtv

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidTvTest {
    private val tv = FakeAndroidTv()
    private val phone = TvIdentity.create()

    @After
    fun stop() = tv.close()

    private suspend fun pair() {
        AndroidTvPairing.start(HOST, phone, "Phone", tv.pairingPort).finish(tv.readCode())
    }

    private suspend fun open(fingerprint: String? = null, identity: TvIdentity = phone) =
        AndroidTvConnection.open(HOST, identity, fingerprint, tv.remotePort)

    @Test
    fun `pairs, connects, answers pings and sends commands`() = runBlocking {
        pair()
        open().use { connection ->
            assertEquals(TvInfo("Thomson", "Fake 43"), connection.info)
            assertEquals(77, tv.pongs.poll(5, TimeUnit.SECONDS))
            val commands = listOf(TvCommand.Key(24), TvCommand.OpenApp("https://www.youtube.com"), TvCommand.Key(26))
            commands.forEach { connection.send(it) }
            assertEquals(commands, commands.map { tv.received.poll(5, TimeUnit.SECONDS) })
        }
        open(open().fingerprint).close()
    }

    @Test
    fun `a mistyped code can be corrected without starting again`() = runBlocking {
        val pairing = AndroidTvPairing.start(HOST, phone, "Phone", tv.pairingPort)
        val code = tv.readCode()
        val wrong = (if (code.startsWith("00")) "01" else "00") + code.drop(2)
        for (attempt in listOf(wrong, "", "12345", "hello!")) {
            assertThrows(TvException.WrongCode::class.java) { runBlocking { pairing.finish(attempt) } }
        }
        pairing.finish(code.lowercase())
        assertEquals(phone.certificate, tv.pairedPhone)
    }

    @Test
    fun `an unknown phone is told to pair`() {
        assertThrows(TvException.NotPaired::class.java) { runBlocking { open() } }
    }

    @Test
    fun `another TV at the same address is refused`() = runBlocking {
        pair()
        assertThrows(TvException.IdentityChanged::class.java) { runBlocking { open("00") } }
        Unit
    }

    @Test
    fun `a TV that is gone is reported as unreachable`() {
        val port = tv.remotePort
        tv.close()
        assertThrows(TvException.Unreachable::class.java) { runBlocking { AndroidTvConnection.open(HOST, phone, null, port) } }
    }

    @Test
    fun `the phone's certificate is valid and self-signed`() {
        phone.certificate.verify(phone.certificate.publicKey)
        phone.certificate.checkValidity()
        assertEquals(3, phone.certificate.version)
        assertTrue(phone.certificate.basicConstraints >= 0)
        assertNotNull(phone.certificate.subjectX500Principal.name)
    }

    @Test
    fun `messages use the protocol buffers encoding`() {
        // Volume up as produced by Google's protobuf library.
        val expected = byteArrayOf(0x52, 0x04, 0x08, 0x18, 0x10, 0x03)
        assertArrayEquals(expected, proto { message(10) { int(1, 24); int(2, 3) } })
        val parsed = ProtoMessage.parse(proto { int(1, 300); string(2, "ü") })
        assertEquals(300, parsed.int(1))
        assertEquals("ü", parsed.string(2))
    }

    private companion object {
        const val HOST = "127.0.0.1"
    }
}
