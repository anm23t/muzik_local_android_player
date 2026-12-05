package org.muzzzlo.player.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import org.muzzzlo.player.core.designsystem.component.ArtistPhoto
import org.muzzzlo.player.core.designsystem.component.CoverImage
import org.muzzzlo.player.core.designsystem.component.CoverSource
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme
import org.muzzzlo.player.core.model.ArtistImage
import org.muzzzlo.player.core.model.PeriodSummary
import org.muzzzlo.player.core.model.SummaryArtist
import org.muzzzlo.player.core.model.SummaryTrack

/** A picture in a list never takes more than this share of the width, however tall the row is. */
private const val PICTURE_MAX_WIDTH_SHARE = 0.28f

/** Tracks as a ranked list; with [fill] it spreads over the rest of the slide. */
@Composable
internal fun ColumnScope.TrackList(
    tracks: List<SummaryTrack>,
    fill: Boolean = true,
) {
    SlideList(tracks.size, fill) { index, picture ->
        val track = tracks[index]
        SlideRow(index + 1, track.title, track.artists.joinToString(", "), track.plays, picture) {
            SlideCover(track.trackId?.let { CoverSource.Track(it) }, it)
        }
    }
}

/** Artists as a ranked list; with [fill] it spreads over the rest of the slide. */
@Composable
internal fun ColumnScope.ArtistList(
    artists: List<SummaryArtist>,
    fill: Boolean = true,
) {
    SlideList(artists.size, fill) { index, picture ->
        val artist = artists[index]
        SlideRow(index + 1, artist.name, subtitle = null, plays = artist.plays, pictureSize = picture) {
            ArtistPicture(artist, it)
        }
    }
}

/**
 * The rows of a list share the rest of the height of the slide (task 2.6.6): a row is as tall as one of
 * [PeriodSummary.TOP] places, so a short list keeps the look of a full one; the picture fills the row up to a share
 * of the width. The rows share a left edge and the list as wide as its widest row stands in the middle (task 2.6.11).
 *
 * @param fill takes all the room even when the rows do not; without it the list is as tall as its rows and the
 *   slide can center it.
 */
@Composable
internal fun ColumnScope.SlideList(
    count: Int,
    fill: Boolean = true,
    row: @Composable (index: Int, pictureSize: Dp) -> Unit,
) {
    BoxWithConstraints(Modifier.weight(1f, fill = fill).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        val gap = MuzzzloDimens.ContentGap
        val places = maxOf(count, PeriodSummary.TOP)
        // Never below zero: a slide squeezed by a large font would otherwise get a negative size and crash.
        val rowHeight = ((maxHeight - gap * (places - 1)) / places).coerceAtLeast(0.dp)
        val picture = min(rowHeight, maxWidth * PICTURE_MAX_WIDTH_SHARE)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            repeat(count) { index ->
                Box(Modifier.height(rowHeight), contentAlignment = Alignment.CenterStart) { row(index, picture) }
            }
        }
    }
}

/** A cover of a slide: square with the corners of 4 dp (task 2.6.6, owner's decision). */
@Composable
internal fun SlideCover(
    source: CoverSource?,
    size: Dp,
) {
    CoverImage(
        source = source,
        modifier = Modifier.size(size).clip(MuzzzloDimens.SummaryCoverShape),
        placeholderShape = MuzzzloDimens.SummaryCoverShape,
    )
}

/** The photo of the artist (round, as in the lists), else the cover of their album, else the placeholder. */
@Composable
internal fun ArtistPicture(
    artist: SummaryArtist,
    size: Dp,
) {
    when (val image = artist.image) {
        is ArtistImage.Photo -> ArtistPhoto(image.path, size)
        is ArtistImage.AlbumCover -> SlideCover(CoverSource.Album(image.albumId), size)
        null -> SlideCover(null, size)
    }
}

/** A place of a list: the rank, the picture, the name with a second line and the listens. */
@Composable
internal fun SlideRow(
    rank: Int,
    title: String,
    subtitle: String?,
    plays: Int,
    pictureSize: Dp,
    picture: @Composable (Dp) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = rank.toString(),
            modifier = Modifier.width(MuzzzloDimens.TrackNumberWidth),
            style = MaterialTheme.typography.titleMedium,
            color = MuzzzloTheme.accent.accent,
        )
        picture(pictureSize)
        Column(Modifier.weight(1f, fill = false)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MuzzzloColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            SlideRowDetails(subtitle?.ifEmpty { null }, playsText(plays))
        }
    }
}

/**
 * "Artists · 9 plays"; when both do not fit one line the listens go under the artists, so they are never cut
 * (task 2.6.11).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SlideRowDetails(
    subtitle: String?,
    plays: String,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.SmallGap)) {
        if (subtitle != null) {
            SlideRowDetail("$subtitle ·")
        }
        SlideRowDetail(plays)
    }
}

@Composable
private fun SlideRowDetail(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MuzzzloColors.TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
