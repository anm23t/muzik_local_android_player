package org.muzzzlo.player.core.playback

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

internal class RestoreIfStillEmptyTest {
    /** The steps in the order they happened. */
    private val steps = mutableListOf<String>()

    @ParameterizedTest(name = "empty before {0}, queue saved {1}, empty after {2} -> {3}")
    @CsvSource(
        "true, true, true, 'check load check apply'",
        // The user started a queue while the saved one was read.
        "true, true, false, 'check load check'",
        "true, false, true, 'check load'",
        // The service kept its queue: nothing is even read.
        "false, true, false, 'check'",
    )
    fun `the saved queue goes only into a player that is still empty`(
        emptyBefore: Boolean,
        saved: Boolean,
        emptyAfter: Boolean,
        expected: String,
    ) {
        var empty = emptyBefore

        runBlocking {
            restoreIfStillEmpty(
                isEmpty = {
                    steps += "check"
                    empty
                },
                load = {
                    steps += "load"
                    empty = emptyAfter
                    "queue".takeIf { saved }
                },
                apply = { steps += "apply" },
            )
        }

        assertEquals(expected, steps.joinToString(" "))
    }
}
