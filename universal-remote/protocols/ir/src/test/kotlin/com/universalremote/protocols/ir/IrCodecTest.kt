package com.universalremote.protocols.ir

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IrCodecTest {
    private fun IntArray.bits(offset: Int, count: Int, threshold: Int) =
        (0 until count).joinToString("") { if (this[offset + it * 2 + 1] > threshold) "1" else "0" }

    @Test
    fun `NEC sends LSB first with complements`() {
        // LG TV power: address 0x04, command 0x08 -> widely published as 0x20DF10EF
        val tx = IrEncoder.encode(IrCode(IrProtocol.NEC, 0x04, 0x08))
        assertEquals(38_000, tx.carrierHz)
        assertEquals(listOf(9000, 4500), tx.first.take(2))
        assertEquals(0x20DF10EF.toString(2).padStart(32, '0'), tx.first.bits(2, 32, 1000))
        assertEquals(108_000, tx.first.sum())
        assertEquals(listOf(9000, 2250, 560), tx.repeat.take(3))
        assertEquals(108_000, tx.repeat.sum())
    }

    @Test
    fun `Samsung matches the published power code`() {
        // Samsung TV power, widely published as 0xE0E040BF
        val tx = IrEncoder.encode(IrCode(IrProtocol.SAMSUNG32, 0x07, 0x02))
        assertEquals(listOf(4500, 4500), tx.first.take(2))
        assertEquals(0xE0E040BF.toString(2), tx.first.bits(2, 32, 1000))
    }

    @Test
    fun `SIRC matches the published power code and is sent three times`() {
        // Sony TV power, widely published as 0xA90 (12 bits)
        val tx = IrEncoder.encode(IrCode(IrProtocol.SIRC12, 1, 0x15))
        assertEquals(40_000, tx.carrierHz)
        val marks = (0 until 12).joinToString("") { if (tx.first[2 + it * 2] == 1200) "1" else "0" }
        assertEquals(0xA90.toString(2), marks)
        assertEquals(3 * 45_000, tx.first.sum())
        assertEquals(45_000, tx.repeat.sum())
    }

    @Test
    fun `Kaseikyo matches the published Panasonic power code`() {
        // Panasonic TV power, widely published as address 0x4004, data 0x0100BCBD
        val tx = IrEncoder.encode(IrCode(IrProtocol.KASEIKYO, 0x200280, 0x3D0))
        assertEquals("400401" + "00BCBD", tx.first.bits(2, 48, 800).toLong(2).toString(16).padStart(12, '0').uppercase())
    }

    @Test
    fun `RC5 toggles between presses and carries command bit 6 in the second start bit`() {
        val code = IrCode(IrProtocol.RC5, 0, 12)
        val a = IrEncoder.encode(code, toggle = false).first
        val b = IrEncoder.encode(code, toggle = true).first
        assertNotEquals(a.toList(), b.toList())
        assertEquals(code, IrDecoder.decode(a.toList()))
        assertEquals(code, IrDecoder.decode(b.toList()))
        // S1=1 S2=1 T=0 A=00000 C=001100
        assertEquals(listOf(889, 889, 1778, 889, 889, 889, 889), a.take(7))
        assertEquals(113_778, a.sum())
    }

    @Test
    fun `every protocol survives an encode-decode round trip across its field range`() {
        for (protocol in IrProtocol.entries) {
            for (address in samples(protocol.maxAddress)) for (command in samples(protocol.maxCommand)) {
                val code = IrCode(protocol, address, command)
                for (toggle in listOf(false, true)) {
                    val tx = IrEncoder.encode(code, toggle)
                    assertTrue(tx.first.all { it > 0 })
                    val decoded = IrDecoder.decode(tx.first.toList())
                    assertEquals(canonical(code), decoded)
                }
            }
        }
    }

    @Test
    fun `decoder tolerates receiver jitter`() {
        for (protocol in IrProtocol.entries) {
            val code = IrCode(protocol, protocol.maxAddress / 3, protocol.maxCommand / 3)
            val jittered = IrEncoder.encode(code).first.mapIndexed { i, t -> if (i % 2 == 0) t + 60 else t - 60 }
            assertEquals(code, IrDecoder.decode(jittered))
        }
    }

    @Test
    fun `different frames are not collapsed into one code`() {
        val one = IrEncoder.encode(IrCode(IrProtocol.NEC, 1, 2)).first.toList()
        val two = IrEncoder.encode(IrCode(IrProtocol.NEC, 1, 3)).first.toList()
        assertNull(IrDecoder.decode(one + two))
        assertEquals(IrCode(IrProtocol.NEC, 1, 2), IrDecoder.decode(one + one))
    }

    @Test
    fun `corrupt Kaseikyo parity is rejected`() {
        val timings = IrEncoder.encode(IrCode(IrProtocol.KASEIKYO, 0x200280, 0x3D0)).first.toMutableList()
        val lastBitSpace = 2 + 47 * 2 + 1
        timings[lastBitSpace] = if (timings[lastBitSpace] > 800) 432 else 1296
        assertNull(IrDecoder.decode(timings))
    }

    @Test
    fun `raw signals get a trailing gap`() {
        val tx = IrEncoder.encode(RawIr(38_000, listOf(100, 200, 300)))
        assertArrayEquals(intArrayOf(100, 200, 300, 40_000), tx.first)
    }

    @Test
    fun `out of range fields are refused`() {
        assertTrue(runCatching { IrCode(IrProtocol.RC5, 32, 0) }.isFailure)
        assertTrue(runCatching { IrCode(IrProtocol.NEC, 0, 256) }.isFailure)
        assertTrue(runCatching { RawIr(38_000, listOf(1, -1)) }.isFailure)
        assertTrue(runCatching { RawIr(455_000, listOf(1, 1)) }.isFailure)
    }

    private fun samples(max: Int) = listOf(0, 1, max / 3, max / 2, max - 1, max, 0x55555555 and max).distinct()

    /** Free-form NEC variants whose fields happen to be complementary are the same signal as their strict variant. */
    private fun canonical(code: IrCode): IrCode {
        fun strict(value: Int, bits: Int): Boolean {
            val mask = (1 shl bits) - 1
            return (value and mask) xor (value shr bits) == mask
        }
        return when {
            code.protocol == IrProtocol.NEC_EXT && strict(code.address, 8) && strict(code.command, 8) ->
                IrCode(IrProtocol.NEC, code.address and 0xFF, code.command and 0xFF)
            code.protocol == IrProtocol.NEC42_EXT && strict(code.address, 13) && strict(code.command, 8) ->
                IrCode(IrProtocol.NEC42, code.address and 0x1FFF, code.command and 0xFF)
            else -> code
        }
    }
}
