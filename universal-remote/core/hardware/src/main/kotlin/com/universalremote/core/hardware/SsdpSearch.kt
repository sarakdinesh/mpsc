package com.universalremote.core.hardware

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URISyntaxException
import javax.net.SocketFactory

/** What a device says about itself over UPnP, which most smart TVs of any system support. */
internal object SsdpSearch {
    private const val GROUP = "239.255.255.250"
    private const val PORT = 1900
    private const val LISTEN_MS = 4_000
    private const val LIMIT = 32_768

    /** Asks the whole network, and [hosts] directly in case the router drops multicast. Returns descriptions by address. */
    fun run(openSocket: () -> DatagramSocket, sockets: SocketFactory, hosts: List<String>, port: Int = PORT): Map<String, String> {
        val locations = mutableMapOf<String, MutableSet<URI>>()
        try {
            openSocket().use { socket ->
                for (target in listOf(GROUP) + hosts) {
                    for (type in listOf("ssdp:all", "upnp:rootdevice")) {
                        val request = "M-SEARCH * HTTP/1.1\r\nHOST: $GROUP:$PORT\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: $type\r\n\r\n"
                        val bytes = request.toByteArray()
                        try {
                            socket.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName(target), port))
                        } catch (_: IOException) {
                            continue // One unreachable target says nothing about the others.
                        }
                    }
                }
                val deadline = System.nanoTime() + LISTEN_MS * 1_000_000L
                val packet = DatagramPacket(ByteArray(4096), 4096)
                while (true) {
                    val left = (deadline - System.nanoTime()) / 1_000_000
                    if (left <= 0) break
                    socket.soTimeout = left.toInt().coerceAtLeast(1)
                    packet.length = 4096
                    socket.receive(packet)
                    val host = packet.address.hostAddress ?: continue
                    val found = locations.getOrPut(host) { mutableSetOf() }
                    location(String(packet.data, 0, packet.length), host)?.let(found::add)
                }
            }
        } catch (_: SocketTimeoutException) {
            // Everyone who wanted to answer has done so.
        } catch (_: IOException) {
            // The port checks still say something useful.
        }
        return locations.mapValues { (_, uris) -> uris.take(4).map { describe(fetch(sockets, it)) }.filter { it.isNotEmpty() }.distinct().joinToString("; ") }
    }

    /** Only addresses on the answering device itself are followed. */
    fun location(reply: String, host: String): URI? {
        val value = reply.lineSequence().firstOrNull { it.startsWith("location:", ignoreCase = true) }?.substringAfter(':')?.trim()
        val uri = try { URI(value ?: return null) } catch (_: URISyntaxException) { return null }
        return uri.takeIf { it.scheme == "http" && it.host == host && LanAddress.parse(host) != null }
    }

    fun describe(xml: String): String = listOf("friendlyName", "manufacturer", "modelName", "modelDescription")
        .mapNotNull { tag -> Regex("<$tag>([^<]{1,80})</$tag>").find(xml)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() } }
        .distinct().joinToString(", ")

    fun fetch(sockets: SocketFactory, uri: URI): String = try {
        sockets.createSocket().use { socket ->
            socket.connect(InetSocketAddress(uri.host, if (uri.port > 0) uri.port else 80), PROBE_TIMEOUT_MS)
            socket.soTimeout = PROBE_TIMEOUT_MS
            val path = uri.rawPath.orEmpty().ifEmpty { "/" } + uri.rawQuery?.let { "?$it" }.orEmpty()
            socket.getOutputStream().write("GET $path HTTP/1.0\r\nHost: ${uri.rawAuthority}\r\n\r\n".toByteArray())
            val reply = StringBuilder()
            val reader = socket.getInputStream().reader()
            val buffer = CharArray(2048)
            try {
                while (reply.length < LIMIT && "</device>" !in reply) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    reply.appendRange(buffer, 0, count)
                }
            } catch (_: SocketTimeoutException) {
                // Some TVs never close the connection.
            }
            reply.toString()
        }
    } catch (_: IOException) {
        ""
    }
}
