package org.muzzzlo.player.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.muzzzlo.player.core.designsystem.component.CoverSource
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme
import org.muzzzlo.player.core.designsystem.theme.SummaryType
import org.muzzzlo.player.core.model.PeriodSummary

private const val MS_PER_MINUTE = 60_000L

/** The shares of the free height of the cover: above the name, between the parts, under the minutes. */
private const val COVER_TOP = 1f
private const val COVER_BETWEEN = 0.5f
private const val COVER_BOTTOM = 1.1f

/** Whole minutes of [ms], as the summary shows them. */
internal fun minutesOf(ms: Long): Int = (ms / MS_PER_MINUTE).toInt()

/**
 * One slide of the summary (tasks 2.5.12, 2.6.6, 2.6.8, 2.6.11, no mockup, DESIGN.md, section 7). Everything is
 * centered: the tops spread over the whole height of the slide, the other slides sit in the middle of it. The name of
 * the app is only at the bottom of the final slide. Everything here goes into the shared picture; the live background
 * and the effect are drawn behind it.
 */
@Composable
internal fun SummarySlideContent(
    slide: SummarySlide,
    summary: PeriodSummary,
    modifier: Modifier = Modifier,
) {
    Column(
        // Narrow sides: the large headings of the owner's mockups need the width.
        modifier.padding(horizontal = MuzzzloDimens.SmallGap, vertical = MuzzzloDimens.FrameInnerPadding),
        verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.SectionGap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (slide) {
            SummarySlide.COVER -> CoverSlide(summary)
            SummarySlide.TRACKS -> TracksSlide(summary)
            SummarySlide.ALBUMS -> AlbumsSlide(summary)
            SummarySlide.ARTISTS -> ArtistsSlide(summary)
            SummarySlide.FINAL -> FinalSlide(summary)
            else -> YearSlide(slide, summary)
        }
        if (slide == SummarySlide.FINAL) {
            SlideText(
                text = stringResource(R.string.summary_app_name),
                style = MaterialTheme.typography.labelLarge,
                color = MuzzzloColors.TextSecondary,
            )
        }
    }
}

/** The name of the period very large, "in a nutshell" under it, then the different tracks and the minutes. */
@Composable
private fun ColumnScope.CoverSlide(summary: PeriodSummary) {
    Spacer(Modifier.weight(COVER_TOP))
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FittedText(periodTitle(summary.period), SummaryType.Hero, MuzzzloTheme.accent.accent)
        SlideText(stringResource(R.string.summary_in_short), MaterialTheme.typography.headlineMedium)
        if (!summary.isFinished) {
            SlideText(
                text = stringResource(R.string.summary_so_far),
                style = MaterialTheme.typography.titleMedium,
                color = MuzzzloTheme.accent.accent,
            )
        }
    }
    Spacer(Modifier.weight(COVER_BETWEEN))
    CoverFigure(
        summary.trackCount,
        pluralStringResource(R.plurals.summary_tracks_caption, summary.trackCount),
    )
    Spacer(Modifier.weight(COVER_BETWEEN))
    val minutes = minutesOf(summary.playedMs)
    CoverFigure(minutes, pluralStringResource(R.plurals.summary_minutes_caption, minutes))
    Spacer(Modifier.weight(COVER_BOTTOM))
}

@Composable
private fun CoverFigure(
    value: Int,
    caption: String,
) {
    BigFigure(value.toString(), caption, valueStyle = SummaryType.Figure, captionStyle = SummaryType.Caption)
}

@Composable
private fun ColumnScope.TracksSlide(summary: PeriodSummary) {
    SlideTitle(stringResource(R.string.stats_top_tracks))
    TrackList(summary.tracks)
}

@Composable
private fun ColumnScope.AlbumsSlide(summary: PeriodSummary) {
    SlideTitle(stringResource(R.string.stats_top_albums))
    SlideList(summary.albums.size) { index, picture ->
        val album = summary.albums[index]
        SlideRow(index + 1, album.title, subtitle = null, plays = album.plays, pictureSize = picture) {
            SlideCover(CoverSource.Album(album.albumId), it)
        }
    }
}

@Composable
private fun ColumnScope.ArtistsSlide(summary: PeriodSummary) {
    SlideTitle(stringResource(R.string.stats_top_artists))
    ArtistList(summary.artists)
}
