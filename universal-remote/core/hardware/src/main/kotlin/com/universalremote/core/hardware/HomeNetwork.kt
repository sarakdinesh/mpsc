package com.universalremote.core.hardware

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketException
import javax.inject.Inject
import javax.net.SocketFactory

/** This phone's address, and how many of its leading bits all devices on the network share. */
data class LocalAddress(val ip: String, val prefixLength: Int) {
    /** What the address of every device on a usual home network starts with, or null on larger networks. */
    val commonStart: String? get() = ip.substringBeforeLast('.').takeIf { prefixLength >= 24 }

    /** The other addresses on the network, nearest first. At most 1022, because checking more takes too long. */
    fun neighbours(): List<String> {
        val own = ip.split('.').fold(0) { value, octet -> (value shl 8) or octet.toInt() }
        val size = 1 shl (32 - prefixLength.coerceIn(MIN_PREFIX, 24))
        val first = own and (size - 1).inv()
        return (first + 1..<first + size - 1).filter { it != own }
            .sortedBy { (it ushr 8) != (own ushr 8) }
            .map { a -> listOf(24, 16, 8, 0).joinToString(".") { ((a ushr it) and 0xFF).toString() } }
    }

    override fun toString() = "$ip/$prefixLength"

    private companion object {
        const val MIN_PREFIX = 22
    }
}

/** The Wi-Fi or Ethernet network this phone is on, or the hotspot it provides. */
class HomeNetwork @Inject constructor(@param:ApplicationContext private val context: Context) {
    /**
     * Creates sockets that go through Wi-Fi. Without this, Android sends everything over mobile data while the Wi-Fi has
     * no internet, or through a VPN, and devices at home can't be reached.
     */
    fun socketFactory(): SocketFactory = localNetwork()?.socketFactory ?: SocketFactory.getDefault()

    /** Like [socketFactory], for messages without a connection. */
    fun datagramSocket(): DatagramSocket = DatagramSocket().also { localNetwork()?.bindSocket(it) }

    /** This phone's own address at home, or null when it isn't on a local network. */
    fun phoneAddress(): LocalAddress? = fromConnectedNetwork() ?: fromHotspot()

    private fun fromConnectedNetwork(): LocalAddress? {
        val network = localNetwork() ?: return null
        val links = context.getSystemService<ConnectivityManager>()?.getLinkProperties(network) ?: return null
        return links.linkAddresses.firstNotNullOfOrNull { localAddress(it.address, it.prefixLength) }
    }

    /** A hotspot isn't a connected network to Android, only an interface. Mobile data is left out by its name. */
    private fun fromHotspot(): LocalAddress? = try {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && HOTSPOT_NAME.containsMatchIn(it.name) }
            .firstNotNullOfOrNull { i ->
                i.interfaceAddresses.firstNotNullOfOrNull { localAddress(it.address, it.networkPrefixLength.toInt()) }
            }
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

    private fun localAddress(address: InetAddress, prefixLength: Int): LocalAddress? =
        (address as? Inet4Address)?.hostAddress?.takeIf { LanAddress.parse(it) != null }?.let { LocalAddress(it, prefixLength) }

    private companion object {
        val HOTSPOT_NAME = Regex("^(ap|wlan|swlan|softap|rndis|bt-pan)")
    }
}
