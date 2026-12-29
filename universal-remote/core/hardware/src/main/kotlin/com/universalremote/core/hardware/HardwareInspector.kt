package com.universalremote.core.hardware

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** What this phone can physically do, read from the system without asking for any permission. */
data class HardwareReport(
    val hasIrBlaster: Boolean,
    /** Empty when the phone doesn't report its supported carriers. */
    val irCarrierRanges: List<IntRange>,
    val onLocalNetwork: Boolean,
    val hasBluetooth: Boolean,
    val hasBluetoothLe: Boolean,
    val hasNfc: Boolean,
)

class HardwareInspector @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val ir: BuiltInIrTransmitter,
) {
    fun inspect(): HardwareReport {
        val packages = context.packageManager
        return HardwareReport(
            hasIrBlaster = ir.isAvailable,
            irCarrierRanges = ir.carrierRanges,
            onLocalNetwork = isOnLocalNetwork(),
            hasBluetooth = packages.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH),
            hasBluetoothLe = packages.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE),
            hasNfc = packages.hasSystemFeature(PackageManager.FEATURE_NFC),
        )
    }

    private fun isOnLocalNetwork(): Boolean {
        val connectivity = context.getSystemService<ConnectivityManager>() ?: return false
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
