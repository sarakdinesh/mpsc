package com.universalremote.features.devices

import com.universalremote.core.database.catalog.CatalogCommand
import com.universalremote.core.database.catalog.CatalogProfile
import com.universalremote.core.model.RemoteKey

/**
 * Finds the code set that controls an appliance by asking about one button at a time.
 *
 * Many profiles share codes, so each answer is applied to every profile that would have sent the same signal: a power
 * code that failed once is never offered again, and one that worked narrows the search to the profiles that use it.
 * Immutable; answering returns the next state.
 */
data class CodeFinder private constructor(
    private val remaining: List<CatalogProfile>,
    private val all: List<CatalogProfile>,
    /** Indices into [testKeys] the user has confirmed. */
    private val confirmed: Set<Int>,
    /** Best profile that at least partly worked, kept in case nothing passes every test. */
    val partialMatch: CatalogProfile?,
) {
    /** The profile being tested, or null when all have been ruled out. */
    val candidate: CatalogProfile? get() = remaining.firstOrNull()

    /** The next button to try, or null once every test for the [candidate] has passed. */
    val nextTest: CatalogCommand? get() = nextStep?.command

    private val nextStep: Step? get() = candidate?.tests()?.firstOrNull { it.slot !in confirmed }

    val isFound: Boolean get() = candidate != null && nextTest == null

    val confirmedCount: Int get() = confirmed.size

    /** How many different signals could still be offered for the current test. */
    val codesLeft: Int
        get() {
            val slot = nextStep?.slot ?: return 0
            return remaining.mapNotNull { p -> p.tests().firstOrNull { it.slot == slot }?.command?.signalId }.distinct().size
        }

    val profiles: List<CatalogProfile> get() = all

    fun answer(worked: Boolean): CodeFinder {
        val candidate = candidate ?: return this
        val step = nextStep ?: return this
        fun CatalogProfile.sendsSame() = tests().any { it.command.signalId == step.command.signalId }
        return if (worked) {
            copy(
                remaining = remaining.filter { it.sendsSame() },
                confirmed = confirmed + step.slot,
                partialMatch = candidate,
            )
        } else {
            copy(remaining = remaining.filterNot { it.sendsSame() })
        }
    }

    /** Jumps to a specific model the user recognised, keeping the others as fallbacks. */
    fun startWith(profileId: Int): CodeFinder {
        val chosen = all.firstOrNull { it.id == profileId } ?: return this
        return copy(remaining = listOf(chosen) + ranked(all).filter { it.id != profileId }, confirmed = emptySet())
    }

    fun restart(): CodeFinder = of(all)

    companion object {
        /** Buttons that are safe to press and easy to judge, in the order they are tried. */
        private val testKeys = listOf(
            listOf(RemoteKey.POWER, RemoteKey.POWER_OFF, RemoteKey.POWER_ON),
            listOf(RemoteKey.VOLUME_UP, RemoteKey.FAN_SPEED_UP, RemoteKey.FAN_SPEED_1, RemoteKey.FAN_SPEED, RemoteKey.BRIGHTNESS_UP),
            listOf(RemoteKey.MENU, RemoteKey.HOME, RemoteKey.SETTINGS, RemoteKey.UP, RemoteKey.SWING),
        )

        fun of(profiles: List<CatalogProfile>): CodeFinder {
            val ranked = ranked(profiles)
            return CodeFinder(ranked, ranked, emptySet(), null)
        }

        /** Most widely shared first signal first, then the most complete remote. */
        private fun ranked(profiles: List<CatalogProfile>): List<CatalogProfile> {
            val popularity = profiles.groupingBy { it.tests().first().command.signalId }.eachCount()
            return profiles.sortedWith(
                compareByDescending<CatalogProfile> { popularity.getValue(it.tests().first().command.signalId) }
                    .thenByDescending { it.commands.size },
            )
        }

        private fun CatalogProfile.tests(): List<Step> = testKeys.mapIndexedNotNull { slot, keys ->
            keys.firstNotNullOfOrNull { key -> commands.firstOrNull { it.key == key } }?.let { Step(slot, it) }
        }.ifEmpty { listOf(Step(0, commands.first())) }
    }

    /** @property slot which kind of test this is, so equivalent buttons (Power, Power off) count as the same one */
    private class Step(val slot: Int, val command: CatalogCommand)
}
