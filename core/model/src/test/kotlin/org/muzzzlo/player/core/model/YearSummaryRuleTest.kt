package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.LocalDate

class YearSummaryRuleTest {
    @ParameterizedTest(name = "{0}: last day {1}")
    @CsvSource(
        "2026, 2026-12-14",
        "2027, 2027-12-01",
        "2028, 2028-12-01",
        "2025, 2025-12-01",
    )
    fun `the year runs to december 1, the first one to december 14`(
        year: Int,
        lastDay: String,
    ) {
        assertEquals(LocalDate.parse(lastDay), YearSummaryRule.lastDay(year))
        assertEquals(LocalDate.parse(lastDay), YearSummaryRule.opensOn(year))
        assertEquals(LocalDate.parse(lastDay).plusDays(1), CalendarPeriod.Year(year).end)
    }

    @ParameterizedTest(name = "{0} on {1}: open {2}")
    @CsvSource(
        "2026, 2026-12-05, false",
        "2026, 2026-12-13, false",
        "2026, 2026-12-14, true",
        "2026, 2026-12-31, true",
        "2026, 2027-03-01, true",
        "2027, 2027-11-30, false",
        "2027, 2027-12-01, true",
        "2028, 2028-02-29, false",
        "2028, 2028-12-01, true",
    )
    fun `a summary opens by the date of the phone`(
        year: Int,
        today: String,
        open: Boolean,
    ) {
        assertEquals(open, YearSummaryRule.isOpen(year, LocalDate.parse(today)))
    }

    @ParameterizedTest(name = "{0} in the year {1}: {2}")
    @CsvSource(
        "2026-01-01, 2026, true",
        "2026-12-14, 2026, true",
        "2026-12-15, 2026, false",
        "2026-12-31, 2026, false",
        "2027-12-01, 2027, true",
        "2027-12-02, 2027, false",
        "2028-02-29, 2028, true",
        "2027-01-01, 2026, false",
    )
    fun `listens after the last day count only for december`(
        day: String,
        year: Int,
        counted: Boolean,
    ) {
        val date = LocalDate.parse(day)
        assertEquals(counted, date in CalendarPeriod.Year(year))
        assertEquals(true, date in CalendarPeriod.monthOf(date))
    }
}
