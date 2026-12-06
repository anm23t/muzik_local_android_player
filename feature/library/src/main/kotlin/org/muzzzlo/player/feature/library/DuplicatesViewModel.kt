package org.muzzzlo.player.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.DuplicateGroup
import org.muzzzlo.player.core.model.DuplicateRepository
import org.muzzzlo.player.core.model.DuplicateTrack
import org.muzzzlo.player.core.model.Duplicates
import javax.inject.Inject

private const val DUPLICATES_STOP_TIMEOUT_MS = 5_000L

/**
 * What the duplicates screen shows.
 *
 * @property groups null while the search runs.
 */
data class DuplicatesUiState(
    val groups: List<DuplicateGroup>? = null,
)

/**
 * The duplicates of the library (task 2.7.10). "Not duplicates" hides a group; deleting a copy is done by the track
 * deleter of the app, told which copy takes over its data ([keeperFor]).
 */
@HiltViewModel
class DuplicatesViewModel
    @Inject
    constructor(
        private val duplicates: DuplicateRepository,
    ) : ViewModel() {
        val state: StateFlow<DuplicatesUiState> =
            duplicates.observeGroups()
                .map { DuplicatesUiState(it) }
                .stateIn(
                    viewModelScope,
                    SharingStarted.WhileSubscribed(DUPLICATES_STOP_TIMEOUT_MS),
                    DuplicatesUiState(),
                )

        fun onNotDuplicates(group: DuplicateGroup) {
            viewModelScope.launch { duplicates.dismiss(group) }
        }

        /** The copy that takes over the listens, marks and playlist places when [track] of [group] is deleted. */
        fun keeperFor(
            group: DuplicateGroup,
            track: DuplicateTrack,
        ): DuplicateTrack? = Duplicates.keeperAfterDeleting(group, track.trackId)
    }
