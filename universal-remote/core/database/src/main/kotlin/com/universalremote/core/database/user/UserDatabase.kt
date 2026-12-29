package com.universalremote.core.database.user

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Transaction
import com.universalremote.core.model.ConnectionType
import com.universalremote.core.model.VerificationStatus
import kotlinx.coroutines.flow.Flow

/** The user's devices. Schema changes need a real migration; this database is never dropped. */
@Database(
    entities = [DeviceEntity::class, RemoteProfileEntity::class, RemoteButtonEntity::class, IrBridgeEntity::class],
    version = 2,
)
abstract class UserDatabase : RoomDatabase() {
    abstract fun dao(): UserDao

    companion object {
        fun open(context: Context): UserDatabase =
            Room.databaseBuilder(context, UserDatabase::class.java, "user.db").addMigrations(ADD_NETWORK_TV).build()

        internal val ADD_NETWORK_TV = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (column in listOf("tv_host", "tv_networkName", "tv_fingerprint")) {
                    db.execSQL("ALTER TABLE device ADD COLUMN $column TEXT")
                }
            }
        }
    }
}

@Dao
interface UserDao {
    @Query("SELECT * FROM device ORDER BY room COLLATE NOCASE, name COLLATE NOCASE")
    fun devices(): Flow<List<DeviceEntity>>

    @Transaction
    @Query("SELECT * FROM device WHERE id = :id")
    fun device(id: Long): Flow<DeviceWithProfiles?>

    @Transaction
    @Query("SELECT * FROM device WHERE id = :id")
    suspend fun getDevice(id: Long): DeviceWithProfiles?

    @Insert
    suspend fun insertDevice(device: DeviceEntity): Long

    @Insert
    suspend fun insertProfile(profile: RemoteProfileEntity): Long

    @Insert
    suspend fun insertButtons(buttons: List<RemoteButtonEntity>)

    @Query("UPDATE device SET name = :name, room = :room WHERE id = :id")
    suspend fun updateDetails(id: Long, name: String, room: String)

    @Query("UPDATE device SET connection = :connection, bridgeId = :bridgeId WHERE id = :id")
    suspend fun updateConnection(id: Long, connection: ConnectionType, bridgeId: Long?)

    @Query("UPDATE device SET tv_host = :host, tv_networkName = :networkName, tv_fingerprint = :fingerprint WHERE id = :id")
    suspend fun updateTv(id: Long, host: String, networkName: String, fingerprint: String)

    @Query("UPDATE device SET tv_host = :host WHERE tv_fingerprint = :fingerprint")
    suspend fun updateTvHost(fingerprint: String, host: String)

    @Query("UPDATE device SET lastUsedAt = :time WHERE id = :id")
    suspend fun updateLastUsed(id: Long, time: Long)

    @Query("DELETE FROM device WHERE id = :id")
    suspend fun deleteDevice(id: Long)

    @Query("UPDATE remote_profile SET active = (id = :profileId) WHERE deviceId = :deviceId")
    suspend fun activateProfile(deviceId: Long, profileId: Long)

    @Query("UPDATE remote_profile SET status = :status WHERE id = :profileId")
    suspend fun updateStatus(profileId: Long, status: VerificationStatus)

    @Query("DELETE FROM remote_profile WHERE id = :profileId AND active = 0")
    suspend fun deleteInactiveProfile(profileId: Long)

    @Query("UPDATE remote_button SET favorite = :favorite WHERE id = :buttonId")
    suspend fun updateFavorite(buttonId: Long, favorite: Boolean)

    @Query("SELECT * FROM ir_bridge ORDER BY name COLLATE NOCASE")
    fun bridges(): Flow<List<IrBridgeEntity>>

    @Insert
    suspend fun insertBridge(bridge: IrBridgeEntity): Long

    @Query("DELETE FROM ir_bridge WHERE id = :id")
    suspend fun deleteBridge(id: Long)
}
