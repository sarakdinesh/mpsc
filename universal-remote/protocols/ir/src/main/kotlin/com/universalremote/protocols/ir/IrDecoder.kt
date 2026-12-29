package com.universalremote.protocols.ir

import kotlin.math.abs

/**
 * Recognises protocol frames in raw timings. Used to give captured signals their canonical form, which removes capture
 * jitter and restores the correct carrier, and to check the encoder.
 *
 * Decoding is strict: a signal is only replaced by an [IrCode] when every frame in it is that same code. Anything else
 * returns null and must be kept raw.
 */
object IrDecoder {
    /** Longer spaces separate frames. Must exceed NEC's 4.5 ms header space plus tolerance. */
    private const val FRAME_GAP = 5_800

    /** Midway between Pioneer's 61.2 ms and NEC's 68.0 ms frame. */
    private const val PIONEER_MAX_FRAME = 64_600

    fun decode(timings: List<Int>): IrCode? {
        val frames = splitFrames(timings)
        val first = frames.firstOrNull() ?: return null

        decodeSharp(frames)?.let { return it }

        val code = decodeFrame(first) ?: return null
        val rest = frames.drop(1)
        val consistent = rest.all { frame ->
            when (code.protocol) {
                IrProtocol.NEC, IrProtocol.NEC_EXT, IrProtocol.NEC42, IrProtocol.NEC42_EXT ->
                    isNecRepeat(frame) || decodeFrame(frame) == code
                IrProtocol.JVC -> decodeJvc(frame, header = false) == code || decodeFrame(frame) == code
                else -> decodeFrame(frame) == code
            }
        }
        return code.takeIf { consistent }
    }

    private fun splitFrames(timings: List<Int>): List<List<Int>> {
        val frames = mutableListOf<List<Int>>()
        var start = 0
        for (i in 1 until timings.size step 2) {
            if (timings[i] > FRAME_GAP) {
                frames += timings.subList(start, i)
                start = i + 1
            }
        }
        if (start < timings.size) frames += timings.subList(start, timings.size)
        // A frame ends on its last mark; drop a short trailing space left by some capture tools.
        return frames.map { if (it.size % 2 == 0) it.dropLast(1) else it }.filter { it.isNotEmpty() }
    }

    private fun decodeFrame(f: List<Int>): IrCode? =
        decodeNec(f) ?: decodeSamsung(f) ?: decodeKaseikyo(f) ?: decodeJvc(f, header = true)
            ?: decodeRca(f) ?: decodeSirc(f) ?: decodeRc6(f) ?: decodeRc5(f)

    private fun decodeNec(f: List<Int>): IrCode? {
        if (!header(f, 9000, 4500)) return null
        return when (f.size) {
            2 + 32 * 2 + 1 -> {
                val bits = distanceBits(f, 2, 32, 560, 560, 1690) ?: return null
                val address = (bits and 0xFFFF).toInt()
                val command = (bits shr 16).toInt() and 0xFFFF
                if (complementary(address, 8) && complementary(command, 8)) {
                    // Pioneer has the same payload but runs about 10 % faster. With complements every frame holds
                    // sixteen ones and sixteen zeros, so its length alone tells the two apart, however noisy it is.
                    val protocol = if (f.sum() < PIONEER_MAX_FRAME) IrProtocol.PIONEER else IrProtocol.NEC
                    IrCode(protocol, address and 0xFF, command and 0xFF)
                } else {
                    IrCode(IrProtocol.NEC_EXT, address, command)
                }
            }
            2 + 42 * 2 + 1 -> {
                val bits = distanceBits(f, 2, 42, 560, 560, 1690) ?: return null
                val address = (bits and 0x3FFFFFF).toInt()
                val command = (bits shr 26).toInt() and 0xFFFF
                if (complementary(address, 13) && complementary(command, 8)) {
                    IrCode(IrProtocol.NEC42, address and 0x1FFF, command and 0xFF)
                } else {
                    IrCode(IrProtocol.NEC42_EXT, address, command)
                }
            }
            else -> null
        }
    }

    private fun isNecRepeat(f: List<Int>) = f.size == 3 && near(f[0], 9000) && near(f[1], 2250) && near(f[2], 560)

    private fun decodeSamsung(f: List<Int>): IrCode? {
        if (f.size != 67 || !header(f, 4500, 4500)) return null
        val bits = distanceBits(f, 2, 32, 560, 560, 1690) ?: return null
        val address = (bits and 0xFF).toInt()
        val command = (bits shr 16).toInt() and 0xFFFF
        if ((bits shr 8 and 0xFF).toInt() != address || !complementary(command, 8)) return null
        return IrCode(IrProtocol.SAMSUNG32, address, command and 0xFF)
    }

    private fun decodeKaseikyo(f: List<Int>): IrCode? {
        if (f.size != 2 + 48 * 2 + 1 || !header(f, 3456, 1728)) return null
        val bits = distanceBits(f, 2, 48, 432, 432, 1296) ?: return null
        val b = IntArray(6) { (bits shr (8 * it)).toInt() and 0xFF }
        val parity = (b[0] xor b[1]).let { (it and 0xF) xor (it shr 4) }
        if (b[2] and 0xF != parity || b[2] xor b[3] xor b[4] != b[5]) return null
        val vendor = b[0] or (b[1] shl 8)
        val address = ((b[4] shr 6) shl 24) or (vendor shl 8) or ((b[2] shr 4) shl 4) or (b[3] and 0xF)
        return IrCode(IrProtocol.KASEIKYO, address, (b[3] shr 4) or ((b[4] and 0x3F) shl 4))
    }

    private fun decodeJvc(f: List<Int>, header: Boolean): IrCode? {
        val offset = if (header) 2 else 0
        if (f.size != offset + 16 * 2 + 1 || header && !header(f, 8400, 4200)) return null
        val bits = distanceBits(f, offset, 16, 526, 526, 1578)?.toInt() ?: return null
        return IrCode(IrProtocol.JVC, bits and 0xFF, bits shr 8)
    }

    private fun decodeRca(f: List<Int>): IrCode? {
        if (f.size != 2 + 24 * 2 + 1 || !header(f, 4000, 4000)) return null
        val bits = distanceBits(f, 2, 24, 500, 1000, 2000)?.toInt() ?: return null
        if (!complementary(bits, 12)) return null
        return IrCode(IrProtocol.RCA, bits and 0xF, bits shr 4 and 0xFF)
    }

    private fun decodeSirc(f: List<Int>): IrCode? {
        if (!header(f, 2400, 600)) return null
        val (protocol, count) = when (f.size) {
            2 + 12 * 2 - 1 -> IrProtocol.SIRC12 to 12
            2 + 15 * 2 - 1 -> IrProtocol.SIRC15 to 15
            2 + 20 * 2 - 1 -> IrProtocol.SIRC20 to 20
            else -> return null
        }
        var bits = 0
        for (i in 0 until count) {
            val mark = f[2 + i * 2]
            when {
                near(mark, 1200) -> bits = bits or (1 shl i)
                !near(mark, 600) -> return null
            }
            if (i < count - 1 && !near(f[3 + i * 2], 600)) return null
        }
        return IrCode(protocol, address = bits shr 7, command = bits and 0x7F)
    }

    private fun decodeRc5(f: List<Int>): IrCode? {
        // Rebuild the half-bit levels; the first bit's leading space is invisible.
        val levels = halfBits(f, 889, leadingSpace = true) ?: return null
        if (levels.size !in 27..28) return null
        val bits = manchester(levels + List(28 - levels.size) { false }, oneIsMarkFirst = false) ?: return null
        if (!bits[0]) return null
        val address = bits.subList(3, 8).toInt()
        val command = bits.subList(8, 14).toInt() or (if (bits[1]) 0 else 0x40)
        return IrCode(IrProtocol.RC5, address, command)
    }

    private fun decodeRc6(f: List<Int>): IrCode? {
        if (!header(f, 2666, 889)) return null
        val levels = halfBits(f.drop(2), 444, leadingSpace = false) ?: return null
        // 1 start + 3 mode + double-width toggle + 16 data bits = 44 halves; a trailing space half is invisible.
        if (levels.size !in 43..44) return null
        val full = levels + List(44 - levels.size) { false }
        if (full[8] != full[9] || full[10] != full[11] || full[8] == full[10]) return null
        val bits = manchester(full.subList(0, 8) + full.subList(12, 44), oneIsMarkFirst = true) ?: return null
        if (!bits[0] || bits[1] || bits[2] || bits[3]) return null
        return IrCode(IrProtocol.RC6, bits.subList(4, 12).toInt(), bits.subList(12, 20).toInt())
    }

    /** Sharp and Denon send the command twice, the second time inverted, so both frames are needed. */
    private fun decodeSharp(frames: List<List<Int>>): IrCode? {
        if (frames.size < 2 || frames.any { it.size != 31 }) return null
        val words = frames.map { distanceBits(it, 0, 15, 264, 792, 1848, tolerance = 0.3)?.toInt() ?: return null }
        val normal = words.firstOrNull { it shr 13 == 0b01 || it shr 13 == 0b00 } ?: return null
        val inverted = normal xor (0x3FF shl 5)
        if (words.any { it != normal && it != inverted } || inverted !in words) return null
        val protocol = if (normal shr 13 == 0b01) IrProtocol.SHARP else IrProtocol.DENON
        return IrCode(protocol, normal and 0x1F, normal shr 5 and 0xFF)
    }

    private fun header(f: List<Int>, mark: Int, space: Int) = f.size > 2 && near(f[0], mark) && near(f[1], space)

    private fun distanceBits(
        f: List<Int>, offset: Int, count: Int, mark: Int, zero: Int, one: Int, tolerance: Double = 0.25,
    ): Long? {
        var bits = 0L
        for (i in 0 until count) {
            // Receivers stretch marks and shrink spaces by up to ~150 µs, so marks get an absolute allowance too.
            if (abs(f[offset + i * 2] - mark) > maxOf(mark * tolerance, 200.0)) return null
            val space = f[offset + i * 2 + 1]
            when {
                abs(space - one) <= maxOf(one * tolerance, 200.0) -> bits = bits or (1L shl i)
                abs(space - zero) > maxOf(zero * tolerance, 200.0) -> return null
            }
        }
        if (abs(f[offset + count * 2] - mark) > maxOf(mark * tolerance, 200.0)) return null
        return bits
    }

    private fun halfBits(durations: List<Int>, half: Int, leadingSpace: Boolean): List<Boolean>? {
        val levels = mutableListOf<Boolean>()
        if (leadingSpace) levels += false
        durations.forEachIndexed { i, d ->
            val halves = (d + half / 2) / half
            if (halves !in 1..3 || abs(d - halves * half) > half * 0.35) return null
            repeat(halves) { levels += i % 2 == 0 }
        }
        return levels
    }

    private fun manchester(levels: List<Boolean>, oneIsMarkFirst: Boolean): List<Boolean>? =
        levels.chunked(2).map { (a, b) ->
            if (a == b) return null
            a == oneIsMarkFirst
        }

    private fun List<Boolean>.toInt() = fold(0) { acc, bit -> (acc shl 1) or (if (bit) 1 else 0) }

    /** True when the upper [bits] bits are the complement of the lower [bits] bits. */
    private fun complementary(value: Int, bits: Int): Boolean {
        val mask = (1 shl bits) - 1
        return (value and mask) xor (value shr bits and mask) == mask
    }

    private fun near(actual: Int, expected: Int, tolerance: Double = 0.25) =
        abs(actual - expected) <= expected * tolerance
}
