package org.muzzzlo.player.feature.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class SemitoneLabelTest {
    @ParameterizedTest(name = "{0} tenths -> {1}")
    @CsvSource(
        "39, +3.9",
        "-39, \u22123.9",
        "-3, \u22120.3",
        "10, +1.0",
        "35, +3.5",
        "120, +12.0",
    )
    fun `a pitch shift is signed with one decimal`(
        tenths: Int,
        label: String,
    ) {
        assertEquals(label, semitoneLabel(tenths))
    }
}
