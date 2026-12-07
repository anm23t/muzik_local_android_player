package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class HoursMinutesTest {
    @Test
    fun `no length gives nothing to show`() {
        assertNull(HoursMinutes.of(0))
        assertNull(HoursMinutes.of(-1))
    }

    @ParameterizedTest(name = "{0} ms -> {1} h {2} min")
    @CsvSource(
        // Under a minute still reads one minute.
        "1, 0, 1",
        "29999, 0, 1",
        "30000, 0, 1",
        "89999, 0, 1",
        // Half a minute rounds up.
        "90000, 0, 2",
        "2820000, 0, 47",
        // 59:29 stays under the hour, 59:30 makes it.
        "3569999, 0, 59",
        "3570000, 1, 0",
        "3600000, 1, 0",
        "4320000, 1, 12",
        "7200000, 2, 0",
        "36000000, 10, 0",
    )
    fun `a length is rounded to the minute and split into hours`(
        totalMs: Long,
        hours: Long,
        minutes: Long,
    ) {
        assertEquals(HoursMinutes(hours, minutes), HoursMinutes.of(totalMs))
    }
}
