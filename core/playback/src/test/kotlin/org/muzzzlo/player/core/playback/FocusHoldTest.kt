package org.muzzzlo.player.core.playback

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

internal class FocusHoldTest {
    /** What the system answers to the next request. */
    private var grants = true
    private var asked = 0
    private var givenBack = 0

    private val focus =
        FocusHold(
            ask = {
                asked++
                grants
            },
            giveBack = { givenBack++ },
        )

    @ParameterizedTest(name = "held {0}, waiting {1}, system grants {2} -> {3}, asked {4}")
    @CsvSource(
        "false, false, true, GRANTED, true",
        "false, false, false, REFUSED, true",
        "true, false, true, GRANTED, false",
        "true, false, false, GRANTED, false",
        "true, true, true, GRANTED, true",
        "true, true, false, KEEP_WAITING, true",
    )
    fun `what a Play press gets`(
        held: Boolean,
        waiting: Boolean,
        systemGrants: Boolean,
        expected: FocusAnswer,
        expectedToAsk: Boolean,
    ) {
        if (held) focus.play(waiting = false)
        asked = 0
        grants = systemGrants

        assertEquals(expected, focus.play(waiting))
        assertEquals(if (expectedToAsk) 1 else 0, asked)
    }

    @Test
    fun `a refusal while waiting keeps the focus request, so it can still be given back`() {
        focus.play(waiting = false)
        grants = false
        focus.play(waiting = true)

        focus.abandon()

        assertEquals(1, givenBack)
    }

    @Test
    fun `focus never granted is not given back`() {
        grants = false
        focus.play(waiting = false)

        focus.abandon()

        assertEquals(0, givenBack)
    }

    @Test
    fun `after the focus is given back the next Play asks again`() {
        focus.play(waiting = false)
        focus.abandon()
        asked = 0

        focus.play(waiting = false)

        assertEquals(1, asked)
    }
}
