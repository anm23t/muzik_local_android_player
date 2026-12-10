package org.muzzzlo.player.feature.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.muzzzlo.player.core.designsystem.component.ActionRow
import org.muzzzlo.player.core.designsystem.component.ArtistPhoto
import org.muzzzlo.player.core.designsystem.component.ArtistPhotoPlaceholder
import org.muzzzlo.player.core.designsystem.component.CoverCard
import org.muzzzlo.player.core.designsystem.component.CoverImage
import org.muzzzlo.player.core.designsystem.component.CoverSource
import org.muzzzlo.player.core.designsystem.component.MuzzzloDialog
import org.muzzzlo.player.core.designsystem.component.PillButton
import org.muzzzlo.player.core.designsystem.component.RatingPill
import org.muzzzlo.player.core.designsystem.component.RoundIconButton
import org.muzzzlo.player.core.designsystem.component.RoundIconButtonSize
import org.muzzzlo.player.core.designsystem.component.ScreenFrame
import org.muzzzlo.player.core.designsystem.component.TrackRow
import org.muzzzlo.player.core.designsystem.component.shareTracks
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.model.Album
import org.muzzzlo.player.core.model.HoursMinutes
import org.muzzzlo.player.core.model.Track
import java.util.Locale
import org.muzzzlo.player.core.designsystem.R as DesignR

/**
 * Album card (4:311): cover, title, album artist, year, number of tracks, "Play" and the tracks.
 * A track row shows its own artists only when they differ from the album artists.
 *
 * @param onOpenArtist opens the card of the album artist with this name.
 * @param onOpenArtistById opens the card of the artist with this id (track menu).
 * @param onEditAlbumTags opens the editor that changes the tags of every track of the album (id of the album).
 * @param onTagsFromMusicBrainz opens "Tags from MusicBrainz" of the album (task 2.8.9; id of the album).
 * @param miniPlayer the mini player of `feature:player`, passed in by the app.
 */
@Composable
fun AlbumScreen(
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenArtistById: (Long) -> Unit,
    onEditTags: (Long) -> Unit,
    onEditAlbumTags: (Long) -> Unit,
    miniPlayer: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onRenameFiles: ((List<Long>) -> Unit)? = null,
    onTagsFromMusicBrainz: ((Long) -> Unit)? = null,
    viewModel: AlbumViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pencilMenuOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val openMenu =
        rememberTrackMenu(
            viewModel::onTrackAction,
            // The album card is already open.
            null,
            onEditTags,
            viewModel::artistChoices,
            onOpenArtistById,
            viewModel::addToPlaylist,
            viewModel::trackMarks,
        )

    // The pencil offers the album tags and, since task 2.7.9, renaming the files of the album.
    val menuAlbum = state.album
    if (pencilMenuOpen && menuAlbum != null && onRenameFiles != null) {
        MuzzzloDialog(title = menuAlbum.title, onDismiss = { pencilMenuOpen = false }) {
            ActionRow(
                icon = DesignR.drawable.ic_pencil,
                text = stringResource(R.string.album_edit_tags),
                onClick = {
                    pencilMenuOpen = false
                    onEditAlbumTags(menuAlbum.id)
                },
            )
            onTagsFromMusicBrainz?.let { open ->
                ActionRow(
                    icon = DesignR.drawable.ic_search,
                    text = stringResource(R.string.album_tags_musicbrainz),
                    onClick = {
                        pencilMenuOpen = false
                        open(menuAlbum.id)
                    },
                )
            }
            ActionRow(
                icon = DesignR.drawable.ic_file_pen,
                text = stringResource(R.string.album_rename_files),
                onClick = {
                    pencilMenuOpen = false
                    onRenameFiles(state.tracks.map { it.id })
                },
            )
        }
    }
    ScreenFrame(modifier) {
        ScreenHeader(onBack = onBack) { HomeButton(onHome) }
        val album = state.album
        if (album == null) {
            if (state.isLoaded) Notice(stringResource(R.string.album_not_found), Modifier.weight(1f))
            return@ScreenFrame
        }
        AlbumHeader(album, state.artistPhotos, onOpenArtist)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(DesignR.drawable.ic_folder_check),
                contentDescription = null,
                modifier = Modifier.size(MuzzzloDimens.SmallIcon),
                tint = MuzzzloColors.TextSecondary,
            )
            Spacer(Modifier.size(MuzzzloDimens.SmallGap))
            Text(
                text = albumCountText(album.trackCount, state.duration),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MuzzzloColors.TextSecondary,
            )
            RoundIconButton(
                icon = DesignR.drawable.ic_share,
                contentDescription = stringResource(R.string.album_share),
                onClick = { context.shareTracks(state.tracks.map { it.uri }) },
                size = RoundIconButtonSize.Small,
            )
            Spacer(Modifier.size(MuzzzloDimens.ItemGap))
            RoundIconButton(
                icon = DesignR.drawable.ic_pencil,
                contentDescription = stringResource(R.string.album_edit_tags),
                onClick = { if (onRenameFiles == null) onEditAlbumTags(album.id) else pencilMenuOpen = true },
                size = RoundIconButtonSize.Small,
            )
            Spacer(Modifier.size(MuzzzloDimens.ItemGap))
            PillButton(
                text = stringResource(R.string.album_play),
                onClick = viewModel::onPlayAlbum,
                icon = DesignR.drawable.ic_play,
            )
        }
        ContentWithMiniPlayer(miniPlayer) {
            LazyColumn(
                contentPadding = MiniPlayerClearance,
                verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.TinyGap),
            ) {
                itemsIndexed(state.tracks, key = { _, track -> track.id }) { index, track ->
                    TrackRow(
                        title = track.title,
                        ratingTenths = track.ratingTenths,
                        onClick = { viewModel.onTrackClicked(index) },
                        number = trackNumberText(track, index),
                        subtitle = track.artistsText.takeIf { track.artists != album.artists && it.isNotEmpty() },
                        isCurrent = track.id == state.currentTrackId,
                        onMoreClick = { openMenu(track) },
                        // Dark rows look heavy on the colored live background (owner's remark).
                        transparent = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumHeader(
    album: Album,
    artistPhotos: List<String?>,
    onOpenArtist: (String) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.SectionGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverCard(
            modifier = Modifier.size(MuzzzloDimens.AlbumCardCover),
            shape = MuzzzloDimens.MiniPlayerShape,
            coverShape = MuzzzloDimens.TileShape,
            inset = MuzzzloDimens.AlbumCardInset,
            cover = { CoverImage(CoverSource.Album(album.id), it, MuzzzloDimens.TileShape) },
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.SmallGap)) {
            Text(
                text = album.title,
                style = MaterialTheme.typography.titleMedium,
                color = MuzzzloColors.TextPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (album.artists.isEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ItemGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ArtistPhotoPlaceholder(MuzzzloDimens.InlineArtistPhoto)
                    Text(
                        text = albumSubtitle(album),
                        style = MaterialTheme.typography.titleSmall,
                        color = MuzzzloColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                AlbumArtists(album.artists, artistPhotos, onOpenArtist)
            }
            album.year?.let { year ->
                Text(
                    text = year.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MuzzzloColors.TextSecondary,
                )
            }
            album.ratingTenths?.let { RatingPill(it) }
        }
    }
}

/** Each album artist as a photo with the name after it (4:311); a tap on the pair opens the artist card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlbumArtists(
    names: List<String>,
    photos: List<String?>,
    onOpenArtist: (String) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap),
        verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.TinyGap),
    ) {
        names.forEachIndexed { index, name ->
            Row(
                Modifier.clickable { onOpenArtist(name) },
                horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ItemGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtistPhoto(photos.getOrNull(index), MuzzzloDimens.InlineArtistPhoto)
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MuzzzloColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** "13 tracks · 47 min" under the album card; only the number of tracks while no length is known. */
@Composable
private fun albumCountText(
    trackCount: Int,
    duration: HoursMinutes?,
): String {
    val count = trackCountText(trackCount)
    return if (duration == null) {
        count
    } else {
        stringResource(
            R.string.album_count_and_duration,
            count,
            durationText(duration),
        )
    }
}

/** Two-digit track number as in the mockup ("01"); the position stands in when the tag is missing. */
private fun trackNumberText(
    track: Track,
    index: Int,
): String = String.format(Locale.ROOT, "%02d", track.trackNumber ?: (index + 1))
