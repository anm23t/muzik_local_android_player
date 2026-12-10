package org.muzzzlo.player.feature.tageditor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.ConsentGate
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.LyricsFileStore
import org.muzzzlo.player.core.model.LyricsQuery
import org.muzzzlo.player.core.model.LyricsSaveResult
import org.muzzzlo.player.core.model.LyricsSaver
import org.muzzzlo.player.core.model.OnlineLyricsSource
import org.muzzzlo.player.core.model.OnlineSource
import org.muzzzlo.player.core.model.OnlineSourceSwitches
import org.muzzzlo.player.core.model.TagWriteResult
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackTagRepository
import org.muzzzlo.player.core.tags.WritePermissionRequest
import javax.inject.Inject

/**
 * State of the screen "Find lyrics online" of one track.
 *
 * @property consent the consent window is shown for this source.
 * @property problem why the lyrics were not written.
 * @property done the screen closes: the lyrics are written, or the user did not turn lrclib.net on.
 */
data class LyricsFindState(
    val title: String = "",
    val artists: String = "",
    val search: LyricsSearch? = null,
    val consent: OnlineSource? = null,
    val saving: Boolean = false,
    val permissionRequest: WritePermissionRequest? = null,
    val problem: WriteProblem? = null,
    val done: Boolean = false,
) {
    val canSave: Boolean get() = search is LyricsSearch.Found && !saving
}

/**
 * The screen behind "Find lyrics online" of the player (task 2.8.10): searches for the track at once, shows what was
 * found and writes it into the lyrics tag on "Save", through the safe operation. The preview is the confirmation.
 */
@HiltViewModel
class LyricsFindViewModel
    @Inject
    constructor(
        source: OnlineLyricsSource,
        switches: OnlineSourceSwitches,
        private val library: LibraryRepository,
        tags: TrackTagRepository,
        files: LyricsFileStore,
        private val permissions: WritePermissions,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        private val trackId: Long = checkNotNull(savedState[TRACK_ID_ARG])
        private val gate = ConsentGate(switches)
        private val lookup = LyricsLookup(source, gate, viewModelScope)
        private val saver = LyricsSaver(tags, files)
        private val mutableState = MutableStateFlow(LyricsFindState())
        val state: StateFlow<LyricsFindState> = mutableState.asStateFlow()

        private var track: Track? = null

        /** The user already allowed the write once: a second refusal is reported instead of asking again. */
        private var permissionGranted = false

        init {
            viewModelScope.launch {
                lookup.search.collect { search -> mutableState.update { it.copy(search = search) } }
            }
            viewModelScope.launch {
                gate.asking.collect { source -> mutableState.update { it.copy(consent = source) } }
            }
            viewModelScope.launch { load() }
        }

        private suspend fun load() {
            val found = library.tracksByIds(listOf(trackId)).firstOrNull()
            if (found == null) {
                mutableState.update { it.copy(done = true) }
                return
            }
            track = found
            mutableState.update { it.copy(title = found.title, artists = found.artists.joinToString(", ")) }
            lookup.find(found.lyricsQuery())
        }

        fun onConsent(agreed: Boolean) {
            viewModelScope.launch {
                gate.answer(agreed)
                if (!agreed) mutableState.update { it.copy(done = true) }
            }
        }

        fun onRetry() {
            track?.let { lookup.find(it.lyricsQuery()) }
        }

        fun onSave() {
            val found = state.value.search as? LyricsSearch.Found ?: return
            if (state.value.saving) return
            mutableState.update { it.copy(saving = true) }
            viewModelScope.launch {
                val result = saver.saveToTag(trackId, found.text)
                mutableState.update { it.copy(saving = false) }
                when (result) {
                    LyricsSaveResult.Saved -> mutableState.update { it.copy(done = true) }
                    LyricsSaveResult.NeedsPermission ->
                        if (permissionGranted) showProblem(WriteProblem.PermissionDenied) else askPermission()
                    // Only a write into a lyrics file needs the folder; the tag never does.
                    LyricsSaveResult.NeedsFolderAccess -> showProblem(WriteProblem.PermissionDenied)
                    is LyricsSaveResult.Failed ->
                        showProblem(WriteProblem.Failed(result.tagResult ?: TagWriteResult.Unreadable))
                }
            }
        }

        /** The answer to [LyricsFindState.permissionRequest]. */
        fun onPermissionResult(granted: Boolean) {
            mutableState.update { it.copy(permissionRequest = null) }
            if (granted) {
                permissionGranted = true
                onSave()
            } else {
                showProblem(WriteProblem.PermissionDenied)
            }
        }

        fun onDismissProblem() = mutableState.update { it.copy(problem = null) }

        private suspend fun askPermission() {
            when (val request = track?.uri?.let { permissions.requestFor(listOf(it)) }) {
                null -> showProblem(WriteProblem.PermissionDenied)
                // The system has nothing to ask: try once more, a second refusal is reported.
                WritePermissionRequest.NotNeeded -> onPermissionResult(granted = true)
                else -> mutableState.update { it.copy(permissionRequest = request) }
            }
        }

        private fun showProblem(problem: WriteProblem) = mutableState.update { it.copy(problem = problem) }
    }

/** What goes out to find the lyrics of this track: the first artist, the title, the album and the length. */
internal fun Track.lyricsQuery(): LyricsQuery =
    LyricsQuery(artists.firstOrNull().orEmpty(), title, albumTitle.orEmpty(), durationMs)
