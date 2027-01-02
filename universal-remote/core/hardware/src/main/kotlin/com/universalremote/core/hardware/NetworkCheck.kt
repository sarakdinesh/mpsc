package com.universalremote.core.hardware

import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.net.SocketFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * @property name what a Google Cast device calls itself
 * @property about name, maker and model the device gives over UPnP
 */
data class NetworkDevice(val host: String, val openPorts: List<Int>, val name: String = "", val about: String = "")

data class NetworkReport(
    val phone: LocalAddress?,
    val devices: List<NetworkDevice>,
    /** Attempts that Android itself refused, which means this app isn't allowed to use the local network. */
    val blocked: Int,
    /** The address the user typed, which was checked thoroughly. */
    val typedHost: String? = null,
    /** The highest port tried at [typedHost] before time was up. */
    val portsTried: Int = LAST_PORT,
) {
    val verdict: String
        get() {
            val remote = devices.firstOrNull { ANDROID_TV_PORT in it.openPorts }
            val cast = devices.firstOrNull { d -> d.openPorts.any { it in CAST_PORTS } }
            val typed = devices.firstOrNull { it.host == typedHost }
            return when {
                phone == null -> "This phone isn't on Wi-Fi."
                remote != null -> "An Android TV accepts remotes at ${remote.host}. Go back to the list and choose it."
                blocked > 0 -> "Android doesn't let this app reach your home network."
                typedHost != null && devices.none { it.host == typedHost } -> "Nothing answered at $typedHost. Is the TV on, and is that still its address?"
                typed != null && typed.openPorts.isNotEmpty() ->
                    "The TV at ${typed.host} answered, but it isn't an Android TV. Share this report to see how it can be controlled."
                typed != null -> "The TV at ${typed.host} is on the network, but accepts no connections from phones."
                cast != null ->
                    "${cast.name.ifEmpty { "A TV or Cast device" }} answered at ${cast.host}, but it doesn't accept Android TV remotes."
                devices.size <= 1 ->
                    "No TV answered. It may be off or on another Wi-Fi, or the router may keep devices apart."
                else -> "${devices.size} devices answered, but none accepts Android TV remotes."
            }
        }

    /** One line per device, for showing and sharing. */
    val details: String
        get() = buildList {
            add("Phone: ${phone ?: "not on Wi-Fi"}")
            if (blocked > 0) add("Blocked by Android: $blocked")
            if (devices.isEmpty()) add("No devices answered")
            devices.forEach { d ->
                val services = d.openPorts.joinToString { "$it ${TV_PORTS[it].orEmpty()}".trim() }.ifEmpty { "no TV services" }
                add(listOf(d.host, d.name).filter { it.isNotEmpty() }.joinToString(" ") + ": " + services)
                if (d.host == typedHost && portsTried < LAST_PORT) add("   Stopped at port $portsTried of $LAST_PORT")
                if (d.about.isNotEmpty()) add("   ${d.about}")
            }
        }.joinToString("\n")

    internal companion object {
        const val ANDROID_TV_PORT = 6466
        const val LAST_PORT = 65_535
        val CAST_PORTS = setOf(8008, 8009)

        /** What TVs listen on, by kind of remote control. */
        val TV_PORTS = mapOf(
            ANDROID_TV_PORT to "Android TV remote",
            6467 to "Android TV pairing",
            5555 to "Android debugging",
            8008 to "Cast",
            8009 to "Cast",
            8443 to "Cast",
            8001 to "Samsung",
            8002 to "Samsung",
            3000 to "LG",
            3001 to "LG",
            8060 to "Roku",
            1925 to "Philips",
            36669 to "Vidaa",
            7000 to "AirPlay",
            8080 to "web",
        )

        /** Enough to notice a device: one that is switched on refuses these even when it doesn't offer them. */
        val FIRST_PORTS = listOf(ANDROID_TV_PORT, 8008, 5555)
    }
}

/** Lists which devices on the home network answer, and how, to explain why a TV isn't found. Runs only on request. */
class NetworkCheck @Inject constructor(private val network: HomeNetwork) {
    /** @param typedHost the TV's address if known; all its ports are checked, even outside the phone's own network */
    suspend fun run(typedHost: String?): NetworkReport {
        val phone = network.phoneAddress()
        val sockets = network.socketFactory()
        val hosts = (phone?.neighbours().orEmpty() + listOfNotNull(typedHost)).distinct()
        val report = check(phone, hosts, sockets, NetworkReport.FIRST_PORTS, NetworkReport.TV_PORTS.keys)
        val about = withContext(Dispatchers.IO) { SsdpSearch.run(network::datagramSocket, sockets, listOfNotNull(typedHost)) }
        val scan = typedHost?.let { openPorts(sockets, it, 1..NetworkReport.LAST_PORT) }
        val all = scan?.open.orEmpty()
        val silent = (about.keys + listOfNotNull(typedHost.takeIf { all.isNotEmpty() })) - report.devices.map { it.host }.toSet()
        val devices = (report.devices + silent.filter { it != phone?.ip }.map { NetworkDevice(it, emptyList()) }).map { device ->
            val ports = if (device.host == typedHost) (device.openPorts + all).distinct().sorted() else device.openPorts
            device.copy(openPorts = ports, about = about[device.host].orEmpty())
        }
        return report.copy(devices = devices, typedHost = typedHost, portsTried = scan?.lastTried ?: NetworkReport.LAST_PORT)
    }

    internal companion object {
        private const val PARALLELISM = 128
        private const val NAME_LIMIT = 16_384
        private const val ALL_PORTS_LIMIT_NS = 60_000_000_000L

        suspend fun check(
            phone: LocalAddress?,
            hosts: List<String>,
            sockets: SocketFactory,
            firstPorts: Collection<Int>,
            allPorts: Collection<Int>,
        ): NetworkReport {
            val dispatcher = Dispatchers.IO.limitedParallelism(PARALLELISM)
            val blocked = AtomicInteger()
            suspend fun probeAll(targets: List<String>, ports: Collection<Int>): Map<String, Map<Int, Answer>> = coroutineScope {
                targets.flatMap { host -> ports.map { port -> async(dispatcher) { Triple(host, port, probe(sockets, host, port)) } } }
                    .awaitAll()
                    .onEach { if (it.third == Answer.BLOCKED) blocked.incrementAndGet() }
                    .groupBy({ it.first }, { it.second to it.third })
                    .mapValues { it.value.toMap() }
            }

            val present = probeAll(hosts, firstPorts)
                .filterValues { answers -> answers.values.any { it == Answer.OPEN || it == Answer.REFUSED } }.keys
            val devices = probeAll(hosts.filter { it in present }, allPorts).map { (host, answers) ->
                val open = allPorts.filter { answers[it] == Answer.OPEN }
                NetworkDevice(host, open, if (8008 in open) castName(dispatcher, sockets, host, 8008) else "")
            }
            return NetworkReport(phone, devices, blocked.get())
        }

        /** Goes through [ports] in order until all are checked or time is up; a TV that ignores closed ports is slow to check. */
        suspend fun openPorts(sockets: SocketFactory, host: String, ports: IntRange): PortScan {
            val open = ConcurrentLinkedQueue<Int>()
            val next = AtomicInteger(ports.first)
            val deadline = System.nanoTime() + ALL_PORTS_LIMIT_NS
            coroutineScope {
                repeat(PARALLELISM) {
                    launch(Dispatchers.IO.limitedParallelism(PARALLELISM)) {
                        while (isActive && System.nanoTime() < deadline) {
                            val port = next.getAndIncrement()
                            if (port > ports.last) break
                            if (probe(sockets, host, port) == Answer.OPEN) open += port
                        }
                    }
                }
            }
            return PortScan(open.sorted(), (next.get() - 1).coerceAtMost(ports.last))
        }

        class PortScan(val open: List<Int>, val lastTried: Int)

        private enum class Answer { OPEN, REFUSED, BLOCKED, NONE }

        private fun probe(sockets: SocketFactory, host: String, port: Int): Answer = try {
            sockets.createSocket().use { it.connect(InetSocketAddress(host, port), PROBE_TIMEOUT_MS) }
            Answer.OPEN
        } catch (e: IOException) {
            val reason = generateSequence<Throwable>(e) { it.cause }.joinToString { it.message.orEmpty() }
            when {
                "EPERM" in reason || "EACCES" in reason || "not permitted" in reason -> Answer.BLOCKED
                e is ConnectException && ("ECONNREFUSED" in reason || "refused" in reason) -> Answer.REFUSED
                else -> Answer.NONE
            }
        }

        /** Cast devices tell their name to anyone on the same network. */
        suspend fun castName(dispatcher: CoroutineDispatcher, sockets: SocketFactory, host: String, port: Int): String =
            withContext(dispatcher) {
                try {
                    sockets.createSocket().use { socket ->
                        socket.connect(InetSocketAddress(host, port), PROBE_TIMEOUT_MS)
                        socket.soTimeout = PROBE_TIMEOUT_MS
                        socket.getOutputStream().write("GET /setup/eureka_info HTTP/1.0\r\nHost: $host\r\n\r\n".toByteArray())
                        val reply = StringBuilder()
                        val reader = socket.getInputStream().reader()
                        val buffer = CharArray(1024)
                        while (reply.length < NAME_LIMIT) {
                            val count = reader.read(buffer)
                            if (count < 0) break
                            reply.appendRange(buffer, 0, count)
                            nameIn(reply)?.let { return@use it }
                        }
                        ""
                    }
                } catch (_: IOException) {
                    ""
                }
            }

        private fun nameIn(reply: CharSequence): String? =
            Regex("\"name\"\\s*:\\s*\"([^\"\\\\]{1,60})\"").find(reply)?.groupValues?.get(1)
    }
}

/** Long enough for a second attempt after one lost packet, which the system makes after a second. */
internal const val PROBE_TIMEOUT_MS = 1_500
