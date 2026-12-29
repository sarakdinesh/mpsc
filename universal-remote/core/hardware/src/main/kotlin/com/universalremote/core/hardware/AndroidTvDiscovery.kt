package com.universalremote.core.hardware

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.Inet4Address
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

data class FoundTv(val name: String, val host: String)

/** Finds Android TVs through the name they announce on the local network. Nothing leaves the network. */
class AndroidTvDiscovery @Inject constructor(@param:ApplicationContext private val context: Context) {
    /** Emits the TVs found so far, starting with none, until collection stops. */
    fun search(): Flow<List<FoundTv>> = callbackFlow {
        trySend(emptyList())
        val manager = context.getSystemService<NsdManager>()
        if (manager == null) {
            awaitClose()
            return@callbackFlow
        }
        val found = LinkedHashMap<String, FoundTv>()
        val toResolve = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        launch {
            // Android can only resolve one service at a time.
            for (service in toResolve) {
                val host = withTimeoutOrNull(RESOLVE_TIMEOUT_MS) { manager.resolve(service) } ?: continue
                found[service.serviceName] = FoundTv(service.serviceName, host)
                trySend(found.values.toList())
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

    /** The current address of the TV that announces itself as [name], or null if it isn't found quickly. */
    suspend fun find(name: String): String? = withTimeoutOrNull(FIND_TIMEOUT_MS) {
        search().mapNotNull { tvs -> tvs.firstOrNull { it.name == name }?.host }.first()
    }

    private suspend fun NsdManager.resolve(service: NsdServiceInfo): String? = suspendCancellableCoroutine { result ->
        @Suppress("DEPRECATION") // The replacement needs Android 14.
        resolveService(
            service,
            object : NsdManager.ResolveListener {
                override fun onServiceResolved(info: NsdServiceInfo) {
                    val address = (info.host as? Inet4Address)?.hostAddress
                    if (result.isActive) result.resume(address?.takeIf { LanAddress.parse(it) != null })
                }

                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                    if (result.isActive) result.resume(null)
                }
            },
        )
    }

    private companion object {
        const val SERVICE_TYPE = "_androidtvremote2._tcp"
        const val RESOLVE_TIMEOUT_MS = 5_000L
        const val FIND_TIMEOUT_MS = 6_000L
    }
}
