package com.universalremote.core.database.catalog

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.universalremote.core.database.SignalColumns
import com.universalremote.core.model.DeviceCategory
import com.universalremote.core.model.VerificationStatus

/** A dataset the catalog was built from, shown with its licence in the app. */
@Entity(tableName = "source")
data class SourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val revision: String,
    val license: String,
    val notice: String,
)

@Entity(tableName = "brand", indices = [Index("name", unique = true)])
data class BrandEntity(@PrimaryKey val id: Int, val name: String)

@Entity(tableName = "profile", indices = [Index("category", "brandId"), Index("brandId")])
data class ProfileEntity(
    @PrimaryKey val id: Int,
    val brandId: Int,
    val category: DeviceCategory,
    val model: String,
    val sourceId: String,
    val sourcePath: String,
    val status: VerificationStatus,
)

/** Signals are shared between profiles, which is what lets the code finder skip codes that were already tried. */
@Entity(tableName = "signal")
data class SignalEntity(@PrimaryKey val id: Int, @Embedded val signal: SignalColumns)

@Entity(tableName = "command", primaryKeys = ["profileId", "position"], indices = [Index("signalId")])
data class CommandEntity(
    val profileId: Int,
    val position: Int,
    val key: String?,
    val label: String,
    val signalId: Int,
)
