package com.universalremote.core.hardware

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.core.content.getSystemService
import com.universalremote.protocols.androidtv.AndroidTvConnection
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** @property name what the TV calls itself; empty when it was found by address only */
data class FoundTv(val name: String, val host: String)

data class TvSearch(
    val found: List<FoundTv> = emptyList(),
    /** Null when the phone isn't on a home network, in which case no TV can be found. */
    val phoneAddress: String? = null,
    /** Every address was checked at least once. */
    val checkedAll: Boolean = false,
)

/**
 * Finds Android TVs on the local network in two ways at once: by the name they announce, and by checking which devices
 * accept remote control connections. Many routers and phones lose announcements, so neither is enough alone.
 */
class AndroidTvDiscovery @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val network: HomeNetwork,
) {
    /** Emits what is known so far until collection stops. */
    fun search(): Flow<TvSearch> = channelFlow {
        val names = mutableMapOf<String, String>()
        val hosts = linkedSetOf<String>()
        var phoneAddress = network.phoneAddress()
        var checkedAll = false
        fun publish() {
            trySend(TvSearch(hosts.map { FoundTv(names[it].orEmpty(), it) }, phoneAddress, checkedAll))
        }
        publish()
        launch {
            announced().collect { tv ->
                hosts += tv.host
                names[tv.host] = tv.name
                publish()
            }
        }
        while (true) {
            phoneAddress = network.phoneAddress()
            // TVs already found are left alone, so that a search never disturbs pairing.
            phoneAddress?.let { own -> scan(neighbours(own) - hosts).collect { host -> if (hosts.add(host)) publish() } }
            checkedAll = phoneAddress != null
            publish()
            delay(RESCAN_DELAY_MS) // The TV may be switched on or join the Wi-Fi while the user watches.
        }
    }.flowOn(Dispatchers.IO.limitedParallelism(1)) // One at a time, because both searches add to the same lists.

    /** Addresses of all Android TVs that can be found quickly. */
    suspend fun hosts(): List<String> {
        var found = emptyList<String>()
        withTimeoutOrNull(FIND_TIMEOUT_MS) {
            search().onEach { search -> found = search.found.map { it.host } }.first { it.checkedAll }
        }
        return found
    }

    /** Emits those of the [candidates] that listen for remote controls. */
    private fun scan(candidates: List<String>): Flow<String> = channelFlow {
        val sockets = network.socketFactory()
        val dispatcher = Dispatchers.IO.limitedParallelism(SCAN_PARALLELISM)
        for (host in candidates) {
            launch(dispatcher) {
                val open = try {
                    sockets.createSocket().use { it.connect(InetSocketAddress(host, AndroidTvConnection.PORT), SCAN_TIMEOUT_MS) }
                    true
                } catch (_: IOException) {
                    false
                }
                if (open) send(host)
            }
        }
    }

    private fun announced(): Flow<FoundTv> = callbackFlow {
        val manager = context.getSystemService<NsdManager>()
        if (manager == null) {
            awaitClose()
            return@callbackFlow
        }
        val toResolve = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        launch {
            // Android can only resolve one service at a time.
            for (service in toResolve) {
                val host = withTimeoutOrNull(RESOLVE_TIMEOUT_MS) { manager.resolve(service) } ?: continue
                trySend(FoundTv(service.serviceName, host))
            }
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(service: NsdServiceInfo) {
                toResolve.trySend(service)
            }

            // Ignored: TVs in standby drop in and out, and a wrong entry only leads to "doesn't answer".
            override fun onServiceLost(service: NsdServiceInfo) = Unit
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose { runCatching { manager.stopServiceDiscovery(listener) } }
    }

    private suspend fun NsdManager.resolve(service: NsdServiceInfo): String? = suspendCancellableCoroutine { result ->
        @Suppress("DEPRECATION") // The replacement needs Android 14.
        resolveService(
            service,
            object : NsdManager.ResolveListener {
                override fun onServiceResolved(info: NsdServiceInfo) {
                    // A TV often has IPv6 addresses too, and [NsdServiceInfo.getHost] may return one of those.
                    val addresses =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) info.hostAddresses else listOf(info.host)
                    val host = addresses.filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress }
                        .firstOrNull { LanAddress.parse(it) != null }
                    if (result.isActive) result.resume(host)
                }

                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                    if (result.isActive) result.resume(null)
                }
            },
        )
    }

    companion object {
        private const val SERVICE_TYPE = "_androidtvremote2._tcp"
        private const val RESOLVE_TIMEOUT_MS = 5_000L
        private const val FIND_TIMEOUT_MS = 8_000L
        private const val RESCAN_DELAY_MS = 5_000L
        private const val SCAN_TIMEOUT_MS = 700
        private const val SCAN_PARALLELISM = 64

        /** The other addresses of a home network. Larger networks are checked only around the phone's own address. */
        internal fun neighbours(ownAddress: String): List<String> {
            val prefix = ownAddress.substringBeforeLast('.')
            return (1..254).map { "$prefix.$it" } - ownAddress
        }
    }
}
