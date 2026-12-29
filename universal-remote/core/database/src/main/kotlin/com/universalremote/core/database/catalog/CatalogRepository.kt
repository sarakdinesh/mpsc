package com.universalremote.core.database.catalog

import com.universalremote.core.model.DeviceCategory
import com.universalremote.core.model.RemoteKey
import com.universalremote.core.model.VerificationStatus
import com.universalremote.protocols.ir.IrSignal
import javax.inject.Inject
import javax.inject.Singleton

/** @property signalId identical for buttons that send the same signal, across all profiles */
data class CatalogCommand(val key: RemoteKey?, val label: String, val signalId: Int, val signal: IrSignal)

data class CatalogProfile(
    val id: Int,
    val brand: String,
    val model: String,
    val status: VerificationStatus,
    val source: String,
    val commands: List<CatalogCommand>,
)

@Singleton
class CatalogRepository @Inject constructor(private val dao: CatalogDao) {
    /** Categories the catalog actually has codes for, in display order. */
    suspend fun categories(): List<CategoryRow> = dao.categories().sortedBy { it.category.ordinal }

    suspend fun brands(category: DeviceCategory): List<BrandRow> = dao.brands(category)

    suspend fun search(query: String): List<BrandHitRow> =
        if (query.isBlank()) emptyList() else dao.searchBrands(query.trim())

    /** Profiles with their commands; [brandId] null means every brand, for when the user's brand isn't listed. */
    suspend fun profiles(category: DeviceCategory, brandId: Int?): List<CatalogProfile> {
        val commands = dao.commands(category, brandId).groupBy { it.profileId }
        return dao.profiles(category, brandId).mapNotNull { row ->
            val buttons = commands[row.id].orEmpty().map {
                CatalogCommand(RemoteKey.fromName(it.key), it.label, it.signalId, it.signal.toIrSignal())
            }
            if (buttons.isEmpty()) return@mapNotNull null
            CatalogProfile(row.id, row.brand, row.model, row.status, row.source, buttons)
        }
    }

    suspend fun sources(): List<SourceEntity> = dao.sources()
}
