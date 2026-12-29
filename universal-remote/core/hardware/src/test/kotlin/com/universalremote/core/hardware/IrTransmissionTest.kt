package com.universalremote.core.hardware

import com.universalremote.core.model.CommandError
import com.universalremote.core.model.CommandResult
import com.universalremote.core.model.ControllerState
import com.universalremote.protocols.ir.IrCode
import com.universalremote.protocols.ir.IrDecoder
import com.universalremote.protocols.ir.IrEncoder
import com.universalremote.protocols.ir.IrProtocol
import com.universalremote.protocols.ir.IrSignal
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IrTransmissionTest {
    private class FakeEmitter(
        override val exists: Boolean = true,
        override val carrierRanges: List<IntRange> = listOf(30_000..60_000),
        val failure: RuntimeException? = null,
    ) : IrEmitter {
        val sent = mutableListOf<Pair<Int, IntArray>>()

        override fun transmit(carrierHz: Int, pattern: IntArray) {
            failure?.let { throw it }
            sent += carrierHz to pattern
        }
    }

    private val pattern = intArrayOf(9000, 4500, 560, 40_000)

    private fun error(result: CommandResult) = (result as CommandResult.Failed).error

    @Test
    fun `no blaster is reported, not hidden`() = runTest {
        val transmitter = BuiltInIrTransmitter(FakeEmitter(exists = false), StandardTestDispatcher(testScheduler))
        assertEquals(CommandError.NoTransmitter, error(transmitter.transmit(38_000, pattern)))
        assertEquals(ControllerState.UNAVAILABLE, IrDeviceController(transmitter).state.value)
    }

    @Test
    fun `near-miss carriers use the closest supported frequency, distant ones are refused`() = runTest {
        // How several phones report themselves: discrete points instead of a range.
        val emitter = FakeEmitter(carrierRanges = listOf(36_000..36_000, 38_000..38_000, 40_000..40_000))
        val transmitter = BuiltInIrTransmitter(emitter, StandardTestDispatcher(testScheduler))
        assertEquals(CommandResult.Sent, transmitter.transmit(38_029, pattern))
        assertEquals(CommandResult.Sent, transmitter.transmit(36_000, pattern))
        assertEquals(listOf(38_000, 36_000), emitter.sent.map { it.first })
        assertEquals(CommandError.UnsupportedFrequency(56_000), error(transmitter.transmit(56_000, pattern)))
    }

    @Test
    fun `patterns Android would refuse are caught`() = runTest {
        val transmitter = BuiltInIrTransmitter(FakeEmitter(), StandardTestDispatcher(testScheduler))
        assertTrue(error(transmitter.transmit(38_000, intArrayOf(1_000_000, 1_000_000))) is CommandError.SignalTooLong)
    }

    @Test
    fun `vendor exceptions become errors`() = runTest {
        val emitter = FakeEmitter(failure = UnsupportedOperationException("busy"))
        val transmitter = BuiltInIrTransmitter(emitter, StandardTestDispatcher(testScheduler))
        assertEquals(CommandError.Rejected("busy"), error(transmitter.transmit(38_000, pattern)))
    }

    @Test
    fun `each press flips the RC5 toggle, a hold keeps it`() = runTest {
        val emitter = FakeEmitter()
        val controller = controller(emitter)
        val code = IrCode(IrProtocol.RC5, 0, 16)
        controller.press(code)
        controller.press(code)
        val job = launch { controller.hold(code) }
        advanceTimeBy(500)
        job.cancelAndJoin()

        val frames = emitter.sent.map { it.second.toList() }
        assertNotEquals(frames[0], frames[1])
        assertTrue("held key should repeat", frames.size >= 5)
        assertEquals(1, frames.drop(2).distinct().size)
        assertEquals(frames[0], frames[2])
    }

    @Test
    fun `holding a NEC key sends one full frame, then repeat codes at the protocol's pace`() = runTest {
        val emitter = FakeEmitter()
        val controller = controller(emitter)
        val volumeUp: IrSignal = IrCode(IrProtocol.NEC, 4, 2)
        val job = launch { controller.hold(volumeUp) }
        advanceTimeBy(108 * 5L)
        job.cancelAndJoin()

        val frames = emitter.sent.map { it.second.toList() }
        assertEquals(volumeUp, IrDecoder.decode(frames.first()))
        assertEquals(5, frames.size)
        assertEquals(setOf(IrEncoder.encode(volumeUp).repeat.toList()), frames.drop(1).toSet())
    }

    @Test
    fun `a failing hold stops instead of looping`() = runTest {
        val controller = controller(FakeEmitter(failure = IllegalStateException("gone")))
        assertTrue(controller.hold(IrCode(IrProtocol.NEC, 1, 1)) is CommandResult.Failed)
    }

    private fun kotlinx.coroutines.test.TestScope.controller(emitter: IrEmitter) = IrDeviceController(
        BuiltInIrTransmitter(emitter, StandardTestDispatcher(testScheduler)),
        nanoTime = { testScheduler.currentTime * 1_000_000 },
    )
}
