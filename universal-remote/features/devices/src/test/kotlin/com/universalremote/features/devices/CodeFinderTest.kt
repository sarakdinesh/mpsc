package com.universalremote.features.devices

import com.universalremote.core.database.catalog.CatalogCommand
import com.universalremote.core.database.catalog.CatalogProfile
import com.universalremote.core.model.RemoteKey
import com.universalremote.core.model.VerificationStatus
import com.universalremote.protocols.ir.IrCode
import com.universalremote.protocols.ir.IrProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeFinderTest {
    private fun profile(id: Int, vararg codes: Pair<RemoteKey?, Int>) = CatalogProfile(
        id, "Brand", "Model $id", VerificationStatus.UNTESTED, "test",
        codes.map { (key, signal) -> CatalogCommand(key, key?.label ?: "X", signal, IrCode(IrProtocol.NEC, 0, signal)) },
    )

    private val power = RemoteKey.POWER
    private val volume = RemoteKey.VOLUME_UP

    /** Answers as an appliance would that only understands [signals]. Returns the finder and the number of questions. */
    private fun CodeFinder.runAgainst(vararg signals: Int): Pair<CodeFinder, Int> {
        var finder = this
        var questions = 0
        while (true) {
            val test = finder.nextTest ?: return finder to questions
            questions++
            check(questions < 100) { "The search doesn't end" }
            finder = finder.answer(test.signalId in signals)
        }
    }

    @Test
    fun `a rejected code is never offered again`() {
        val finder = CodeFinder.of(listOf(profile(1, power to 1), profile(2, power to 1), profile(3, power to 2)))
        assertEquals(2, finder.codesLeft)
        val (result, questions) = finder.runAgainst(2)
        assertEquals(2, questions)
        assertEquals(3, result.candidate!!.id)
        assertTrue(result.isFound)
    }

    @Test
    fun `the same signal under another name counts as tried`() {
        val finder = CodeFinder.of(listOf(profile(1, power to 1), profile(2, RemoteKey.POWER_OFF to 1), profile(3, power to 2)))
        assertEquals(2, finder.runAgainst().second)
        assertEquals(1, finder.runAgainst(1).second)
    }

    @Test
    fun `the most common code is tried first and the fullest remote wins`() {
        val finder = CodeFinder.of(
            listOf(profile(1, power to 9, volume to 9), profile(2, power to 1), profile(3, power to 1, volume to 2)),
        )
        assertEquals(3, finder.candidate!!.id)
    }

    @Test
    fun `a power match with the wrong volume code moves to a profile sharing the power code`() {
        val finder = CodeFinder.of(
            listOf(profile(1, power to 1, volume to 5), profile(2, power to 1, volume to 6), profile(3, power to 2, volume to 7)),
        )
        val (result, _) = finder.runAgainst(1, 6)
        assertEquals(2, result.candidate!!.id)
        assertTrue(result.isFound)
    }

    @Test
    fun `a partial match is remembered when nothing fits completely`() {
        val (result, _) = CodeFinder.of(listOf(profile(1, power to 1, volume to 5))).runAgainst(1)
        assertNull(result.candidate)
        assertFalse(result.isFound)
        assertEquals(1, result.partialMatch!!.id)
    }

    @Test
    fun `nothing works`() {
        val (result, questions) = CodeFinder.of((1..5).map { profile(it, power to it) }).runAgainst()
        assertEquals(5, questions)
        assertNull(result.candidate)
        assertNull(result.partialMatch)
        assertEquals(5, result.restart().codesLeft)
    }

    @Test
    fun `a chosen model is tried first`() {
        val finder = CodeFinder.of((1..5).map { profile(it, power to it) }).startWith(4)
        assertEquals(4, finder.candidate!!.id)
        assertEquals(5, finder.codesLeft)
    }

    @Test
    fun `remotes without any standard button can still be tested`() {
        val finder = CodeFinder.of(listOf(profile(1, null to 1)))
        assertEquals("X", finder.nextTest!!.label)
        assertTrue(finder.answer(true).isFound)
    }
}
