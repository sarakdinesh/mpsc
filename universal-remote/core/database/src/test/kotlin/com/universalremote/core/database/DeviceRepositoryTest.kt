package com.universalremote.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.universalremote.core.database.user.DeviceRepository
import com.universalremote.core.database.user.NewButton
import com.universalremote.core.database.user.NewDevice
import com.universalremote.core.database.user.NewProfile
import com.universalremote.core.database.user.NetworkTv
import com.universalremote.core.database.user.UserDatabase
import com.universalremote.core.model.ConnectionType
import com.universalremote.core.model.DeviceCategory
import com.universalremote.core.model.RemoteKey
import com.universalremote.core.model.VerificationStatus
import com.universalremote.protocols.androidtv.ANDROID_TV_KEYS
import com.universalremote.protocols.ir.IrCode
import com.universalremote.protocols.ir.IrProtocol
import com.universalremote.protocols.ir.RawIr
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceRepositoryTest {
    private val database =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), UserDatabase::class.java).build()
    private val repository = DeviceRepository(database)

    @After
    fun close() = database.close()

    private val profile = NewProfile(
        name = "Set A",
        origin = "test",
        status = VerificationStatus.UNTESTED,
        buttons = listOf(
            NewButton(RemoteKey.POWER, "Power", IrCode(IrProtocol.NEC, 4, 8)),
            NewButton(null, "Ambilight", RawIr(38_000, listOf(100, 200, 300))),
        ),
    )

    private fun device(name: String = "TV", bridgeId: Long? = null) = NewDevice(
        name = name, category = DeviceCategory.TV, brand = "LG", model = "", room = "Bedroom",
        connection = if (bridgeId == null) ConnectionType.BUILT_IN_IR else ConnectionType.TASMOTA_IR_BRIDGE,
        bridgeId = bridgeId, profile = profile,
    )

    @Test
    fun `a saved device keeps its buttons, order and signals`() = runTest {
        val saved = repository.device(repository.create(device())).first()!!
        assertEquals("Bedroom", saved.summary.room)
        assertEquals(profile.buttons, saved.activeProfile!!.buttons.map { NewButton(it.key, it.label, it.command) })
    }

    @Test
    fun `a new code set becomes active and the old one is kept`() = runTest {
        val id = repository.create(device())
        repository.addProfile(id, profile.copy(name = "Set B"))
        var saved = repository.device(id).first()!!
        assertEquals("Set B", saved.activeProfile!!.name)
        assertEquals(2, saved.profiles.size)

        repository.activateProfile(id, saved.profiles.single { it.name == "Set A" }.id)
        saved = repository.device(id).first()!!
        assertEquals("Set A", saved.profiles.single { it.active }.name)

        // The active set can't be deleted from under the remote.
        saved.profiles.forEach { repository.deleteInactiveProfile(it.id) }
        assertEquals(listOf("Set A"), repository.device(id).first()!!.profiles.map { it.name })
    }

    @Test
    fun `verification is only what the user says`() = runTest {
        val id = repository.create(device())
        val profileId = repository.device(id).first()!!.activeProfile!!.id
        repository.setUserVerified(profileId, true)
        assertEquals(VerificationStatus.USER_VERIFIED, repository.device(id).first()!!.activeProfile!!.status)
        repository.setUserVerified(profileId, false)
        assertEquals(VerificationStatus.UNTESTED, repository.device(id).first()!!.activeProfile!!.status)
    }

    @Test
    fun `a duplicate is independent of the original`() = runTest {
        val id = repository.create(device())
        val copy = repository.duplicate(id, "TV 2")!!
        repository.delete(id)
        assertNull(repository.device(id).first())
        assertEquals(2, repository.device(copy).first()!!.activeProfile!!.buttons.size)
        assertEquals(listOf("TV 2"), repository.devices.first().map { it.name })
    }

    @Test
    fun `deleting a bridge keeps the devices that used it`() = runTest {
        val bridge = repository.addBridge("Hall", "192.168.1.9")
        val id = repository.create(device(bridgeId = bridge))
        assertEquals("192.168.1.9", repository.device(id).first()!!.bridge!!.host)
        repository.deleteBridge(bridge)
        assertNull(repository.device(id).first()!!.bridge)
        assertTrue(repository.bridges.first().isEmpty())
    }

    @Test
    fun `a Wi-Fi TV keeps its pairing and commands, and follows address changes`() = runTest {
        val tv = NetworkTv("192.168.1.20", "Living room", "ab12")
        val buttons = ANDROID_TV_KEYS.map { (key, command) -> NewButton(key, key.label, command) }
        val id = repository.create(
            device().copy(connection = ConnectionType.ANDROID_TV, tv = tv, profile = profile.copy(buttons = buttons)),
        )
        val saved = repository.device(id).first()!!
        assertEquals(tv, saved.tv)
        assertEquals(buttons, saved.activeProfile!!.buttons.map { NewButton(it.key, it.label, it.command) })

        repository.updateTvHost("other", "192.168.1.99")
        repository.updateTvHost("ab12", "192.168.1.21")
        assertEquals("192.168.1.21", repository.device(id).first()!!.tv?.host)
        assertNull(repository.device(repository.create(device())).first()!!.tv)
    }
}
