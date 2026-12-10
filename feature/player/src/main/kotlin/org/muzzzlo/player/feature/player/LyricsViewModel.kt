package org.muzzzlo.player.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.Lyrics
import org.muzzzlo.player.core.model.LyricsRepository
import org.muzzzlo.player.core.model.PlayerController
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.WordHighlight
import javax.inject.Inject

private const val STOP_TIMEOUT_MS = 5_000L

/**
 * The lyrics part of the big player (task 2.0.7).
 *
 * @property lyrics the lyrics of the playing track; null while they load or when it has none.
 * @property isLoading the lyrics of a new track are being read.
 * @property showLyrics the player shows the lyrics instead of the cover.
 * @property showEmpty the lyrics view says that the track has none and offers to find them (task 2.8.10).
 * @property trackId the playing track.
 */
data class LyricsUiState(
    val lyrics: Lyrics? = null,
    val isLoading: Boolean = false,
    val showLyrics: Boolean = false,
    val showEmpty: Boolean = false,
    val trackId: Long? = null,
) {
    /** The track has lyrics: the swipe up opens them. */
    val available: Boolean get() = lyrics != null

    /** The lyrics button works: for a track without lyrics it opens the empty state. */
    val canToggle: Boolean get() = showLyrics || available || (trackId != null && !isLoading)
}

/** Lyrics of one track as they are being read; [durationMs] is the length of the track. */
private data class LoadedLyrics(
    val lyrics: Lyrics?,
    val isLoading: Boolean,
    val trackId: Long? = null,
    val durationMs: Long = 0,
)

/**
 * [lyrics] as the player highlights them: with [approximate] on, synchronised lines without word times get
 * approximate ones (task 2.7.5); real word times are never replaced.
 */
internal fun highlighted(
    lyrics: Lyrics?,
    approximate: Boolean,
    durationMs: Long,
): Lyrics? =
    if (approximate && lyrics is Lyrics.Synced) {
        WordHighlight.approximated(lyrics, durationMs.takeIf { it > 0 })
    } else {
        lyrics
    }

/**
 * Whether the player shows the lyrics: the user wants them ([wanted]) and the track has them. While the lyrics of a
 * new track load, the player keeps what it showed ([wasShowing]), so going from one track with lyrics to the next
 * does not flash the cover.
 */
internal fun showsLyrics(
    wanted: Boolean,
    loaded: Boolean,
    hasLyrics: Boolean,
    wasShowing: Boolean,
): Boolean = wanted && if (loaded) hasLyrics else wasShowing

/**
 * Reads the lyrics of the playing track while the big player is open and keeps the lyrics mode. The mode is a
 * setting, so it stays when the track changes and after the player closes; a track without lyrics shows the cover,
 * and the next track with lyrics brings them back. The button on a track without lyrics opens the empty state for
 * that track only ([askedFor]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LyricsViewModel
    @Inject
    constructor(
        private val player: PlayerController,
        private val settings: SettingsRepository,
        private val repository: LyricsRepository,
    ) : ViewModel() {
        /** The track whose lyrics view the user opened although it had no lyrics. */
        private val askedFor = MutableStateFlow<Long?>(null)

        /** Counts the requests to read the lyrics of the same track again. */
        private val reloads = MutableStateFlow(0)

        private val loaded: Flow<LoadedLyrics> =
            player.state
                .map { it.currentTrack }
                .distinctUntilChanged { a, b -> a?.id == b?.id && a?.uri == b?.uri }
                .onEach { track -> askedFor.update { asked -> asked?.takeIf { it == track?.id } } }
                .flatMapLatest { track ->
                    // Only the first read of a track says it is loading, so reading it again does not flash.
                    reloads.withIndex().flatMapLatest { lyricsOf(track, announce = it.index == 0) }
                }

        val state: StateFlow<LyricsUiState> =
            combine(
                loaded,
                settings.settings.map { it.lyricsShown to it.approximateWordHighlight }.distinctUntilChanged(),
                askedFor,
            ) { lyrics, wantedAndApproximate, asked ->
                Triple(lyrics, wantedAndApproximate, asked)
            }.runningFold(LyricsUiState()) { previous, (lyrics, wantedAndApproximate, asked) ->
                val (wanted, approximate) = wantedAndApproximate
                val askedHere = asked != null && asked == lyrics.trackId
                // The empty state does not count: the next track must not open in the lyrics view because of it.
                val wasShowing = previous.showLyrics && !previous.showEmpty
                LyricsUiState(
                    lyrics = highlighted(lyrics.lyrics, approximate, lyrics.durationMs),
                    isLoading = lyrics.isLoading,
                    showLyrics =
                        askedHere ||
                            showsLyrics(wanted, !lyrics.isLoading, lyrics.lyrics != null, wasShowing),
                    showEmpty = askedHere && !lyrics.isLoading && lyrics.lyrics == null,
                    trackId = lyrics.trackId,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LyricsUiState())

        /** The lyrics button and the miniature cover: switches between the lyrics and the cover. */
        fun onToggle() {
            val current = state.value
            when {
                current.showEmpty -> askedFor.value = null
                current.showLyrics -> {
                    askedFor.value = null
                    viewModelScope.launch { settings.setLyricsShown(false) }
                }
                current.available -> viewModelScope.launch { settings.setLyricsShown(true) }
                current.canToggle -> askedFor.value = current.trackId
            }
        }

        /** The player came on screen: the lyrics may have changed in the editor or on the search screen. */
        fun onPlayerShown() {
            reloads.update { it + 1 }
        }

        /** A swipe up over the cover opens the lyrics; false when the track has none, so the cover bounces back. */
        fun onSwipeUp(): Boolean {
            if (!state.value.available) return false
            viewModelScope.launch { settings.setLyricsShown(true) }
            return true
        }

        /** A tap on a synchronised line jumps to it. */
        fun onLineTapped(timeMs: Long) = player.seekTo(timeMs)

        private fun lyricsOf(
            track: Track?,
            announce: Boolean,
        ): Flow<LoadedLyrics> =
            if (track == null) {
                flowOf(LoadedLyrics(null, isLoading = false))
            } else {
                flow {
                    if (announce) emit(LoadedLyrics(null, isLoading = true, trackId = track.id))
                    val lyrics = repository.lyricsOf(track.id)?.lyrics
                    emit(LoadedLyrics(lyrics, isLoading = false, trackId = track.id, durationMs = track.durationMs))
                }
            }
    }
