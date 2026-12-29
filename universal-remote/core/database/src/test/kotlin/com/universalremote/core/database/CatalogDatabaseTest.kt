package com.universalremote.core.database

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.universalremote.core.database.catalog.CatalogDatabase
import com.universalremote.core.database.catalog.CatalogRepository
import com.universalremote.core.model.DeviceCategory
import com.universalremote.core.model.RemoteKey
import com.universalremote.core.model.VerificationStatus
import com.universalremote.protocols.ir.IrCode
import com.universalremote.protocols.ir.IrEncoder
import com.universalremote.protocols.ir.IrProtocol
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs against the catalog that ships in the app. */
@RunWith(AndroidJUnit4::class)
class CatalogDatabaseTest {
    private val database = CatalogDatabase.open(ApplicationProvider.getApplicationContext())
    private val catalog = CatalogRepository(database.dao())

    @After
    fun close() = database.close()

    @Test
    fun `the shipped file matches the Room schema and has TV brands`() = runTest {
        val brands = catalog.brands(DeviceCategory.TV).map { it.name }
        assertTrue(brands.containsAll(listOf("Samsung", "LG", "Sony", "Philips", "Sharp", "Croma")))
        assertTrue(catalog.categories().any { it.category == DeviceCategory.FAN })
    }

    @Test
    fun `well-known codes survived the import`() = runTest {
        suspend fun powerCodes(brand: String) = catalog.profiles(
            DeviceCategory.TV, catalog.brands(DeviceCategory.TV).single { it.name == brand }.id,
        ).mapNotNull { p -> p.commands.firstOrNull { it.key == RemoteKey.POWER }?.signal }

        assertTrue(IrCode(IrProtocol.SAMSUNG32, 0x07, 0x02) in powerCodes("Samsung"))
        assertTrue(IrCode(IrProtocol.NEC, 0x04, 0x08) in powerCodes("LG"))
        assertTrue(IrCode(IrProtocol.SIRC12, 0x01, 0x15) in powerCodes("Sony"))
    }

    @Test
    fun `every signal can be transmitted by Android's IR service`() = runTest {
        for (category in catalog.categories().map { it.category }) {
            for (profile in catalog.profiles(category, null)) for (command in profile.commands) {
                val tx = IrEncoder.encode(command.signal)
                assertTrue("${profile.brand} ${profile.model} ${command.label}", tx.first.sumOf { it.toLong() } < 2_000_000)
                assertTrue(tx.carrierHz in 20_000..60_000)
            }
        }
    }

    @Test
    fun `nothing in the catalog claims to be verified`() = runTest {
        val statuses = catalog.categories().flatMap { catalog.profiles(it.category, null) }.map { it.status }.toSet()
        assertEquals(setOf(VerificationStatus.UNTESTED), statuses)
    }

    @Test
    fun `every source carries its licence`() = runTest {
        assertTrue(catalog.sources().all { it.license.isNotBlank() && it.url.startsWith("https://") })
    }

    @Test
    fun `search finds brands and models`() = runTest {
        assertTrue(catalog.search("sams").any { it.name == "Samsung" && it.category == DeviceCategory.TV })
        assertTrue(catalog.search("Renesa").any { it.name == "Atomberg" })
        assertEquals(emptyList<Any>(), catalog.search(" "))
    }
}
