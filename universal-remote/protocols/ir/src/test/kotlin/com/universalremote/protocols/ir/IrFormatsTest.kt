package com.universalremote.protocols.ir

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class IrFormatsTest {
    private val file = """
        Filetype: IR signals file
        Version: 1
        #
        name: Power
        type: parsed
        protocol: NECext
        address: 00 BF 00 00
        command: 0D F2 00 00
        #
        name: Learned
        type: raw
        frequency: 38000
        duty_cycle: 0.330000
        data: 9000 4500 560
        #
        name: Alien
        type: parsed
        protocol: Nope
        address: 00 00 00 00
        command: 00 00 00 00
    """.trimIndent()

    @Test
    fun `parses codes and raw signals and reports what it can't send`() {
        val result = FlipperIrFile.parse(file.replace("\n", "\r\n"))
        assertEquals(
            listOf(
                FlipperIrFile.Button("Power", IrCode(IrProtocol.NEC_EXT, 0xBF00, 0xF20D)),
                FlipperIrFile.Button("Learned", RawIr(38_000, listOf(9000, 4500, 560))),
            ),
            result.buttons,
        )
        assertEquals(listOf("Alien"), result.skipped)
    }

    @Test
    fun `out of range fields are skipped, not truncated`() {
        val bad = "Filetype: IR signals file\nname: X\ntype: parsed\nprotocol: NEC\naddress: 01 02 00 00\ncommand: 01 00 00 00"
        assertEquals(listOf("X"), FlipperIrFile.parse(bad).skipped)
    }

    @Test
    fun `writing and reading back preserves every protocol`() {
        val buttons = IrProtocol.entries.map { FlipperIrFile.Button(it.name, IrCode(it, 3, it.maxCommand / 3)) }
        val readBack = FlipperIrFile.parse(FlipperIrFile.write(buttons)).buttons.map {
            it.copy(signal = (it.signal as? RawIr)?.let { raw -> IrDecoder.decode(raw.timings) } ?: it.signal)
        }
        assertEquals(buttons, readBack)
    }

    @Test
    fun `RC5X implies the seventh command bit`() {
        val rc5x = "Filetype: IR signals file\nname: X\ntype: parsed\nprotocol: RC5X\naddress: 13 00 00 00\ncommand: 10 00 00 00"
        val buttons = FlipperIrFile.parse(rc5x).buttons
        assertEquals(IrCode(IrProtocol.RC5, 0x13, 0x50), buttons.single().signal)
        assertEquals(true, FlipperIrFile.write(buttons).contains("command: 10 00 00 00"))
    }

    @Test
    fun `rejects other files`() {
        assertThrows(FlipperIrFile.FormatException::class.java) { FlipperIrFile.parse("hello") }
        assertThrows(FlipperIrFile.FormatException::class.java) { FlipperIrFile.parse("") }
    }

    @Test
    fun `parses Pronto hex`() {
        // Two pairs, one-time sequence, 0x6D -> ~38 kHz
        val raw = ProntoHex.parse("0000 006D 0002 0000 0157 00AC 0016 0016")
        assertEquals(38_029, raw.carrierHz)
        assertEquals(listOf(9019, 4523, 579, 579), raw.timings)
    }

    @Test
    fun `rejects malformed Pronto hex`() {
        for (bad in listOf("", "0100 006D 0001 0000 0001 0001", "0000 006D 0002 0000 0157 00AC", "0000 zz 0 0 0")) {
            assertThrows(IllegalArgumentException::class.java) { ProntoHex.parse(bad) }
        }
    }
}
