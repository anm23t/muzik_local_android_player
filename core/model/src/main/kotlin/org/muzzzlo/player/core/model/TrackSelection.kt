package org.muzzzlo.player.core.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The tracks picked in a list (task 2.7.8). Picking is on while at least one track is picked: a long press on a row
 * starts it, a tap then picks or drops a row, dropping the last one ends it (assistant's decision).
 */
data class TrackSelection(
    val ids: Set<Long> = emptySet(),
) {
    /** The list is in picking mode. */
    val active: Boolean get() = ids.isNotEmpty()

    val count: Int get() = ids.size

    operator fun contains(trackId: Long): Boolean = trackId in ids

    /** [trackId] picked when it was not, dropped when it was. */
    fun toggled(trackId: Long): TrackSelection = TrackSelection(if (trackId in ids) ids - trackId else ids + trackId)

    /** Every track of the list [trackIds] picked. */
    fun withAll(trackIds: Collection<Long>): TrackSelection = TrackSelection(trackIds.toSet())

    /** Only the picked tracks still in the list [trackIds]; picking ends when none is left. */
    fun retainedIn(trackIds: Collection<Long>): TrackSelection {
        val kept = ids.intersect(trackIds.toSet())
        return if (kept.size == ids.size) this else TrackSelection(kept)
    }

    /** The picked tracks in the order of the list [tracks], each once. */
    fun pickedFrom(tracks: List<Track>): List<Track> = tracks.filter { it.id in ids }.distinctBy { it.id }
}

/** Holds a [TrackSelection] for the view model of a list and applies the gestures of the rows to it. */
class TrackSelector {
    private val state = MutableStateFlow(TrackSelection())
    val selection: StateFlow<TrackSelection> = state.asStateFlow()

    /** A long press on the row of [trackId]: starts picking with it, or picks or drops it while picking. */
    fun onLongPress(trackId: Long) = state.update { it.toggled(trackId) }

    /** A tap on the row of [trackId]: picks or drops it while picking; false (nothing done) otherwise. */
    fun onTap(trackId: Long): Boolean {
        if (!state.value.active) return false
        state.update { it.toggled(trackId) }
        return true
    }

    fun selectAll(trackIds: Collection<Long>) = state.update { it.withAll(trackIds) }

    /** Ends picking. */
    fun clear() = state.update { TrackSelection() }

    /** The list now holds [trackIds]; tracks gone from it are dropped. */
    fun retain(trackIds: Collection<Long>) = state.update { it.retainedIn(trackIds) }
}
