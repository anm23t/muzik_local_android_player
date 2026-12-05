package org.muzzzlo.player.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import org.muzzzlo.player.core.designsystem.component.CoverSource
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme
import org.muzzzlo.player.core.model.PeriodSummary

/** The places of the final slide: the top track, album and artist, and under them the figures. */
private const val FINAL_ROWS = 3

/** A picture of the final slide never takes more than this share of the width. */
private const val FINAL_PICTURE_SHARE = 0.32f

/**
 * The final slide of a summary (tasks 2.5.12, 2.6.6, 2.6.11): the top track, album and artist, the minutes and the
 * favorite genre, centered and spread over the whole height of the slide; the pictures grow with the room.
 */
@Composable
internal fun ColumnScope.FinalSlide(summary: PeriodSummary) {
    SlideTitle(stringResource(R.string.summary_final_title))
    SlideText(
        text = periodTitle(summary.period),
        style = MaterialTheme.typography.titleMedium,
        color = MuzzzloColors.TextSecondary,
    )
    BoxWithConstraints(
        Modifier.weight(FINAL_ROWS.toFloat()).fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val room = ((maxHeight - MuzzzloDimens.SectionGap * (FINAL_ROWS - 1)) / FINAL_ROWS).coerceAtLeast(0.dp)
        FinalRows(summary, min(room, maxWidth * FINAL_PICTURE_SHARE))
    }
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.SectionGap)) {
            FinalFigure(
                stringResource(R.string.summary_minutes_label),
                minutesOf(summary.playedMs).toString(),
                Modifier.weight(1f),
            )
            summary.favoriteGenre?.let {
                FinalFigure(stringResource(R.string.summary_genre_label), it, Modifier.weight(1f))
            }
        }
    }
}

/** The pictures with their names: one left edge, the block as wide as its widest row. */
@Composable
private fun FinalRows(
    summary: PeriodSummary,
    picture: Dp,
) {
    Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
        summary.topTrack?.let { track ->
            FinalRow(stringResource(R.string.summary_top_track), track.title, picture) {
                SlideCover(track.trackId?.let { CoverSource.Track(it) }, it)
            }
        }
        summary.topAlbum?.let { album ->
            FinalRow(stringResource(R.string.summary_top_album), album.title, picture) {
                SlideCover(CoverSource.Album(album.albumId), it)
            }
        }
        summary.topArtist?.let { artist ->
            FinalRow(stringResource(R.string.summary_top_artist), artist.name, picture) {
                ArtistPicture(artist, it)
            }
        }
    }
}

@Composable
private fun FinalRow(
    label: String,
    name: String,
    pictureSize: Dp,
    picture: @Composable (Dp) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        picture(pictureSize)
        Column(Modifier.weight(1f, fill = false)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MuzzzloColors.TextSecondary)
            Text(
                text = name,
                style = MaterialTheme.typography.titleLarge,
                color = MuzzzloColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FinalFigure(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        SlideText(label, MaterialTheme.typography.bodyMedium, MuzzzloColors.TextSecondary)
        SlideText(value, MaterialTheme.typography.headlineMedium, MuzzzloTheme.accent.accent, maxLines = 1)
    }
}
