package com.universalremote.protocols.ir

/**
 * Supported protocols and their field layouts. Layouts follow the widely used Flipper `.ir` convention where one
 * exists, so imported files need no translation.
 */
enum class IrProtocol(
    val displayName: String,
    val carrierHz: Int,
    val maxAddress: Int,
    val maxCommand: Int,
) {
    /** 8-bit address and command, each followed by its complement. */
    NEC("NEC", 38_000, 0xFF, 0xFF),

    /** NEC framing with a free 16-bit address and 16-bit command (low byte is sent first, no implied complement). */
    NEC_EXT("Extended NEC", 38_000, 0xFFFF, 0xFFFF),

    /** 13-bit address and 8-bit command, each followed by its complement. */
    NEC42("NEC-42", 38_000, 0x1FFF, 0xFF),

    /** 42-bit NEC framing with a free 26-bit address and 16-bit command. */
    NEC42_EXT("Extended NEC-42", 38_000, 0x3FFFFFF, 0xFFFF),

    /** 8-bit address sent twice, 8-bit command followed by its complement. */
    SAMSUNG32("Samsung", 38_000, 0xFF, 0xFF),

    /** 5-bit address, 7-bit command. Command bit 6 is carried, inverted, in the second start bit (RC5X). */
    RC5("RC5", 36_000, 0x1F, 0x7F),

    /** Mode 0: 8-bit address, 8-bit command. */
    RC6("RC6", 36_000, 0xFF, 0xFF),

    /** 7-bit command with a 5, 8 or 13-bit address. */
    SIRC12("Sony SIRC-12", 40_000, 0x1F, 0x7F),
    SIRC15("Sony SIRC-15", 40_000, 0xFF, 0x7F),
    SIRC20("Sony SIRC-20", 40_000, 0x1FFF, 0x7F),

    /** Panasonic/Kaseikyo 48-bit. Address = id(2) | vendor(16) | genre1(4) | genre2(4); command is 10 bits. */
    KASEIKYO("Panasonic Kaseikyo", 37_000, 0x3FFFFFF, 0x3FF),

    /** 4-bit address, 8-bit command, then their complement. Fields hold the bits in transmission order, first bit lowest. */
    RCA("RCA", 56_000, 0xF, 0xFF),

    /** NEC-like payload with Pioneer's 40 kHz carrier and timings; always sent twice. */
    PIONEER("Pioneer", 40_000, 0xFF, 0xFF),

    /** 5-bit address, 8-bit command; the frame is followed by a copy with the command inverted. */
    SHARP("Sharp", 38_000, 0x1F, 0xFF),

    /** Sharp framing with Denon's extension bits. */
    DENON("Denon", 38_000, 0x1F, 0xFF),

    /** 8-bit address, 8-bit command; the header is only sent once per press. */
    JVC("JVC", 38_000, 0xFF, 0xFF),
}
