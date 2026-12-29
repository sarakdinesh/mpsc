package com.universalremote.core.hardware

/**
 * An address inside the home network. This is the only way the app opens a connection, which makes "no cloud" a
 * property of the code rather than a promise: names and public addresses can't be expressed.
 */
class LanAddress private constructor(val ip: String, val port: Int) {
    override fun toString() = if (port == 80) ip else "$ip:$port"

    companion object {
        /** Accepts a private or link-local IPv4 address with an optional port; returns null for anything else. */
        fun parse(text: String): LanAddress? {
            val match = Regex("""(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})(?::(\d{1,5}))?""").matchEntire(text.trim())
                ?: return null
            val octets = match.groupValues.subList(1, 5).map { it.toInt() }
            if (octets.any { it > 255 }) return null
            val port = match.groupValues[5].ifEmpty { "80" }.toInt()
            if (port !in 1..65535) return null
            val (a, b) = octets
            val isPrivate = a == 10 || a == 172 && b in 16..31 || a == 192 && b == 168 || a == 169 && b == 254
            return if (isPrivate) LanAddress(octets.joinToString("."), port) else null
        }

        internal fun loopbackForTest(port: Int) = LanAddress("127.0.0.1", port)
    }
}
