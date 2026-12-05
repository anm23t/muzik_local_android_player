package org.muzzzlo.player.core.playback

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

internal class ErrorSkipsTest {
    /**
     * Events: `x` a track failed and the queue has a next one (always so with "repeat all"), `last` a track failed
     * with nothing after it, `ok` the count starts anew (a track played, or the user started another).
     */
    @ParameterizedTest(name = "queue of {0}: {1} -> {2}")
    @CsvSource(
        // Every file broken, repeat all: one round and no more.
        "3, 'x x x', 'SKIP SKIP STOP'",
        "1, 'x', 'STOP'",
        "2, 'x x', 'SKIP STOP'",
        // A later Play press gets a whole round again.
        "3, 'x x x x x x', 'SKIP SKIP STOP SKIP SKIP STOP'",
        // Only errors in a row count.
        "3, 'x x ok x x x', 'SKIP SKIP SKIP SKIP STOP'",
        "2, 'x ok x ok x', 'SKIP SKIP SKIP'",
        // The end of a queue without repeat: nowhere to go, and that run of errors is over.
        "3, 'last', 'STAY'",
        "3, 'x x last x x x', 'SKIP SKIP STAY SKIP SKIP STOP'",
    )
    fun `broken files are skipped for at most one round of the queue`(
        queueSize: Int,
        events: String,
        expected: String,
    ) {
        val skips = ErrorSkips()

        val answers =
            events.split(' ').mapNotNull { event ->
                if (event == "ok") {
                    skips.reset()
                    null
                } else {
                    skips.onError(hasNext = event == "x", queueSize = queueSize)
                }
            }

        assertEquals(expected, answers.joinToString(" "))
    }
}
