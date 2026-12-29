package com.universalremote.protocols.ir

/** Reader and writer for the plain-text `.ir` remote format used by the community IR databases. */
object FlipperIrFile {
    data class Button(val name: String, val signal: IrSignal)

    /** @property skipped names of buttons that use a protocol or value this app can't send */
    data class Result(val buttons: List<Button>, val skipped: List<String>)

    class FormatException(message: String) : Exception(message)

    private val protocolNames = mapOf(
        "NEC" to IrProtocol.NEC,
        "NECext" to IrProtocol.NEC_EXT,
        "NEC42" to IrProtocol.NEC42,
        "NEC42ext" to IrProtocol.NEC42_EXT,
        "Samsung32" to IrProtocol.SAMSUNG32,
        "RC5" to IrProtocol.RC5,
        "RC5X" to IrProtocol.RC5,
        "RC6" to IrProtocol.RC6,
        "SIRC" to IrProtocol.SIRC12,
        "SIRC15" to IrProtocol.SIRC15,
        "SIRC20" to IrProtocol.SIRC20,
        "Kaseikyo" to IrProtocol.KASEIKYO,
        "RCA" to IrProtocol.RCA,
        "Pioneer" to IrProtocol.PIONEER,
    )

    /** Other tools write the same format with their own name in the header ("Filetype: Bruce IR File"). */
    private val header = Regex("^Filetype:.*\\bIR\\b", RegexOption.IGNORE_CASE)

    fun parse(text: String): Result {
        val lines = text.lineSequence().map { it.trim('\uFEFF', ' ', '\t', '\r') }.filter { it.isNotEmpty() }
        val iterator = lines.iterator()
        if (!iterator.hasNext() || !header.containsMatchIn(iterator.next())) {
            throw FormatException("This is not an IR remote file")
        }

        val buttons = mutableListOf<Button>()
        val skipped = mutableListOf<String>()
        var fields = mutableMapOf<String, String>()

        fun flush() {
            val name = fields["name"]
            if (name != null) {
                val signal = runCatching { toSignal(fields) }.getOrNull()
                if (signal != null) buttons += Button(name, signal) else skipped += name
            }
            fields = mutableMapOf()
        }

        for (line in iterator) {
            if (line.startsWith("#")) continue
            val key = line.substringBefore(':', "").trim().lowercase()
            if (key.isEmpty()) continue
            if (key == "name") flush()
            fields[key] = line.substringAfter(':').trim()
        }
        flush()
        return Result(buttons, skipped)
    }

    private fun toSignal(fields: Map<String, String>): IrSignal? = when (fields["type"]?.lowercase()) {
        "parsed" -> {
            val name = fields["protocol"]
            val protocol = protocolNames.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
            protocol?.let {
                val address = littleEndian(fields.getValue("address"))
                val command = littleEndian(fields.getValue("command"))
                // The format stores six command bits for RC5X; the name itself implies the seventh.
                val fullCommand = if (name.equals("RC5X", ignoreCase = true)) command or 0x40 else command
                // Fields wider than the protocol mean the file is wrong; refuse rather than guess which bits matter.
                IrCode(it, address, fullCommand)
            }
        }
        "raw" -> RawIr(
            carrierHz = fields.getValue("frequency").toInt(),
            timings = fields.getValue("data").split(' ').filter { it.isNotEmpty() }.map { it.toInt() },
        )
        else -> null
    }

    fun write(buttons: List<Button>): String = buildString {
        appendLine("Filetype: IR signals file")
        appendLine("Version: 1")
        for ((name, signal) in buttons) {
            appendLine("# ")
            appendLine("name: ${name.replace('\n', ' ')}")
            val protocol = (signal as? IrCode)?.let(::flipperName)
            if (signal is IrCode && protocol != null) {
                appendLine("type: parsed")
                appendLine("protocol: $protocol")
                appendLine("address: ${hex(signal.address)}")
                val command = if (protocol == "RC5X") signal.command and 0x3F else signal.command
                appendLine("command: ${hex(command)}")
            } else {
                // The format has no name for Sharp, Denon and JVC, so those are written as timings.
                val raw = signal as? RawIr
                    ?: IrEncoder.encode(signal).let { RawIr(it.carrierHz, it.first.toList().dropLast(1)) }
                appendLine("type: raw")
                appendLine("frequency: ${raw.carrierHz}")
                appendLine("duty_cycle: 0.330000")
                appendLine("data: ${raw.timings.joinToString(" ")}")
            }
        }
    }

    private fun flipperName(code: IrCode): String? = when {
        code.protocol == IrProtocol.RC5 && code.command > 0x3F -> "RC5X"
        else -> protocolNames.entries.firstOrNull { it.value == code.protocol }?.key
    }

    private fun littleEndian(hex: String): Int = hex.split(' ').filter { it.isNotEmpty() }
        .mapIndexed { i, byte -> byte.toInt(16) shl (8 * i) }
        .fold(0, Int::or)

    private fun hex(value: Int) = (0..3).joinToString(" ") { "%02X".format(value shr (8 * it) and 0xFF) }
}
