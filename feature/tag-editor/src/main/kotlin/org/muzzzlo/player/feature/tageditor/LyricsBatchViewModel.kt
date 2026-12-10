package org.muzzzlo.player.feature.tageditor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.ConsentGate
import org.muzzzlo.player.core.model.FoundLyrics
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.LyricsFileStore
import org.muzzzlo.player.core.model.LyricsRepository
import org.muzzzlo.player.core.model.LyricsSaveResult
import org.muzzzlo.player.core.model.LyricsSaver
import org.muzzzlo.player.core.model.OnlineLookup
import org.muzzzlo.player.core.model.OnlineLyricsSource
import org.muzzzlo.player.core.model.OnlineSource
import org.muzzzlo.player.core.model.OnlineSourceSwitches
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackTagRepository
import org.muzzzlo.player.core.tags.WritePermissionRequest
import javax.inject.Inject

/** What the screen "Find lyrics" of picked tracks is doing. */
enum class LyricsBatchPhase {
    Loading,

    /** Waits for "Start": the files are written without a preview. */
    Confirm,
    Searching,
    Writing,
    Finished,
}

/**
 * State of the screen "Find lyrics" of picked tracks (task 2.8.10).
 *
 * @property picked tracks picked in the list.
 * @property position the track in work, counted from 1, of [total] of the current phase.
 * @property wanted picked tracks without lyrics: the "M" of "found N of M".
 * @property skipped picked tracks that already have lyrics.
 * @property written tracks that got lyrics: the "N".
 * @property notWritten titles of the files that could not be written.
 * @property networkFailed the search ended after several failed requests in a row.
 * @property stopped the user pressed "Stop".
 * @property done the screen closes.
 */
data class LyricsBatchState(
    val phase: LyricsBatchPhase = LyricsBatchPhase.Loading,
    val picked: Int = 0,
    val position: Int = 0,
    val total: Int = 0,
    val wanted: Int = 0,
    val skipped: Int = 0,
    val written: Int = 0,
    val notWritten: List<String> = emptyList(),
    val networkFailed: Boolean = false,
    val permissionDenied: Boolean = false,
    val stopped: Boolean = false,
    val consent: OnlineSource? = null,
    val permissionRequest: WritePermissionRequest? = null,
    val done: Boolean = false,
) {
    val running: Boolean get() = phase == LyricsBatchPhase.Searching || phase == LyricsBatchPhase.Writing
}

/** A track and the lyrics found for it. */
private data class FoundFor(val track: Track, val text: String)

/** A search ends after this many failed requests in a row: there is no network or the service is down. */
private const val FAILURES_TO_STOP = 3

/**
 * Finds lyrics for tracks picked in a list (task 2.8.10): first it searches for every track that has none, then it
 * writes what was found into the lyrics tags, one file at a time through the safe operation. There is no preview, so
 * only a recording of the same length counts. One permission request covers the files to write; a file that asks
 * again (Android 10) gets its own. A file that fails does not undo the others: each is complete on its own.
 */
@HiltViewModel
class LyricsBatchViewModel
    @Inject
    constructor(
        private val source: OnlineLyricsSource,
        switches: OnlineSourceSwitches,
        private val library: LibraryRepository,
        private val lyrics: LyricsRepository,
        tags: TrackTagRepository,
        files: LyricsFileStore,
        private val permissions: WritePermissions,
        private val settings: SettingsRepository,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        private val ids: List<Long> =
            savedState.get<String>(BATCH_TRACK_IDS_ARG).orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }
        private val gate = ConsentGate(switches)
        private val saver = LyricsSaver(tags, files)
        private val mutableState = MutableStateFlow(LyricsBatchState())
        val state: StateFlow<LyricsBatchState> = mutableState.asStateFlow()

        private var tracks: List<Track> = emptyList()
        private var queue: List<FoundFor> = emptyList()
        private var next = 0

        /** "Stop" was pressed during the write: no further file is written. */
        private var stopWriting = false

        /** The file a request was already made for in the middle of the write; a second refusal fails it. */
        private var askedAt = -1

        init {
            viewModelScope.launch {
                gate.asking.collect { asking -> mutableState.update { it.copy(consent = asking) } }
            }
            viewModelScope.launch { load() }
        }

        private suspend fun load() {
            tracks = library.tracksByIds(ids)
            mutableState.update { it.copy(picked = tracks.size) }
            gate.run(OnlineSource.LRCLIB) {
                if (settings.settings.first().confirmBeforeWrite) {
                    mutableState.update { it.copy(phase = LyricsBatchPhase.Confirm) }
                } else {
                    search()
                }
            }
        }

        fun onConsent(agreed: Boolean) {
            viewModelScope.launch {
                gate.answer(agreed)
                if (!agreed) mutableState.update { it.copy(done = true) }
            }
        }

        fun onStart() {
            if (state.value.phase != LyricsBatchPhase.Confirm) return
            mutableState.update { it.copy(phase = LyricsBatchPhase.Searching) }
            viewModelScope.launch { search() }
        }

        /** Ends after the track in work; what is already written stays. */
        fun onStop() {
            if (!state.value.running) return
            // During the search "Stop" still writes what was found; during the write it ends it.
            stopWriting = state.value.phase == LyricsBatchPhase.Writing
            mutableState.update { it.copy(stopped = true) }
        }

        /** Back stops a run first, so its result is seen, and closes the screen otherwise. */
        fun onBack() {
            if (state.value.running) onStop() else mutableState.update { it.copy(done = true) }
        }

        /** The answer to [LyricsBatchState.permissionRequest]. */
        fun onPermissionResult(granted: Boolean) {
            mutableState.update { it.copy(permissionRequest = null) }
            if (granted) {
                viewModelScope.launch { write() }
            } else {
                mutableState.update { it.copy(permissionDenied = true) }
                finish()
            }
        }

        private suspend fun search() {
            mutableState.update { it.copy(phase = LyricsBatchPhase.Searching, total = tracks.size) }
            val found = mutableListOf<FoundFor>()
            var failures = 0
            var index = 0
            while (index < tracks.size && failures < FAILURES_TO_STOP && !state.value.stopped) {
                val track = tracks[index++]
                mutableState.update { it.copy(position = index) }
                if (lyrics.lyricsOf(track.id) != null) {
                    mutableState.update { it.copy(skipped = it.skipped + 1) }
                } else {
                    mutableState.update { it.copy(wanted = it.wanted + 1) }
                    val answer = source.find(track.lyricsQuery())
                    failures = if (answer == OnlineLookup.Failed) failures + 1 else 0
                    textOf(answer)?.let { found += FoundFor(track, it) }
                }
            }
            if (failures == FAILURES_TO_STOP) mutableState.update { it.copy(networkFailed = true) }
            queue = found
            if (queue.isEmpty()) finish() else askPermission()
        }

        /** The words of an answer; null for no answer and for a track without words. */
        private fun textOf(answer: OnlineLookup<FoundLyrics>): String? =
            ((answer as? OnlineLookup.Found)?.value as? FoundLyrics.Text)?.text

        /** Asks for the files still to write, or goes on when the system has nothing to ask. */
        private suspend fun askPermission() {
            mutableState.update { it.copy(phase = LyricsBatchPhase.Writing, total = queue.size, position = next + 1) }
            when (val request = permissions.requestFor(queue.drop(next).map { it.track.uri })) {
                WritePermissionRequest.NotNeeded -> write()
                else -> mutableState.update { it.copy(permissionRequest = request) }
            }
        }

        private suspend fun write() {
            while (next < queue.size && !stopWriting) {
                mutableState.update { it.copy(position = next + 1) }
                val item = queue[next]
                val result = saver.saveToTag(item.track.id, item.text)
                if (result == LyricsSaveResult.NeedsPermission && askedAt != next) {
                    askedAt = next
                    askForOne(item)
                    return
                }
                mutableState.update {
                    if (result == LyricsSaveResult.Saved) {
                        it.copy(written = it.written + 1)
                    } else {
                        it.copy(notWritten = it.notWritten + item.track.title)
                    }
                }
                next++
            }
            finish()
        }

        private suspend fun askForOne(item: FoundFor) {
            when (val request = permissions.requestFor(listOf(item.track.uri))) {
                // The system has nothing to ask: try once more, a second refusal is counted as a failed file.
                WritePermissionRequest.NotNeeded -> write()
                else -> mutableState.update { it.copy(permissionRequest = request) }
            }
        }

        private fun finish() = mutableState.update { it.copy(phase = LyricsBatchPhase.Finished) }
    }
