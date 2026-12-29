package com.universalremote.protocols.ir

/** Turns codes into timings. Pure and stateless; the caller owns the RC5/RC6 toggle bit. */
object IrEncoder {
    /** Gap appended to raw captures, which usually end on a mark. */
    private const val RAW_TRAILING_GAP = 40_000

    /**
     * @param toggle flips on every new press for RC5/RC6 so the receiver can tell a second press from a held button.
     *   Other protocols ignore it.
     */
    fun encode(signal: IrSignal, toggle: Boolean = false): IrTransmission = when (signal) {
        is RawIr -> {
            val timings = signal.timings.toIntArray()
            val padded = if (timings.size % 2 == 0) timings else timings + RAW_TRAILING_GAP
            IrTransmission(signal.carrierHz, padded, padded)
        }
        is IrCode -> encodeCode(signal, toggle)
    }

    private fun encodeCode(code: IrCode, toggle: Boolean): IrTransmission {
        val a = code.address.toLong()
        val c = code.command.toLong()
        fun tx(first: IntArray, repeat: IntArray = first) = IrTransmission(code.carrierHz, first, repeat)

        return when (code.protocol) {
            IrProtocol.NEC -> tx(nec(a or (inv(a, 8) shl 8) or (c shl 16) or (inv(c, 8) shl 24), 32), necRepeat)
            IrProtocol.NEC_EXT -> tx(nec(a or (c shl 16), 32), necRepeat)
            IrProtocol.NEC42 -> tx(nec(a or (inv(a, 13) shl 13) or (c shl 26) or (inv(c, 8) shl 34), 42), necRepeat)
            IrProtocol.NEC42_EXT -> tx(nec(a or (c shl 26), 42), necRepeat)
            IrProtocol.SAMSUNG32 -> tx(
                pulses {
                    mark(4500); space(4500)
                    distanceBits(a or (a shl 8) or (c shl 16) or (inv(c, 8) shl 24), 32, 560, 560, 1690)
                    mark(560)
                    gapUntil(108_000)
                },
            )
            IrProtocol.RC5 -> tx(rc5(code, toggle))
            IrProtocol.RC6 -> tx(rc6(code, toggle))
            IrProtocol.SIRC12 -> sirc(code, addressBits = 5)
            IrProtocol.SIRC15 -> sirc(code, addressBits = 8)
            IrProtocol.SIRC20 -> sirc(code, addressBits = 13)
            IrProtocol.KASEIKYO -> tx(kaseikyo(code))
            IrProtocol.RCA -> tx(
                pulses {
                    mark(4000); space(4000)
                    val payload = a or (c shl 4)
                    distanceBits(payload or (inv(payload, 12) shl 12), 24, 500, 1000, 2000)
                    mark(500)
                    space(8000)
                },
            )
            IrProtocol.PIONEER -> {
                val frame = pulses {
                    mark(8500); space(4225)
                    distanceBits(a or (inv(a, 8) shl 8) or (c shl 16) or (inv(c, 8) shl 24), 32, 500, 500, 1500)
                    mark(500)
                    space(26_000)
                }
                tx(frame + frame, frame)
            }
            IrProtocol.SHARP -> tx(sharp(code, extension = 0b01))
            IrProtocol.DENON -> tx(sharp(code, extension = 0b00))
            IrProtocol.JVC -> {
                fun PulseBuilder.payload() {
                    distanceBits(a or (c shl 8), 16, 526, 526, 1578)
                    mark(526)
                }
                val body = pulses { payload(); gapUntil(46_000) }
                val withHeader = pulses { mark(8400); space(4200); payload(); gapUntil(59_000) }
                // One press is sent as header + frame + frame, as the original remotes do.
                tx(withHeader + body, body)
            }
        }
    }

    private val necRepeat = pulses { mark(9000); space(2250); mark(560); gapUntil(NEC_PERIOD) }

    private fun nec(bits: Long, count: Int) = pulses {
        mark(9000); space(4500)
        distanceBits(bits, count, 560, 560, 1690)
        mark(560)
        gapUntil(NEC_PERIOD)
    }

    private fun kaseikyo(code: IrCode) = pulses {
        val vendor = code.address shr 8 and 0xFFFF
        val b0 = vendor and 0xFF
        val b1 = vendor shr 8
        val parity = (b0 xor b1).let { (it and 0xF) xor (it shr 4) }
        val b2 = parity or ((code.address shr 4 and 0xF) shl 4)
        val b3 = (code.address and 0xF) or ((code.command and 0xF) shl 4)
        val b4 = ((code.address shr 24 and 0x3) shl 6) or (code.command shr 4)
        val b5 = b2 xor b3 xor b4
        mark(3456); space(1728)
        listOf(b0, b1, b2, b3, b4, b5).forEach { distanceBits(it.toLong(), 8, 432, 432, 1296) }
        mark(432)
        gapUntil(130_000)
    }

    private fun sirc(code: IrCode, addressBits: Int): IrTransmission {
        val bits = code.command.toLong() or (code.address.toLong() shl 7)
        val frame = pulses {
            mark(2400); space(600)
            for (i in 0 until 7 + addressBits) {
                mark(if (bits shr i and 1L == 1L) 1200 else 600)
                space(600)
            }
            gapUntil(45_000, minGap = 6000)
        }
        // Sony receivers require at least three identical frames per press.
        return IrTransmission(code.carrierHz, frame + frame + frame, frame)
    }

    private fun rc5(code: IrCode, toggle: Boolean) = pulses {
        fun bit(one: Boolean) {
            if (one) { space(889); mark(889) } else { mark(889); space(889) }
        }
        bit(true)
        bit(code.command and 0x40 == 0)
        bit(toggle)
        for (i in 4 downTo 0) bit(code.address shr i and 1 == 1)
        for (i in 5 downTo 0) bit(code.command shr i and 1 == 1)
        gapUntil(113_778)
    }

    private fun rc6(code: IrCode, toggle: Boolean) = pulses {
        fun bit(one: Boolean, half: Int = 444) {
            if (one) { mark(half); space(half) } else { space(half); mark(half) }
        }
        mark(2666); space(889)
        bit(true)
        repeat(3) { bit(false) }
        bit(toggle, half = 889)
        for (i in 7 downTo 0) bit(code.address shr i and 1 == 1)
        for (i in 7 downTo 0) bit(code.command shr i and 1 == 1)
        gapUntil(106_667)
    }

    private fun sharp(code: IrCode, extension: Int) = pulses {
        fun frame(command: Int, ext: Int) {
            distanceBits(code.address.toLong(), 5, 264, 792, 1848)
            distanceBits(command.toLong(), 8, 264, 792, 1848)
            distanceBits(ext.toLong(), 2, 264, 792, 1848)
            mark(264)
            space(43_560)
        }
        frame(code.command, extension)
        frame(code.command xor 0xFF, extension xor 0b11)
    }

    private fun PulseBuilder.distanceBits(bits: Long, count: Int, mark: Int, zero: Int, one: Int) {
        for (i in 0 until count) {
            mark(mark)
            space(if (bits shr i and 1L == 1L) one else zero)
        }
    }

    private fun inv(value: Long, bits: Int): Long = value.inv() and ((1L shl bits) - 1)

    private const val NEC_PERIOD = 108_000
}
