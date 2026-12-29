package com.universalremote.core.hardware

import com.universalremote.core.database.user.NetworkTv
import com.universalremote.core.model.CommandError
import com.universalremote.core.model.CommandResult
import com.universalremote.core.model.ControllerState
import com.universalremote.protocols.androidtv.AndroidTvConnection
import com.universalremote.protocols.androidtv.AndroidTvPairing
import com.universalremote.protocols.androidtv.FakeAndroidTv
import com.universalremote.protocols.androidtv.TvCommand
import com.universalremote.protocols.androidtv.TvException
import com.universalremote.protocols.androidtv.TvIdentity
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidTvControllerTest {
    private val tv = FakeAndroidTv()
    private val phone = TvIdentity.create()
    private val volumeUp = TvCommand.Key(24)
    private val moves = mutableListOf<String>()
    private var opened = 0

    @After
    fun stop() = tv.close()

    /** "old" is an address nobody answers at and "new" is the fake TV. */
    private suspend fun openAt(host: String, identity: TvIdentity, fingerprint: String?): AndroidTvConnection {
        opened++
        if (host != "new") throw TvException.Unreachable()
        return AndroidTvConnection.open("127.0.0.1", identity, fingerprint, tv.remotePort)
    }

    private fun controller(host: String, fingerprint: String, foundAt: List<String> = listOf("other", "new")) =
        AndroidTvController(NetworkTv(host, "", fingerprint), { phone }, { foundAt }, { moves += it }, ::openAt)

    private suspend fun pair(): String {
        AndroidTvPairing.start("127.0.0.1", phone, "Phone", tv.pairingPort).finish(tv.readCode())
        return openAt("new", phone, null).run { close(); fingerprint }.also { opened = 0 }
    }

    private fun received() = tv.received.poll(5, TimeUnit.SECONDS)

    @Test
    fun `keeps one connection for several presses and reconnects after a disconnect`() = runBlocking {
        val controller = controller("new", pair())
        repeat(3) { assertEquals(CommandResult.Sent, controller.press(volumeUp)) }
        assertEquals(1, opened)
        assertEquals(ControllerState.READY, controller.state.value)
        controller.disconnect()
        assertEquals(CommandResult.Sent, controller.press(volumeUp))
        assertEquals(2, opened)
        repeat(4) { assertEquals(volumeUp, received()) }
        controller.disconnect()
    }

    @Test
    fun `finds a TV that got a new address and remembers it`() = runBlocking {
        val controller = controller("old", pair())
        assertNull(controller.connect())
        assertEquals(listOf("new"), moves)
        controller.disconnect()
    }

    @Test
    fun `reports a TV that can't be found`() = runBlocking {
        val controller = controller("old", "00", foundAt = emptyList())
        val error = controller.connect() as CommandError.Tv
        assertEquals(false, error.needsPairing)
        assertEquals(ControllerState.UNAVAILABLE, controller.state.value)
    }

    @Test
    fun `asks for pairing when the TV doesn't know this phone`() = runBlocking {
        val error = controller("new", tv.fingerprint, foundAt = emptyList()).connect() as CommandError.Tv
        assertTrue(error.needsPairing)
    }

    @Test
    fun `holding a key repeats it until it's released`() = runBlocking {
        val controller = controller("new", pair())
        val held = launch(Dispatchers.Default) { controller.hold(volumeUp) }
        repeat(3) { assertEquals(volumeUp, received()) }
        held.cancel()
        held.join()
        delay(100)
        tv.received.clear()
        delay(400)
        assertTrue(tv.received.isEmpty())
        controller.disconnect()
    }

    @Test
    fun `a search covers the whole home network except this phone`() {
        val hosts = AndroidTvDiscovery.neighbours("192.168.29.7")
        assertEquals(253, hosts.size)
        assertEquals("192.168.29.1", hosts.first())
        assertEquals("192.168.29.254", hosts.last())
        assertTrue("192.168.29.7" !in hosts)
    }
}
