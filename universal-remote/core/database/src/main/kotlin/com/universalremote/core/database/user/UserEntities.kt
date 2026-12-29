package com.universalremote.core.database.user

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.universalremote.core.database.SignalColumns
import com.universalremote.core.model.ConnectionType
import com.universalremote.core.model.DeviceCategory
import com.universalremote.core.model.VerificationStatus

@Entity(
    tableName = "device",
    foreignKeys = [
        ForeignKey(
            entity = IrBridgeEntity::class,
            parentColumns = ["id"],
            childColumns = ["bridgeId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("bridgeId")],
)
data class DeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: DeviceCategory,
    val brand: String,
    val model: String,
    val room: String,
    val connection: ConnectionType,
    val bridgeId: Long?,
    /** Set only for a TV controlled over the network. */
    @Embedded(prefix = "tv_") val tv: NetworkTv?,
    val createdAt: Long,
    val lastUsedAt: Long?,
)

/** A paired TV. All columns are set together. */
data class NetworkTv(
    /** Last known address. Routers hand out new ones, so [networkName] is used to find the TV again. */
    val host: String,
    /** The name the TV announces on the network; empty when the address was typed in. */
    val networkName: String,
    /** Identifies the TV's certificate, so that no other device can take its place. */
    val fingerprint: String,
)

/** One set of codes for a device. Codes are copied from the catalog so a catalog update never changes a working remote. */
@Entity(
    tableName = "remote_profile",
    foreignKeys = [
        ForeignKey(
            entity = DeviceEntity::class,
            parentColumns = ["id"],
            childColumns = ["deviceId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("deviceId")],
)
data class RemoteProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: Long,
    val name: String,
    /** Dataset name, or the file name for imported remotes. */
    val origin: String,
    val status: VerificationStatus,
    val active: Boolean,
)

@Entity(
    tableName = "remote_button",
    foreignKeys = [
        ForeignKey(
            entity = RemoteProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("profileId")],
)
data class RemoteButtonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val position: Int,
    val key: String?,
    val label: String,
    val favorite: Boolean,
    @Embedded val signal: SignalColumns,
)

/** A network-connected IR transmitter the user has set up. */
@Entity(tableName = "ir_bridge")
data class IrBridgeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val host: String,
)

data class ProfileWithButtons(
    @Embedded val profile: RemoteProfileEntity,
    @Relation(parentColumn = "id", entityColumn = "profileId") val buttons: List<RemoteButtonEntity>,
)

data class DeviceWithProfiles(
    @Embedded val device: DeviceEntity,
    @Relation(parentColumn = "bridgeId", entityColumn = "id") val bridge: IrBridgeEntity?,
    @Relation(entity = RemoteProfileEntity::class, parentColumn = "id", entityColumn = "deviceId")
    val profiles: List<ProfileWithButtons>,
)
