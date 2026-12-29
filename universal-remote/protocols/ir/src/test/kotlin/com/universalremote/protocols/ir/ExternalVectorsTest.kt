package com.universalremote.protocols.ir

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Cross-checks the decoder against real captures in Flipper `.irtest` files. Those files are GPL, so they are not
 * bundled; point IRTEST_DIR at a firmware checkout's `unit_tests/infrared` directory to run this.
 */
class ExternalVectorsTest {
    @Test
    fun `captures decode to the expected codes`() {
        val dir = System.getenv("IRTEST_DIR")?.let(::File)
        assumeTrue("IRTEST_DIR not set", dir?.isDirectory == true)

        var checked = 0
        for (file in dir!!.listFiles()!!.filter { it.extension == "irtest" }.sorted()) {
            val sections = file.readText().split(Regex("(?m)^name: ")).drop(1)
            val byName = sections.associateBy { it.lineSequence().first().trim() }
            for ((name, body) in byName.filterKeys { it.startsWith("decoder_input") }) {
                val expected = byName[name.replace("input", "expected")] ?: continue
                val messages = FlipperIrFile.parse(
                    "Filetype: IR signals file\n" + expected.substringAfter("count").split("protocol:").drop(1)
                        .joinToString("\n") { "name: x\ntype: parsed\nprotocol:$it" },
                )
                val codes = messages.buttons.map { it.signal }.distinct()
                if (codes.isEmpty() || messages.skipped.isNotEmpty()) continue
                val timings = body.lineSequence().first { it.startsWith("data:") }.removePrefix("data:").trim()
                    .split(' ').map { it.toInt() }.drop(1)
                // Captures may mix several buttons and end mid-frame, so compare frame by frame.
                val decoded = frames(timings).mapNotNull { IrDecoder.decode(it) }.distinct()
                assertEquals("${file.name} $name", codes, decoded)
                checked++
            }
        }
        println("External vectors checked: $checked")
        assertEquals(true, checked > 20)
    }

    private fun frames(timings: List<Int>): List<List<Int>> {
        val ends = timings.indices.filter { it % 2 == 1 && timings[it] > 5_800 } + timings.size
        return ends.mapIndexed { i, end -> timings.subList(if (i == 0) 0 else ends[i - 1] + 1, end) }
            .filter { it.isNotEmpty() }
    }
}
