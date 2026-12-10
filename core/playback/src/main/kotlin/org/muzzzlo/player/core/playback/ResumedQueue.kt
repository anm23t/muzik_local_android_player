package org.muzzzlo.player.core.playback

import org.muzzzlo.player.core.model.RepeatMode
import org.muzzzlo.player.core.model.Track

/**
 * A saved queue ready to be put into a player: by the app when it connects, and by the service itself when a play
 * command comes with an empty player (task 2.8.6: the play button of the widget after the process was killed).
 *
 * @property startIndex where the saved current track is now; 0 with [startPositionMs] 0 when it is gone.
 */
internal data class ResumedQueue(
    val tracks: List<Track>,
    val startIndex: Int,
    val startPositionMs: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: RepeatMode,
    val originalIds: List<Long>?,
)

/**
 * The queue to resume from [saved] with the [tracks] still in the library; null when none of them is left.
 * The saved queue is in play order already, so with shuffle on it is not mixed again ([ResumedQueue.originalIds]).
 */
internal fun resumedQueue(
    saved: SavedPlayback,
    tracks: List<Track>,
): ResumedQueue? {
    if (tracks.isEmpty()) return null
    val index = restoredIndex(saved, tracks.map { it.id })
    return ResumedQueue(
        tracks = tracks,
        startIndex = index ?: 0,
        startPositionMs = if (index != null) saved.positionMs else 0,
        shuffleEnabled = saved.shuffleEnabled,
        repeatMode = saved.repeatMode,
        originalIds = saved.originalIds?.takeIf { saved.shuffleEnabled },
    )
}
