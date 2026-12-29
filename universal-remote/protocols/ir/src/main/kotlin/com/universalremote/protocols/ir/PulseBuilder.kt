package com.universalremote.protocols.ir

/** Collects mark/space durations, merging neighbours of the same level so bi-phase protocols come out correctly. */
internal class PulseBuilder {
    private val durations = ArrayList<Int>(80)

    /** Total time on air so far. */
    var elapsed = 0
        private set

    fun mark(us: Int) = add(us, isMark = true)

    fun space(us: Int) = add(us, isMark = false)

    /** Ends the frame with whatever gap is needed to start the next one [period] µs after this one began. */
    fun gapUntil(period: Int, minGap: Int = 10_000) = space(maxOf(period - elapsed, minGap))

    private fun add(us: Int, isMark: Boolean) {
        val lastIsMark = durations.size % 2 == 1
        when {
            // A leading space is just idle time before the first mark.
            durations.isEmpty() && !isMark -> return
            isMark == lastIsMark && durations.isNotEmpty() -> durations[durations.lastIndex] += us
            else -> durations += us
        }
        elapsed += us
    }

    fun build(): IntArray = durations.toIntArray()
}

internal inline fun pulses(block: PulseBuilder.() -> Unit): IntArray = PulseBuilder().apply(block).build()
