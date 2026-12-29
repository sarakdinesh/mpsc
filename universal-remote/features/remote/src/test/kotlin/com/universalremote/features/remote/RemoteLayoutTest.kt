package com.universalremote.features.remote

import com.universalremote.core.database.user.RemoteButton
import com.universalremote.core.model.RemoteKey
import com.universalremote.protocols.ir.IrCode
import com.universalremote.protocols.ir.IrProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteLayoutTest {
    private var nextId = 1L

    private fun button(key: RemoteKey?, label: String = key?.label.orEmpty(), favorite: Boolean = false) =
        RemoteButton(nextId++, key, label, favorite, IrCode(IrProtocol.NEC, 1, 1))

    private fun RemoteLayout.all() = top + listOfNotNull(dpad?.up, dpad?.down, dpad?.left, dpad?.right, dpad?.ok) +
        listOfNotNull(volume, channel, fanSpeed, brightness).flatMap { listOfNotNull(it.up, it.down) } +
        menu + numbers + media + apps + colors + fan + light + inputs + pictureAndSound + channelExtras + more

    @Test
    fun `every button is placed exactly once`() {
        val buttons = RemoteKey.entries.map { button(it) } + button(null, "Ambilight") + button(null, "Freeze")
        val placed = RemoteLayout(buttons).all()
        assertEquals(buttons.map { it.id }.sorted(), placed.map { it.id }.sorted())
    }

    @Test
    fun `controls without a code don't exist`() {
        val layout = RemoteLayout(listOf(button(RemoteKey.POWER), button(RemoteKey.VOLUME_UP)))
        assertNull(layout.dpad)
        assertNull(layout.channel)
        assertNull(layout.volume!!.down)
        assertTrue(layout.numbers.isEmpty())
    }

    @Test
    fun `an OK key without arrows is still reachable`() {
        val layout = RemoteLayout(listOf(button(RemoteKey.OK)))
        assertNull(layout.dpad)
        assertEquals(1, layout.all().size)
    }

    @Test
    fun `digits are in dial-pad order`() {
        val layout = RemoteLayout(RemoteKey.DIGITS.map { button(it) })
        assertEquals(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), layout.numbers.map { it.label })
    }
}
