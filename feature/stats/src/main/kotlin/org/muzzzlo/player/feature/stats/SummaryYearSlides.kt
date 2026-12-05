package org.muzzzlo.player.feature.stats

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.min
import org.muzzzlo.player.core.designsystem.component.ColumnBars
import org.muzzzlo.player.core.designsystem.component.CoverSource
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme
import org.muzzzlo.player.core.designsystem.theme.SummaryType
import org.muzzzlo.player.core.model.DayRecordHighlight
import org.muzzzlo.player.core.model.MonthsHighlight
import org.muzzzlo.player.core.model.NewArtistsHighlight
import org.muzzzlo.player.core.model.PeriodSummary
import org.muzzzlo.player.core.model.ReleaseYearHighlight
import org.muzzzlo.player.core.model.StreakHighlight
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/** The cover of the track of a day takes at most this share of the width. */
private const val DAY_COVER_SHARE = 0.7f

/**
 * The extra slides of a year summary (tasks 2.6.8, 2.6.11, no mockup, DESIGN.md, section 7). Every one has a title
 * and a big figure in the accent and sits in the middle of the slide; [slidesOf] shows only those with data.
 */
@Composable
internal fun ColumnScope.YearSlide(
    slide: SummarySlide,
    summary: PeriodSummary,
) {
    val highlights = summary.highlights ?: return
    when (slide) {
        SummarySlide.DAY_RECORD -> highlights.dayRecord?.let { DayRecordSlide(it) }
        SummarySlide.RELEASE_YEAR -> highlights.releaseYear?.let { ReleaseYearSlide(it) }
        SummarySlide.NEW_ARTISTS -> highlights.newArtists?.let { NewArtistsSlide(it) }
        SummarySlide.MONTHS -> highlights.months?.let { MonthsSlide(it) }
        SummarySlide.DAY_PARTS -> DayPartsSlide(highlights.dayParts)
        SummarySlide.STREAK -> highlights.streak?.let { StreakSlide(it) }
        else -> Unit
    }
}

/** The track of a day: its cover as large as fits, the name and how many times on which day. */
@Composable
private fun ColumnScope.DayRecordSlide(record: DayRecordHighlight) {
    SlideTitle(stringResource(R.string.summary_day_record_title))
    BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth(), contentAlignment = Alignment.Center) {
        SlideCover(record.track.trackId?.let { CoverSource.Track(it) }, min(maxHeight, maxWidth * DAY_COVER_SHARE))
    }
    SlideText(record.track.title, MaterialTheme.typography.titleLarge)
    SlideText(
        text = record.track.artists.joinToString(", "),
        style = MaterialTheme.typography.bodyLarge,
        color = MuzzzloColors.TextSecondary,
        maxLines = 1,
    )
    BigFigure(
        value = record.track.plays.toString(),
        caption =
            pluralStringResource(R.plurals.summary_day_record_caption, record.track.plays) + " · " +
                dayText(record.date),
    )
}

/** The release year big, its listens and up to three of its tracks. */
@Composable
private fun ColumnScope.ReleaseYearSlide(release: ReleaseYearHighlight) {
    SlideTitle(stringResource(R.string.summary_release_year_title), SummaryType.Title)
    BigFigure(
        value = release.year.toString(),
        caption = pluralStringResource(R.plurals.summary_release_year_plays, release.plays, release.plays),
    )
    TrackList(release.tracks, fill = false)
}

/** How many artists were new and the first three of them. */
@Composable
private fun ColumnScope.NewArtistsSlide(fresh: NewArtistsHighlight) {
    SlideTitle(stringResource(R.string.summary_new_artists_title))
    BigFigure(fresh.count.toString(), pluralStringResource(R.plurals.summary_new_artists_caption, fresh.count))
    ArtistList(fresh.top, fill = false)
}

/** The loudest month with its minutes and the time of every month as bars under it. */
@Composable
private fun ColumnScope.MonthsSlide(months: MonthsHighlight) {
    SlideTitle(stringResource(R.string.summary_months_title), SummaryType.Title)
    val minutes = minutesOf(months.playedMs.first { it.first == months.top }.second)
    BigFigure(
        value = monthName(months.top),
        caption = pluralStringResource(R.plurals.summary_minutes, minutes, minutes),
        valueStyle = SummaryType.Title,
        captionStyle = MaterialTheme.typography.titleMedium,
    )
    val locale = LocalConfiguration.current.locales[0]
    ColumnBars(
        values = months.playedMs.map { it.second.toFloat() },
        labels = months.playedMs.map { it.first.month.getDisplayName(TextStyle.NARROW_STANDALONE, locale) },
        highlighted = months.playedMs.indexOfFirst { it.first == months.top },
        modifier = Modifier.weight(1f, fill = false).height(MuzzzloDimens.SummaryChartHeight).fillMaxWidth(),
    )
}

/** The longest streak: the number of days big and the dates it ran. */
@Composable
private fun StreakSlide(streak: StreakHighlight) {
    SlideTitle(stringResource(R.string.summary_streak_title), SummaryType.Title)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FittedText(streak.days.toString(), SummaryType.Figure, MuzzzloTheme.accent.accent)
        FittedText(
            text = pluralStringResource(R.plurals.summary_streak_caption, streak.days),
            style = SummaryType.Lead,
            color = MuzzzloColors.TextPrimary,
        )
    }
    FittedText(
        text = stringResource(R.string.summary_date_range, dayText(streak.first), dayText(streak.last)),
        style = SummaryType.Lead,
        color = MuzzzloColors.TextSecondary,
    )
}

/** "14 February" / "14 февраля". */
@Composable
private fun dayText(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("d MMMM", LocalConfiguration.current.locales[0]))

/** "March" / "Март". */
@Composable
private fun monthName(month: YearMonth): String {
    val locale = LocalConfiguration.current.locales[0]
    return month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }
}
