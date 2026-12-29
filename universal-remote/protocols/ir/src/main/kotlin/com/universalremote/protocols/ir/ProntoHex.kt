package com.universalremote.protocols.ir

import kotlin.math.roundToInt

/** Learned-signal Pronto Hex (type 0000), the most common way IR codes are published in manuals and forums. */
object ProntoHex {
    private const val TICK = 0.241246

    fun parse(text: String): RawIr {
        val words = text.trim().split(Regex("\\s+")).map {
            it.toIntOrNull(16) ?: throw IllegalArgumentException("\"$it\" is not a hex number")
        }
        require(words.size > 4) { "The code is too short" }
        require(words[0] == 0) { "Only learned Pronto codes (starting with 0000) are supported" }
        require(words[1] > 0) { "The code has no carrier frequency" }
        val pairs = words[2] + words[3]
        require(words.size == 4 + pairs * 2) { "Expected ${4 + pairs * 2} numbers but found ${words.size}" }

        val period = words[1] * TICK
        val once = words.subList(4, 4 + words[2] * 2)
        val repeat = words.subList(4 + words[2] * 2, words.size)
        val timings = (once.ifEmpty { repeat }).map { (it * period).roundToInt().coerceAtLeast(1) }
        return RawIr((1_000_000 / period).roundToInt(), timings)
    }
}
