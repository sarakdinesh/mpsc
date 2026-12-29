package com.universalremote.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeyNamesTest {
    private fun tv(name: String) = KeyNames.toKey(name, DeviceCategory.TV)

    @Test
    fun `common spellings map to the same key`() {
        for (name in listOf("Vol_up", "VOL+", "volumeUp", "KEY_VOLUMEUP", "Vol +", "VOLUME_UP")) {
            assertEquals(name, RemoteKey.VOLUME_UP, tv(name))
        }
        for (name in listOf("Vol_dn", "VOL-", "volumeDown", "Vol -")) assertEquals(name, RemoteKey.VOLUME_DOWN, tv(name))
        for (name in listOf("Ch_next", "CH+", "nextChannel")) assertEquals(name, RemoteKey.CHANNEL_UP, tv(name))
        assertEquals(RemoteKey.LAST_CHANNEL, tv("PRE-CH"))
        assertEquals(RemoteKey.PLAY_PAUSE, tv("Play/Pause"))
        assertEquals(RemoteKey.NUM_7, tv("7"))
        assertEquals(RemoteKey.HDMI_2, tv("HDMI_2"))
    }

    @Test
    fun `meaning depends on the appliance`() {
        assertEquals(RemoteKey.NUM_3, tv("3"))
        assertEquals(RemoteKey.FAN_SPEED_3, KeyNames.toKey("3", DeviceCategory.FAN))
        assertEquals(RemoteKey.FAN_SPEED_UP, KeyNames.toKey("+", DeviceCategory.FAN))
        assertEquals(RemoteKey.BRIGHTNESS_DOWN, KeyNames.toKey("Dim", DeviceCategory.LIGHT))
        assertNull(tv("+"))
    }

    @Test
    fun `unknown names are not guessed`() {
        assertNull(tv("SIMPLINK"))
        assertNull(tv(""))
        assertEquals("Google play", KeyNames.toLabel("google_play"))
        assertEquals("Ambi Light", KeyNames.toLabel("ambiLight"))
        assertEquals("Free hotkey", KeyNames.toLabel("FREE_HOTKEY"))
        assertEquals("PC HDMI", KeyNames.toLabel("PC_HDMI"))
    }
}
