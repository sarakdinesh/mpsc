package com.universalremote.core.database.user

import androidx.room.withTransaction
import com.universalremote.core.database.SignalColumns
import com.universalremote.core.model.ConnectionType
import com.universalremote.core.model.DeviceCategory
import com.universalremote.core.model.RemoteKey
import com.universalremote.core.model.VerificationStatus
import com.universalremote.core.model.DeviceCommand
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class DeviceSummary(
    val id: Long,
    val name: String,
    val category: DeviceCategory,
    val brand: String,
    val room: String,
    val connection: ConnectionType,
    val lastUsedAt: Long?,
)

data class RemoteButton(
    val id: Long,
    val key: RemoteKey?,
    val label: String,
    val favorite: Boolean,
    val command: DeviceCommand,
)

data class RemoteProfile(
    val id: Long,
    val name: String,
    val origin: String,
    val status: VerificationStatus,
    val active: Boolean,
    val buttons: List<RemoteButton>,
)

data class IrBridge(val id: Long, val name: String, val host: String)

data class Device(
    val summary: DeviceSummary,
    val model: String,
    val bridge: IrBridge?,
    val tv: NetworkTv?,
    val profiles: List<RemoteProfile>,
) {
    val activeProfile: RemoteProfile? get() = profiles.firstOrNull { it.active }
}

data class NewProfile(
    val name: String,
    val origin: String,
    val status: VerificationStatus,
    val buttons: List<NewButton>,
)

data class NewButton(val key: RemoteKey?, val label: String, val command: DeviceCommand)

data class NewDevice(
    val name: String,
    val category: DeviceCategory,
    val brand: String,
    val model: String,
    val room: String,
    val connection: ConnectionType,
    val bridgeId: Long? = null,
    val tv: NetworkTv? = null,
    val profile: NewProfile,
)

@Singleton
class DeviceRepository @Inject constructor(private val database: UserDatabase) {
    private val dao = database.dao()

    val devices: Flow<List<DeviceSummary>> = dao.devices().map { list -> list.map { it.toSummary() } }

    fun device(id: Long): Flow<Device?> = dao.device(id).map { it?.toDevice() }

    suspend fun create(new: NewDevice): Long = database.withTransaction {
        val deviceId = dao.insertDevice(
            DeviceEntity(
                name = new.name.trim(),
                category = new.category,
                brand = new.brand,
                model = new.model,
                room = new.room.trim(),
                connection = new.connection,
                bridgeId = new.bridgeId,
                tv = new.tv,
                createdAt = System.currentTimeMillis(),
                lastUsedAt = null,
            ),
        )
        insertProfile(deviceId, new.profile)
        deviceId
    }

    /** Adds another set of codes to an existing device and switches to it. The previous set is kept. */
    suspend fun addProfile(deviceId: Long, profile: NewProfile) = database.withTransaction {
        insertProfile(deviceId, profile)
    }

    private suspend fun insertProfile(deviceId: Long, new: NewProfile) {
        val profileId = dao.insertProfile(
            RemoteProfileEntity(deviceId = deviceId, name = new.name, origin = new.origin, status = new.status, active = false),
        )
        dao.insertButtons(
            new.buttons.mapIndexed { i, b ->
                RemoteButtonEntity(
                    profileId = profileId, position = i, key = b.key?.name, label = b.label, favorite = false,
                    signal = SignalColumns.of(b.command),
                )
            },
        )
        dao.activateProfile(deviceId, profileId)
    }

    suspend fun duplicate(deviceId: Long, newName: String): Long? = database.withTransaction {
        val source = dao.getDevice(deviceId) ?: return@withTransaction null
        val copyId = dao.insertDevice(
            source.device.copy(id = 0, name = newName, createdAt = System.currentTimeMillis(), lastUsedAt = null),
        )
        for ((profile, buttons) in source.profiles) {
            val profileId = dao.insertProfile(profile.copy(id = 0, deviceId = copyId))
            dao.insertButtons(buttons.map { it.copy(id = 0, profileId = profileId) })
        }
        copyId
    }

    suspend fun updateDetails(id: Long, name: String, room: String) = dao.updateDetails(id, name.trim(), room.trim())

    suspend fun updateConnection(id: Long, connection: ConnectionType, bridgeId: Long?) =
        dao.updateConnection(id, connection, bridgeId)

    /** Stores the result of pairing a TV again. */
    suspend fun updateTv(id: Long, tv: NetworkTv) = dao.updateTv(id, tv.host, tv.networkName, tv.fingerprint)

    /** The router gave a TV a new address. */
    suspend fun updateTvHost(fingerprint: String, host: String) = dao.updateTvHost(fingerprint, host)

    suspend fun markUsed(id: Long) = dao.updateLastUsed(id, System.currentTimeMillis())

    suspend fun delete(id: Long) = dao.deleteDevice(id)

    suspend fun activateProfile(deviceId: Long, profileId: Long) = dao.activateProfile(deviceId, profileId)

    suspend fun deleteInactiveProfile(profileId: Long) = dao.deleteInactiveProfile(profileId)

    /** Records the user's own confirmation, or its withdrawal. */
    suspend fun setUserVerified(profileId: Long, verified: Boolean) =
        dao.updateStatus(profileId, if (verified) VerificationStatus.USER_VERIFIED else VerificationStatus.UNTESTED)

    suspend fun setFavorite(buttonId: Long, favorite: Boolean) = dao.updateFavorite(buttonId, favorite)

    val bridges: Flow<List<IrBridge>> = dao.bridges().map { list -> list.map { IrBridge(it.id, it.name, it.host) } }

    suspend fun addBridge(name: String, host: String): Long =
        dao.insertBridge(IrBridgeEntity(name = name.trim(), host = host.trim()))

    suspend fun deleteBridge(id: Long) = dao.deleteBridge(id)

    private fun DeviceEntity.toSummary() = DeviceSummary(id, name, category, brand, room, connection, lastUsedAt)

    private fun DeviceWithProfiles.toDevice() = Device(
        summary = device.toSummary(),
        model = device.model,
        bridge = bridge?.let { IrBridge(it.id, it.name, it.host) },
        tv = device.tv,
        profiles = profiles.map { (profile, buttons) ->
            RemoteProfile(
                id = profile.id,
                name = profile.name,
                origin = profile.origin,
                status = profile.status,
                active = profile.active,
                buttons = buttons.sortedBy { it.position }.map {
                    RemoteButton(it.id, RemoteKey.fromName(it.key), it.label, it.favorite, it.signal.toCommand())
                },
            )
        },
    )
}
