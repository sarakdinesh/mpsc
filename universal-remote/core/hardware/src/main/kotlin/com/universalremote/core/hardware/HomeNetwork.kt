package com.universalremote.core.hardware

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException
import javax.inject.Inject
import javax.net.SocketFactory

/** The Wi-Fi or Ethernet network this phone is on, or the hotspot it provides. */
class HomeNetwork @Inject constructor(@param:ApplicationContext private val context: Context) {
    /**
     * Creates sockets that go through Wi-Fi. Without this, Android sends everything over mobile data while the Wi-Fi has
     * no internet, or through a VPN, and devices at home can't be reached.
     */
    fun socketFactory(): SocketFactory = localNetwork()?.socketFactory ?: SocketFactory.getDefault()

    /** This phone's own address at home, or null when it isn't on a local network. */
    fun phoneAddress(): String? = fromConnectedNetwork() ?: fromHotspot()

    private fun fromConnectedNetwork(): String? {
        val network = localNetwork() ?: return null
        val links = context.getSystemService<ConnectivityManager>()?.getLinkProperties(network) ?: return null
        return links.linkAddresses.firstNotNullOfOrNull { privateAddress(it.address) }
    }

    /** A hotspot isn't a connected network to Android, only an interface. Mobile data is left out by its name. */
    private fun fromHotspot(): String? = try {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && HOTSPOT_NAME.containsMatchIn(it.name) }
            .firstNotNullOfOrNull { i -> i.inetAddresses.toList().firstNotNullOfOrNull(::privateAddress) }
    } catch (_: SocketException) {
        null
    }

    private fun localNetwork(): Network? {
        val manager = context.getSystemService<ConnectivityManager>() ?: return null
        @Suppress("DEPRECATION") // The callback-based replacement can't answer right away.
        return manager.allNetworks.firstOrNull { network ->
            val capabilities = manager.getNetworkCapabilities(network) ?: return@firstOrNull false
            // A VPN also reports the transport it runs on.
            !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        }
    }

    private fun privateAddress(address: java.net.InetAddress): String? =
        (address as? Inet4Address)?.hostAddress?.takeIf { LanAddress.parse(it) != null }

    private companion object {
        val HOTSPOT_NAME = Regex("^(ap|wlan|swlan|softap|rndis|bt-pan)")
    }
}
