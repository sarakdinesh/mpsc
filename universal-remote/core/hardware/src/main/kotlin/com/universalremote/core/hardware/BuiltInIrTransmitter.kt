package com.universalremote.core.hardware

import android.content.Context
import android.hardware.ConsumerIrManager
import androidx.core.content.getSystemService
import com.universalremote.core.model.CommandError
import com.universalremote.core.model.CommandResult
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The parts of [ConsumerIrManager] this app uses, so the logic around it can be tested without a phone. */
interface IrEmitter {
    val exists: Boolean
    val carrierRanges: List<IntRange>

    fun transmit(carrierHz: Int, pattern: IntArray)
}

class ConsumerIrEmitter @Inject constructor(@ApplicationContext context: Context) : IrEmitter {
    private val manager: ConsumerIrManager? = context.getSystemService()

    override val exists: Boolean get() = manager?.hasIrEmitter() == true

    // Read once; some phones talk to the IR hardware for every query.
    override val carrierRanges: List<IntRange> by lazy {
        manager?.carrierFrequencies.orEmpty().map { it.minFrequency..it.maxFrequency }
    }

    override fun transmit(carrierHz: Int, pattern: IntArray) {
        checkNotNull(manager).transmit(carrierHz, pattern)
    }
}

/** The phone's own IR blaster. */
@Singleton
class BuiltInIrTransmitter internal constructor(
    private val emitter: IrEmitter,
    private val dispatcher: CoroutineDispatcher,
) : IrTransmitter {
    @Inject
    constructor(emitter: ConsumerIrEmitter) : this(emitter, Dispatchers.IO)

    override val isAvailable: Boolean get() = emitter.exists

    val carrierRanges: List<IntRange> get() = if (emitter.exists) emitter.carrierRanges else emptyList()

    override suspend fun transmit(carrierHz: Int, pattern: IntArray): CommandResult = withContext(dispatcher) {
        if (!emitter.exists) return@withContext CommandResult.Failed(CommandError.NoTransmitter)
        val frequency = nearestSupported(carrierHz)
            ?: return@withContext CommandResult.Failed(CommandError.UnsupportedFrequency(carrierHz))
        val duration = pattern.sumOf { it.toLong() }
        if (duration >= MAX_PATTERN_MICROS) return@withContext CommandResult.Failed(CommandError.SignalTooLong(duration))
        try {
            emitter.transmit(frequency, pattern)
            CommandResult.Sent
        } catch (e: RuntimeException) {
            // Vendors throw various unchecked exceptions when their IR service is unhappy.
            CommandResult.Failed(CommandError.Rejected(e.message ?: e.javaClass.simpleName))
        }
    }

    /**
     * Many phones list a few fixed frequencies such as 36 and 38 kHz. IR receivers accept a carrier that is slightly
     * off, so a near miss is sent at the closest supported frequency.
     */
    private fun nearestSupported(carrierHz: Int): Int? {
        val ranges = emitter.carrierRanges
        if (ranges.isEmpty()) return carrierHz // Not reported; let the hardware decide.
        val nearest = ranges.map { carrierHz.coerceIn(it) }.minBy { abs(it - carrierHz) }
        return nearest.takeIf { abs(it - carrierHz) <= CARRIER_TOLERANCE_HZ }
    }

    private companion object {
        /** ConsumerIrManager refuses patterns of two seconds or more. */
        const val MAX_PATTERN_MICROS = 2_000_000L
        const val CARRIER_TOLERANCE_HZ = 2_000
    }
}
