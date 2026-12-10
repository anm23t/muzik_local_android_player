package org.muzzzlo.player.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.muzzzlo.player.core.designsystem.component.CoverImage
import org.muzzzlo.player.core.designsystem.component.CoverSource
import org.muzzzlo.player.core.designsystem.component.PickedTracksBar
import org.muzzzlo.player.core.designsystem.component.ScreenFrame
import org.muzzzlo.player.core.designsystem.component.SectionTitle
import org.muzzzlo.player.core.designsystem.component.TrackRow
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens

/**
 * All tracks of the library, or of one artist when opened from the artist card. Not in the mockup
 * (DESIGN.md, section 7): the frame and title of the album list (15:3) with the track rows of the album card
 * (4:337, 4:361), artists under the title. A long press on a row starts picking tracks (task 2.7.8): the header
 * becomes [PickedTracksBar].
 *
 * @param miniPlayer the mini player of `feature:player`, passed in by the app.
 * @param onEditTracks opens the tag editor of the picked tracks.
 * @param onRenameFiles opens the renaming of the picked tracks; null leaves the button out.
 */
@Composable
fun TracksScreen(
    onBack: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onEditTags: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
    miniPlayer: @Composable () -> Unit,
    onEditTracks: (List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    onRenameFiles: ((List<Long>) -> Unit)? = null,
    viewModel: TracksViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    BackHandler(enabled = selection.active, onBack = viewModel::onSelectionClosed)
    val openMenu =
        rememberTrackMenu(
            viewModel::onTrackAction,
            onOpenAlbum,
            onEditTags,
            viewModel::artistChoices,
            onOpenArtist,
            viewModel::addToPlaylist,
            viewModel::trackMarks,
        )
    val unknownArtist = stringResource(R.string.unknown_artist)

    ScreenFrame(modifier) {
        if (selection.active) {
            PickedTracksBar(
                count = selection.count,
                onClose = viewModel::onSelectionClosed,
                onSelectAll = viewModel::onSelectAll,
                onEditTags = { onEditTracks(viewModel.takePicked()) },
                addToPlaylist = viewModel::addPickedToPlaylist,
                takePicked = viewModel::takePicked,
                onRenameFiles = onRenameFiles?.let { rename -> { rename(viewModel.takePicked()) } },
            )
        } else {
            ScreenHeader(onBack = onBack)
        }
        SectionTitle(state.artistName ?: stringResource(R.string.tracks_title))
        ContentWithMiniPlayer(miniPlayer) {
            if (state.isLoaded && state.tracks.isEmpty()) {
                Notice(stringResource(R.string.library_empty))
            } else {
                LazyColumn(
                    contentPadding = MiniPlayerClearance,
                    verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.TinyGap),
                ) {
                    itemsIndexed(state.tracks, key = { _, track -> track.id }) { index, track ->
                        TrackRow(
                            title = track.title,
                            ratingTenths = track.ratingTenths,
                            onClick = { viewModel.onTrackClicked(index) },
                            subtitle = track.artistsText.ifEmpty { unknownArtist },
                            cover = { CoverImage(CoverSource.Track(track.id), it) },
                            isCurrent = track.id == state.currentTrackId,
                            onMoreClick = { openMenu(track) }.takeUnless { selection.active },
                            onLongClick = { viewModel.onTrackLongPressed(track.id) },
                            selected = track.id in selection,
                        )
                    }
                }
            }
        }
    }
}
