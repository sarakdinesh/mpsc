package com.universalremote.core.hardware

import com.universalremote.core.database.user.DeviceRepository
import com.universalremote.core.database.user.IrBridge
import com.universalremote.core.database.user.NetworkTv
import com.universalremote.core.model.ConnectionType
import com.universalremote.core.model.DeviceController
import com.universalremote.protocols.androidtv.AndroidTvConnection
import javax.inject.Inject

/** Creates the controller for a device's chosen connection. */
class ControllerFactory @Inject constructor(
    private val builtIn: BuiltInIrTransmitter,
    private val identities: TvIdentityStore,
    private val discovery: AndroidTvDiscovery,
    private val network: HomeNetwork,
    private val devices: DeviceRepository,
) {
    fun create(connection: ConnectionType, bridge: IrBridge?, tv: NetworkTv?): DeviceController = when (connection) {
        ConnectionType.BUILT_IN_IR -> IrDeviceController(builtIn)
        ConnectionType.TASMOTA_IR_BRIDGE -> IrDeviceController(TasmotaIrTransmitter(bridge?.host?.let(LanAddress::parse)))
        ConnectionType.ANDROID_TV -> AndroidTvController(
            tv = checkNotNull(tv),
            identity = identities::get,
            findHosts = discovery::hosts,
            onMoved = { host -> devices.updateTvHost(tv.fingerprint, host) },
            open = { host, identity, fingerprint ->
                AndroidTvConnection.open(host, identity, fingerprint, sockets = network.socketFactory())
            },
        )
    }
}
