package com.universalremote.core.hardware

import java.io.File
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TvIdentityStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class XorBox(private val key: Int) : SecretBox {
        override fun seal(secret: ByteArray) = secret.map { (it.toInt() xor key).toByte() }.toByteArray()
        override fun open(sealed: ByteArray) = seal(sealed)
    }

    @Test
    fun `the identity survives a restart and its key is not stored in the clear`() = runBlocking {
        val first = TvIdentityStore(folder.root, XorBox(0x55)).get()
        val second = TvIdentityStore(folder.root, XorBox(0x55)).get()
        assertEquals(first.certificate, second.certificate)
        assertArrayEquals(first.privateKey.encoded, second.privateKey.encoded)
        val stored = Base64.getEncoder().encodeToString(File(folder.root, "tv_identity").readBytes())
        val key = first.privateKey.encoded
        // Any alignment of the key inside the file would show up in one of the three encodings.
        assertFalse((0..2).any { Base64.getEncoder().encodeToString(key.copyOfRange(it, it + 300)) in stored })
    }

    @Test
    fun `an unreadable identity is replaced`() = runBlocking {
        val first = TvIdentityStore(folder.root, XorBox(0x55)).get()
        val second = TvIdentityStore(folder.root, XorBox(0x11)).get()
        assertNotEquals(first.certificate, second.certificate)
        assertEquals(second.certificate, TvIdentityStore(folder.root, XorBox(0x11)).get().certificate)
    }
}
