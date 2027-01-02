package com.universalremote.core.hardware

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import javax.net.SocketFactory
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkCheckTest {
    private val phone = LocalAddress("192.168.29.7", 24)

    @Test
    fun `a home network has 253 other addresses`() {
        val hosts = phone.neighbours()
        assertEquals(253, hosts.size)
        assertEquals("192.168.29.1", hosts.first())
        assertEquals("192.168.29.254", hosts.last())
        assertTrue(phone.ip !in hosts)
        assertEquals("192.168.29", phone.commonStart)
    }

    @Test
    fun `a larger network starts with the phone's own part and is limited`() {
        val own = LocalAddress("10.0.5.9", 16)
        val hosts = own.neighbours()
        assertEquals(1021, hosts.size)
        assertTrue(hosts.take(254).all { it.startsWith("10.0.5.") })
        assertTrue("10.0.4.1" in hosts && "10.0.7.254" in hosts)
        assertNull(own.commonStart)
    }

    @Test
    fun `tells open ports from closed ones and lists a device that offers nothing`() = runBlocking {
        val loopback = InetAddress.getLoopbackAddress()
        val closed = ServerSocket(0, 1, loopback).use { it.localPort }
        ServerSocket(0, 5, loopback).use { server ->
            val open = server.localPort
            val report = NetworkCheck.check(phone, listOf("127.0.0.1"), SocketFactory.getDefault(), listOf(closed), listOf(closed, open))
            assertEquals(listOf(NetworkDevice("127.0.0.1", listOf(open))), report.devices)
            val silent = NetworkCheck.check(phone, listOf("127.0.0.1"), SocketFactory.getDefault(), listOf(closed), listOf(closed))
            assertEquals(listOf(NetworkDevice("127.0.0.1", emptyList())), silent.devices)
            assertEquals(0, report.blocked)
        }
    }

    @Test
    fun `reads the name of a Cast device`() = runBlocking {
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { server ->
            thread(isDaemon = true) {
                server.accept().use {
                    it.getInputStream().read(ByteArray(1024))
                    it.getOutputStream().write("HTTP/1.0 200 OK\r\n\r\n{\"build\":1,\"name\":\"Thomson TV\"}".toByteArray())
                }
            }
            val name = NetworkCheck.castName(Dispatchers.IO, SocketFactory.getDefault(), "127.0.0.1", server.localPort)
            assertEquals("Thomson TV", name)
        }
    }

    @Test
    fun `the verdict names the most likely cause`() {
        fun verdict(vararg devices: NetworkDevice, blocked: Int = 0) = NetworkReport(phone, devices.toList(), blocked).verdict
        val router = NetworkDevice("192.168.29.1", emptyList())
        assertTrue("accepts remotes at 192.168.29.5" in verdict(router, NetworkDevice("192.168.29.5", listOf(6466))))
        assertTrue("Thomson answered" in verdict(router, NetworkDevice("192.168.29.5", listOf(8008), "Thomson")))
        assertTrue("No TV answered" in verdict(router))
        assertTrue("doesn't let this app" in verdict(blocked = 3))
    }

    @Test
    fun `finds every open port of one device`() = runBlocking {
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { server ->
            val port = server.localPort
            val found = NetworkCheck.openPorts(SocketFactory.getDefault(), "127.0.0.1", port - 20..minOf(port + 20, 65_535))
            assertTrue(port in found.open)
            assertEquals(minOf(port + 20, 65_535), found.lastTried)
        }
    }

    @Test
    fun `a typed address is judged on its own`() {
        fun verdict(vararg devices: NetworkDevice) =
            NetworkReport(phone, devices.toList(), 0, typedHost = "192.168.29.5").verdict
        assertTrue("Nothing answered at 192.168.29.5" in verdict(NetworkDevice("192.168.29.1", emptyList())))
        assertTrue("isn't an Android TV" in verdict(NetworkDevice("192.168.29.5", listOf(9000))))
        val stopped = NetworkReport(phone, listOf(NetworkDevice("192.168.29.5", listOf(80))), 0, "192.168.29.5", portsTried = 900)
        assertTrue("Stopped at port 900" in stopped.details)
        assertTrue("accepts no connections" in verdict(NetworkDevice("192.168.29.5", emptyList())))
    }

    @Test
    fun `follows a description only on the device that answered`() {
        fun reply(url: String) = "HTTP/1.1 200 OK\r\nLOCATION: $url\r\n\r\n"
        assertEquals("/d.xml", SsdpSearch.location(reply("http://192.168.0.104:49152/d.xml"), "192.168.0.104")?.path)
        assertNull(SsdpSearch.location(reply("http://192.168.0.1/d.xml"), "192.168.0.104"))
        assertNull(SsdpSearch.location(reply("http://example.com/d.xml"), "192.168.0.104"))
        assertNull(SsdpSearch.location("HTTP/1.1 200 OK\r\n\r\n", "192.168.0.104"))
    }

    @Test
    fun `a device that answers UPnP is found and its description read`() {
        DatagramSocket(0, InetAddress.getLoopbackAddress()).use { device ->
            thread(isDaemon = true) {
                val packet = DatagramPacket(ByteArray(1024), 1024)
                device.receive(packet)
                val reply = "HTTP/1.1 200 OK\r\n\r\n".toByteArray()
                device.send(DatagramPacket(reply, reply.size, packet.socketAddress))
            }
            val found = SsdpSearch.run({ DatagramSocket() }, SocketFactory.getDefault(), listOf("127.0.0.1"), device.localPort)
            assertTrue("127.0.0.1" in found)
        }
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { server ->
            thread(isDaemon = true) {
                server.accept().use {
                    it.getInputStream().read(ByteArray(1024))
                    it.getOutputStream().write("HTTP/1.0 200 OK\r\n\r\n<device><modelName>M1</modelName></device>".toByteArray())
                }
            }
            val xml = SsdpSearch.fetch(SocketFactory.getDefault(), URI("http://127.0.0.1:${server.localPort}/d.xml"))
            assertEquals("M1", SsdpSearch.describe(xml))
        }
    }

    @Test
    fun `summarises a device description`() {
        val xml = "<device><friendlyName>Living TV</friendlyName><manufacturer>Thomson</manufacturer><modelName>X</modelName></device>"
        assertEquals("Living TV, Thomson, X", SsdpSearch.describe(xml))
    }
}
