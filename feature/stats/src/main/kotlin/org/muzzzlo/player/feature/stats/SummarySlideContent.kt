package org.muzzzlo.player.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import org.muzzzlo.player.core.designsystem.component.CoverSource
import org.muzzzlo.player.core.designsystem.component.SectionTitle
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme
import org.muzzzlo.player.core.model.PeriodSummary

private const val MS_PER_MINUTE = 60_000L

/** Whole minutes of [ms], as the summary shows them. */
internal fun minutesOf(ms: Long): Int = (ms / MS_PER_MINUTE).toInt()

/**
 * One slide of the summary (tasks 2.5.12, 2.6.6, 2.6.8, no mockup, DESIGN.md, section 7). The content takes the
 * whole height of the slide; the name of the app is only at the bottom of the final slide. Everything here goes into
 * the shared picture, the live background is drawn around it.
 *
 * @param timeSec the clock of the effect of the slide.
 */
@Composable
internal fun SummarySlideContent(
    slide: SummarySlide,
    summary: PeriodSummary,
    timeSec: () -> Float,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        SlideEffect(final = slide == SummarySlide.FINAL, timeSec = timeSec, modifier = Modifier.matchParentSize())
        Column(
            Modifier.fillMaxSize().padding(MuzzzloDimens.FrameInnerPadding),
            verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.SectionGap),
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
                Text(
                    text = stringResource(R.string.summary_app_name),
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MuzzzloColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.CoverSlide(summary: PeriodSummary) {
    Spacer(Modifier.weight(1f))
    Text(
        text = periodTitle(summary.period),
        style = MaterialTheme.typography.displaySmall,
        color = MuzzzloColors.TextPrimary,
    )
    if (!summary.isFinished) {
        Text(
            text = stringResource(R.string.summary_so_far),
            style = MaterialTheme.typography.titleMedium,
            color = MuzzzloTheme.accent.accent,
        )
    }
    Spacer(Modifier.weight(1f))
    BigFigure(summary.plays.toString(), pluralStringResource(R.plurals.summary_plays_caption, summary.plays))
    val minutes = minutesOf(summary.playedMs)
    BigFigure(minutes.toString(), pluralStringResource(R.plurals.summary_minutes_caption, minutes))
    Spacer(Modifier.weight(1f))
}

/** A big number in the accent with its caption under it. */
@Composable
internal fun BigFigure(
    value: String,
    caption: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.displaySmall,
            color = MuzzzloTheme.accent.accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(caption, style = MaterialTheme.typography.titleSmall, color = MuzzzloColors.TextPrimary)
    }
}

@Composable
private fun ColumnScope.TracksSlide(summary: PeriodSummary) {
    SectionTitle(stringResource(R.string.stats_top_tracks))
    TrackList(summary.tracks)
}

@Composable
private fun ColumnScope.AlbumsSlide(summary: PeriodSummary) {
    SectionTitle(stringResource(R.string.stats_top_albums))
    SlideList(summary.albums.size) { index, picture ->
        val album = summary.albums[index]
        SlideRow(index + 1, album.title, subtitle = null, plays = album.plays, pictureSize = picture) {
            SlideCover(CoverSource.Album(album.albumId), it)
        }
    }
}

@Composable
private fun ColumnScope.ArtistsSlide(summary: PeriodSummary) {
    SectionTitle(stringResource(R.string.stats_top_artists))
    ArtistList(summary.artists)
}
