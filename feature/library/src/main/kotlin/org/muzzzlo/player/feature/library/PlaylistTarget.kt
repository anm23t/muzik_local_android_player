package org.muzzzlo.player.feature.library

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.designsystem.component.AddToPlaylist
import org.muzzzlo.player.core.designsystem.component.PlaylistChoice
import org.muzzzlo.player.core.model.PlaylistNames
import org.muzzzlo.player.core.model.PlaylistRepository

/** "Add to playlist" of the track menu for the track with [trackId]; writes run in [scope]. */
internal fun PlaylistRepository.addToPlaylist(
    scope: CoroutineScope,
    trackId: Long,
): AddToPlaylist = addToPlaylist(scope, listOf(trackId))

/**
 * "Add to playlist" for the tracks [trackIds] in this order (picked tracks, task 2.7.8); writes run in [scope],
 * [onDone] follows a write.
 */
internal fun PlaylistRepository.addToPlaylist(
    scope: CoroutineScope,
    trackIds: List<Long>,
    onDone: () -> Unit = {},
): AddToPlaylist =
    AddToPlaylist(
        load = { observePlaylists().first().map { PlaylistChoice(it.id, it.name) } },
        onAdd = { playlistId ->
            scope.launch {
                addTracks(playlistId, trackIds)
                onDone()
            }
        },
        onCreate = { name ->
            PlaylistNames.clean(name)?.let { clean ->
                scope.launch {
                    createWithTracks(clean, trackIds)
                    onDone()
                }
            }
        },
    )
