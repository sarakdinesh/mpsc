package com.universalremote.core.hardware

import com.universalremote.core.model.CommandError
import com.universalremote.core.model.CommandResult
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TasmotaIrTransmitterTest {
    /** Answers one HTTP request with [body] and records its request line. */
    private class OneShotServer(private val body: String, private val status: String = "200 OK") {
        private val socket = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        var requestLine: String? = null
        private val worker = thread {
            socket.accept().use { client ->
                val reader = client.getInputStream().bufferedReader()
                requestLine = reader.readLine()
                while (reader.readLine().isNotEmpty()) Unit
                client.getOutputStream().write(
                    "HTTP/1.1 $status\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray(),
                )
            }
        }
        val address = LanAddress.loopbackForTest(socket.localPort)

        fun finish() {
            worker.join(2000)
            socket.close()
        }
    }

    private val pattern = intArrayOf(9000, 4500, 560, 108_000)

    @Test
    fun `sends the documented raw command without the trailing gap`() = runBlocking {
        val server = OneShotServer("""{"IRSend":"Done"}""")
        assertEquals(CommandResult.Sent, TasmotaIrTransmitter(server.address).transmit(38_000, pattern))
        server.finish()
        assertEquals("GET /cm?cmnd=IRsend%2038000,9000,4500,560 HTTP/1.1", server.requestLine)
    }

    @Test
    fun `firmware errors are surfaced`() = runBlocking {
        val server = OneShotServer("""{"Command":"Unknown"}""")
        val result = TasmotaIrTransmitter(server.address).transmit(38_000, pattern) as CommandResult.Failed
        server.finish()
        assertTrue(result.error is CommandError.Rejected)
    }

    @Test
    fun `an unreachable bridge fails instead of pretending`() = runBlocking {
        val port = ServerSocket(0).use { it.localPort }
        val transmitter = TasmotaIrTransmitter(LanAddress.loopbackForTest(port))
        val result = transmitter.transmit(38_000, pattern) as CommandResult.Failed
        assertTrue(result.error is CommandError.Unreachable)
        assertNotNull(transmitter.check())
    }

    @Test
    fun `check recognises Tasmota`() = runBlocking {
        val server = OneShotServer("""{"Status":{"Module":1}}""")
        assertNull(TasmotaIrTransmitter(server.address).check())
        server.finish()
    }

    @Test
    fun `only home network addresses are accepted`() {
        assertEquals("192.168.1.20", LanAddress.parse(" 192.168.1.20 ").toString())
        assertEquals("10.0.0.5:8080", LanAddress.parse("10.0.0.5:8080").toString())
        assertEquals("172.31.0.1", LanAddress.parse("172.31.0.1").toString())
        for (bad in listOf("8.8.8.8", "172.32.0.1", "example.com", "192.168.1.300", "192.168.1.1:0", "192.168.1.1/x", "")) {
            assertNull(bad, LanAddress.parse(bad))
        }
    }
}
