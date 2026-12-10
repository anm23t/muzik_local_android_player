package org.muzzzlo.player.feature.library

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.muzzzlo.player.core.designsystem.component.AlbumRow
import org.muzzzlo.player.core.designsystem.component.CoverImage
import org.muzzzlo.player.core.designsystem.component.CoverSource
import org.muzzzlo.player.core.designsystem.component.SectionTitle
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.model.Album
import org.muzzzlo.player.core.model.HoursMinutes

/**
 * Album list (15:3). The list scrolls under the mini player.
 *
 * @param miniPlayer the mini player of `feature:player`, passed in by the app.
 */
@Composable
fun AlbumListScreen(
    onBack: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    miniPlayer: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AlbumListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SortableListScreen(
        title = R.string.albums_title,
        sort = state.sort,
        fields = AlbumSortField.entries,
        label = { it.label },
        onSortChosen = viewModel::onSortChosen,
        onBack = onBack,
        isEmpty = state.isLoaded && state.albums.isEmpty() && state.singles.isEmpty(),
        miniPlayer = miniPlayer,
        modifier = modifier,
    ) {
        albumRows(state.albums, onOpenAlbum)
        if (state.singles.isNotEmpty()) {
            item(key = SINGLES_TITLE_KEY) {
                // The gap parts the sections; the page title already stands over a page of singles only.
                val gap = if (state.albums.isEmpty()) 0.dp else MuzzzloDimens.SectionGap
                SectionTitle(stringResource(R.string.artist_singles), Modifier.padding(top = gap))
            }
            albumRows(state.singles, onOpenAlbum)
        }
    }
}

private const val SINGLES_TITLE_KEY = "singles"

private fun LazyListScope.albumRows(
    albums: List<Album>,
    onOpenAlbum: (Long) -> Unit,
) = items(albums, key = { it.id }) { album ->
    AlbumRow(
        title = album.title,
        subtitle = albumSubtitle(album),
        onClick = { onOpenAlbum(album.id) },
        ratingTenths = album.ratingTenths,
        cover = { CoverImage(CoverSource.Album(album.id), it) },
    )
}

private val AlbumSortField.label: Int
    get() =
        when (this) {
            AlbumSortField.Title -> R.string.albums_sort_title_field
            AlbumSortField.Artist -> R.string.albums_sort_artist
            AlbumSortField.Year -> R.string.albums_sort_year
            AlbumSortField.TrackCount -> R.string.albums_sort_track_count
            AlbumSortField.DateAdded -> R.string.albums_sort_date_added
            AlbumSortField.Rating -> R.string.albums_sort_rating
        }

/** Album artists under the title; the mockup shows only them, the number of tracks is on the card. */
@Composable
internal fun albumSubtitle(album: Album): String = album.artistsText.ifEmpty { stringResource(R.string.unknown_artist) }

/** "13 tracks". */
@Composable
internal fun trackCountText(count: Int): String = pluralStringResource(R.plurals.library_track_count, count, count)

/** "47 min", "1 h 12 min", "2 h" (task 2.7.13). */
@Composable
internal fun durationText(duration: HoursMinutes): String =
    when {
        duration.hours == 0L -> stringResource(R.string.album_duration_minutes, duration.minutes)
        duration.minutes == 0L -> stringResource(R.string.album_duration_hours, duration.hours)
        else -> stringResource(R.string.album_duration_hours_minutes, duration.hours, duration.minutes)
    }
