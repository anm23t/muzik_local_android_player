package org.muzzzlo.player.core.stats

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.muzzzlo.player.core.model.CalendarPeriod
import org.muzzzlo.player.core.model.DayPart
import org.muzzzlo.player.core.model.NameNormalizer
import org.muzzzlo.player.core.model.StreakHighlight
import org.muzzzlo.player.core.model.YearHighlights
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class YearHighlightsCalculatorTest {
    private val zone = ZoneId.of("Europe/Moscow")
    private val year = CalendarPeriod.Year(2027)

    private val bjork = ArtistLink(1, "Björk", photoPath = null)
    private val burial = ArtistLink(2, "Burial", photoPath = null)
    private val thom = ArtistLink(3, "Thom Yorke", photoPath = null)

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun listen(
        trackId: Long?,
        time: String = "2027-03-10T20:00",
        releaseYear: Int? = null,
        playedMs: Long = 60_000,
        title: String = "Song $trackId",
        snapshot: List<String> = emptyList(),
    ) = SummaryListen(trackId, title, snapshot, null, null, playedMs, at(time), releaseYear)

    private fun highlights(
        listens: List<SummaryListen>,
        artists: Map<Long, List<ArtistLink>> = emptyMap(),
        earlier: Set<String>? = null,
    ): YearHighlights =
        SummaryCalculator.calculate(year, true, listens, artists, emptyMap(), zone, earlier)!!.highlights!!

    @Test
    fun `only a year has highlights`() {
        val month = CalendarPeriod.Month(YearMonth.of(2027, 3))
        val summary = SummaryCalculator.calculate(month, true, listOf(listen(1)), emptyMap(), emptyMap(), zone, null)
        assertNull(summary!!.highlights)
    }

    @Test
    fun `the release year with the most listens, ties by time then the later year`() {
        val listens =
            listOf(
                listen(1, releaseYear = 1997),
                listen(2, releaseYear = 1997),
                listen(3, releaseYear = 2001, playedMs = 200_000),
                listen(4, releaseYear = 2001),
                listen(5, releaseYear = null),
                listen(6, releaseYear = 0),
            )
        val release = highlights(listens).releaseYear!!
        assertEquals(2001, release.year)
        assertEquals(2, release.plays)
        assertEquals(listOf(3L, 4L), release.tracks.map { it.trackId })

        val tie = listOf(listen(1, releaseYear = 1997), listen(2, releaseYear = 2003))
        assertEquals(2003, highlights(tie).releaseYear!!.year)
    }

    @Test
    fun `no track with a year means no release year slide, a slide names three tracks at most`() {
        assertNull(highlights(listOf(listen(null), listen(1))).releaseYear)
        val many = (1L..5L).map { listen(it, releaseYear = 1990) }
        assertEquals(YearHighlights.FEW, highlights(many).releaseYear!!.tracks.size)
    }

    @ParameterizedTest(name = "{0} is {1}")
    @CsvSource(
        "2027-03-10T00:00, NIGHT",
        "2027-03-10T05:59, NIGHT",
        "2027-03-10T06:00, MORNING",
        "2027-03-10T11:59, MORNING",
        "2027-03-10T12:00, AFTERNOON",
        "2027-03-10T17:59, AFTERNOON",
        "2027-03-10T18:00, EVENING",
        "2027-03-10T23:59, EVENING",
    )
    fun `parts of the day go by the clock of the phone`(
        time: String,
        part: DayPart,
    ) {
        val dayParts = highlights(listOf(listen(1, time))).dayParts
        assertEquals(part, dayParts.top)
        assertEquals(DayPart.entries.toSet(), dayParts.plays.keys)
        assertEquals(1, dayParts.plays.getValue(part))
    }

    @Test
    fun `a tie of parts of the day goes by played time`() {
        val listens = listOf(listen(1, "2027-03-10T08:00"), listen(2, "2027-03-10T22:00", playedMs = 90_000))
        assertEquals(DayPart.EVENING, highlights(listens).dayParts.top)
    }

    @Test
    fun `the streak is the longest run of days, over the end of a month, the latest of equal ones`() {
        val days =
            listOf("2027-01-30", "2027-01-31", "2027-02-01", "2027-02-01", "2027-02-05", "2027-02-06", "2027-02-07")
                .map(LocalDate::parse)
        assertEquals(
            StreakHighlight(3, LocalDate.parse("2027-02-05"), LocalDate.parse("2027-02-07")),
            YearHighlightsCalculator.streak(days),
        )
        val apart = listOf(LocalDate.parse("2027-01-01"), LocalDate.parse("2027-01-03"))
        assertNull(YearHighlightsCalculator.streak(apart))
        assertNull(YearHighlightsCalculator.streak(emptyList()))
    }

    @Test
    fun `days of the streak follow the zone, not utc`() {
        // 23:30 in Moscow is 20:30 UTC; the next listen at 00:30 is the next day only by the clock of the phone.
        val listens = listOf(listen(1, "2027-03-10T23:30"), listen(1, "2027-03-11T00:30"))
        assertEquals(2, highlights(listens).streak!!.days)
    }

    @Test
    fun `the track of a day needs two listens in one day, ties go to the earlier day`() {
        assertNull(highlights(listOf(listen(1, "2027-03-10T10:00"), listen(1, "2027-03-11T10:00"))).dayRecord)

        val listens =
            listOf(
                listen(2, "2027-05-01T10:00"),
                listen(2, "2027-05-01T11:00"),
                listen(1, "2027-04-01T10:00"),
                listen(1, "2027-04-01T23:59"),
                listen(3, "2027-06-01T10:00"),
            )
        val record = highlights(listens, mapOf(1L to listOf(bjork))).dayRecord!!
        assertEquals(1L, record.track.trackId)
        assertEquals(2, record.track.plays)
        assertEquals(listOf("Björk"), record.track.artists)
        assertEquals(LocalDate.parse("2027-04-01"), record.date)
    }

    @Test
    fun `a deleted track counts for the day by its snapshot`() {
        val gone = { listen(null, "2027-03-10T10:00", title = "Old", snapshot = listOf("Burial")) }
        val record = highlights(listOf(gone(), gone())).dayRecord!!
        assertNull(record.track.trackId)
        assertEquals("Old", record.track.title)
        assertEquals(listOf("Burial"), record.track.artists)
    }

    @Test
    fun `new artists are those not heard before the year, by name key and snapshots`() {
        val artists = mapOf(1L to listOf(bjork), 2L to listOf(burial), 3L to listOf(thom))
        val listens =
            listOf(listen(1), listen(2), listen(2), listen(3), listen(null, snapshot = listOf("Aphex Twin")))
        val fresh = highlights(listens, artists, earlier = setOf(NameNormalizer.key("Björk"))).newArtists!!
        assertEquals(3, fresh.count)
        assertEquals(listOf("Burial", "Aphex Twin", "Thom Yorke"), fresh.top.map { it.name })
    }

    @Test
    fun `without listens before the year or with every artist known there is no new artists slide`() {
        val artists = mapOf(1L to listOf(bjork))
        assertNull(highlights(listOf(listen(1)), artists, earlier = null).newArtists)
        assertNull(highlights(listOf(listen(1)), artists, earlier = setOf(NameNormalizer.key("Björk"))).newArtists)
        assertNotNull(highlights(listOf(listen(1)), artists, earlier = emptySet()).newArtists)
    }

    @Test
    fun `the loudest month by played time over every month of the year, one month is not enough`() {
        assertNull(highlights(listOf(listen(1, "2027-03-01T10:00"), listen(2, "2027-03-31T10:00"))).months)

        val listens =
            listOf(
                listen(1, "2027-01-15T10:00", playedMs = 100_000),
                listen(2, "2027-03-01T10:00"),
                listen(3, "2027-03-02T10:00"),
                listen(4, "2027-12-01T23:00", playedMs = 50_000),
            )
        val months = highlights(listens).months!!
        assertEquals(YearMonth.of(2027, 3), months.top)
        assertEquals((1..12).map { YearMonth.of(2027, it) }, months.playedMs.map { it.first })
        assertEquals(120_000L, months.playedMs[2].second)
        assertEquals(50_000L, months.playedMs[11].second)
        assertEquals(0L, months.playedMs[1].second)
    }

    @Test
    fun `a tie of months goes by listens, then to the earlier month`() {
        val byPlays =
            listOf(
                listen(1, "2027-02-01T10:00", playedMs = 120_000),
                listen(2, "2027-04-01T10:00"),
                listen(3, "2027-04-02T10:00"),
            )
        assertEquals(YearMonth.of(2027, 4), highlights(byPlays).months!!.top)
        val equal = listOf(listen(1, "2027-02-01T10:00"), listen(2, "2027-04-01T10:00"))
        assertEquals(YearMonth.of(2027, 2), highlights(equal).months!!.top)
    }

    @Test
    fun `the first year ends with december 14, its months still reach december`() {
        val first = CalendarPeriod.Year(2026)
        val listens = listOf(listen(1, "2026-01-05T10:00"), listen(2, "2026-12-14T10:00"))
        val months = SummaryCalculator.calculate(first, true, listens, emptyMap(), emptyMap(), zone, null)!!
        assertEquals(12, months.highlights!!.months!!.playedMs.size)
    }
}
