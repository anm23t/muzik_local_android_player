package org.muzzzlo.player.feature.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

internal class LinePhaseTest {
    @ParameterizedTest(name = "line {0} while {1} plays -> {2}")
    @CsvSource(
        // Before the first line every line is still to come.
        "0, -1, COMING",
        "3, -1, COMING",
        "0, 0, CURRENT",
        "1, 0, COMING",
        "0, 2, SUNG",
        "1, 2, SUNG",
        "2, 2, CURRENT",
        "3, 2, COMING",
        // The last line stays current after the song has moved past it.
        "9, 9, CURRENT",
    )
    fun `a line is sung, current or to come`(
        index: Int,
        current: Int,
        phase: LinePhase,
    ) {
        assertEquals(phase, LinePhase.of(index, current))
    }
}
