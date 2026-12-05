package org.muzzzlo.player.core.stats

import org.muzzzlo.player.core.model.CalendarPeriod
import org.muzzzlo.player.core.model.DayPart
import org.muzzzlo.player.core.model.DayPartsHighlight
import org.muzzzlo.player.core.model.DayRecordHighlight
import org.muzzzlo.player.core.model.MonthsHighlight
import org.muzzzlo.player.core.model.NewArtistsHighlight
import org.muzzzlo.player.core.model.ReleaseYearHighlight
import org.muzzzlo.player.core.model.StreakHighlight
import org.muzzzlo.player.core.model.YearHighlights
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

/**
 * Computes the extra slides of a year summary (task 2.6.8). Pure: the input is the counted listens of the year (not
 * empty) in the order they started, the artists of the present tracks, the zone of the phone and the
 * [org.muzzzlo.player.core.model.NameNormalizer] keys of the artists listened to before the year.
 *
 * - Release year: the tag `year` of present tracks; ties go by played time, then to the later year.
 * - Parts of the day: by the hour the listen started; ties go by played time, then by the order of [DayPart].
 * - Streak: the longest run of days with a listen, at least 2; of equal runs the latest.
 * - Track of a day: the most listens of one track in one day, at least 2; ties go by played time, then to the
 *   earlier day.
 * - New artists: artists of the year whose key is not among [earlierArtists]; none when nothing was listened to
 *   before the year, since then every artist would be new.
 * - Months: the month with the most played time, when listens fall in at least 2 months; ties go by listens, then
 *   to the earlier month.
 */
internal object YearHighlightsCalculator {
    private const val MIN_STREAK_DAYS = 2
    private const val MIN_DAY_PLAYS = 2
    private const val MIN_MONTHS = 2

    fun calculate(
        year: CalendarPeriod.Year,
        listens: List<SummaryListen>,
        trackArtists: Map<Long, List<ArtistLink>>,
        zone: ZoneId,
        earlierArtists: Set<String>?,
    ): YearHighlights {
        val timed = listens.map { TimedListen(it, LocalDateTime.ofInstant(Instant.ofEpochMilli(it.startedAtMs), zone)) }
        return YearHighlights(
            releaseYear = releaseYear(listens, trackArtists),
            dayParts = dayParts(timed),
            streak = streak(timed.map { it.time.toLocalDate() }),
            dayRecord = dayRecord(timed, trackArtists),
            newArtists = newArtists(listens, trackArtists, earlierArtists),
            months = months(year, timed),
        )
    }

    /** A listen with the local time it started. */
    private class TimedListen(
        val listen: SummaryListen,
        val time: LocalDateTime,
    )

    private fun releaseYear(
        listens: List<SummaryListen>,
        trackArtists: Map<Long, List<ArtistLink>>,
    ): ReleaseYearHighlight? {
        val byYear = listens.filter { (it.releaseYear ?: 0) > 0 }.groupBy { it.releaseYear!! }
        val best =
            byYear.entries.maxWithOrNull(
                compareBy({ it.value.size }, { it.value.sumOf(SummaryListen::playedMs) }, { it.key }),
            ) ?: return null
        val tracks = SummaryCalculator.topTracks(best.value, trackArtists, YearHighlights.FEW)
        return ReleaseYearHighlight(best.key, best.value.size, tracks)
    }

    private fun dayParts(timed: List<TimedListen>): DayPartsHighlight {
        val tallies = DayPart.entries.associateWith { Tally() }
        timed.forEach { tallies.getValue(DayPart.of(it.time.hour)).add(it.listen) }
        val top =
            DayPart.entries.sortedWith(
                compareByDescending<DayPart> { tallies.getValue(it).plays }
                    .thenByDescending { tallies.getValue(it).playedMs },
            ).first()
        return DayPartsHighlight(top, tallies.mapValues { it.value.plays })
    }

    /** The longest run of consecutive [days]; of equal runs the latest. */
    internal fun streak(days: List<LocalDate>): StreakHighlight? {
        val sorted = days.distinct().sorted()
        var best: StreakHighlight? = null
        var first = sorted.firstOrNull() ?: return null
        for ((index, day) in sorted.withIndex()) {
            if (index > 0 && sorted[index - 1].plusDays(1) != day) first = day
            val length = (day.toEpochDay() - first.toEpochDay() + 1).toInt()
            if (length >= (best?.days ?: 0)) best = StreakHighlight(length, first, day)
        }
        return best?.takeIf { it.days >= MIN_STREAK_DAYS }
    }

    private fun dayRecord(
        timed: List<TimedListen>,
        trackArtists: Map<Long, List<ArtistLink>>,
    ): DayRecordHighlight? {
        val groups = timed.groupBy { it.listen.trackKey to it.time.toLocalDate() }
        val best =
            groups.entries.sortedWith(
                compareByDescending<Map.Entry<Pair<String, LocalDate>, List<TimedListen>>> { it.value.size }
                    .thenByDescending { group -> group.value.sumOf { it.listen.playedMs } }
                    .thenBy { it.key.second },
            ).firstOrNull()?.takeIf { it.value.size >= MIN_DAY_PLAYS } ?: return null
        val track = SummaryCalculator.topTracks(best.value.map { it.listen }, trackArtists, limit = 1).single()
        return DayRecordHighlight(track, best.key.second)
    }

    private fun newArtists(
        listens: List<SummaryListen>,
        trackArtists: Map<Long, List<ArtistLink>>,
        earlierArtists: Set<String>?,
    ): NewArtistsHighlight? {
        if (earlierArtists == null) return null
        val fresh =
            SummaryCalculator.rankedArtists(listens, trackArtists, Int.MAX_VALUE)
                .filter { (key, _) -> key !in earlierArtists }
        if (fresh.isEmpty()) return null
        return NewArtistsHighlight(fresh.size, fresh.take(YearHighlights.FEW).map { it.second })
    }

    private fun months(
        year: CalendarPeriod.Year,
        timed: List<TimedListen>,
    ): MonthsHighlight? {
        val byMonth = timed.groupBy { YearMonth.from(it.time) }
        if (byMonth.size < MIN_MONTHS) return null
        val months =
            generateSequence(YearMonth.from(year.start)) { it.plusMonths(1) }
                .takeWhile { !it.atDay(1).isAfter(year.end.minusDays(1)) }
                .map { month -> month to byMonth[month].orEmpty().sumOf { it.listen.playedMs } }
                .toList()
        val top =
            byMonth.entries.sortedWith(
                compareByDescending<Map.Entry<YearMonth, List<TimedListen>>> { month ->
                    month.value.sumOf { it.listen.playedMs }
                }.thenByDescending { it.value.size }
                    .thenBy { it.key },
            ).first().key
        return MonthsHighlight(top, months)
    }
}
