package org.muzzzlo.player.core.designsystem.component

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class RatingBandTest {
    @ParameterizedTest(name = "{0} tenths -> {1}")
    @CsvSource(
        "100, PERFECT",
        "99, HIGH",
        "70, HIGH",
        "69, MIDDLE",
        "50, MIDDLE",
        "49, LOW",
        "20, LOW",
        "19, BOTTOM",
        "10, BOTTOM",
        "0, BOTTOM",
        // Outside the scale: cut to its ends.
        "120, PERFECT",
        "-5, BOTTOM",
    )
    fun `every rating falls into one band at the edges`(
        tenths: Int,
        band: RatingBand,
    ) {
        assertEquals(band, RatingBand.of(tenths))
    }
}
