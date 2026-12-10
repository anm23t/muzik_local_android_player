package org.muzzzlo.player.feature.tageditor

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.ConsentGate
import org.muzzzlo.player.core.model.FoundLyrics
import org.muzzzlo.player.core.model.LyricsQuery
import org.muzzzlo.player.core.model.OnlineLookup
import org.muzzzlo.player.core.model.OnlineLyricsSource
import org.muzzzlo.player.core.model.OnlineSource

/** Where a search for the lyrics of one track is (task 2.8.10). */
sealed interface LyricsSearch {
    data object Searching : LyricsSearch

    /** The preview: [text] is what would be written, LRC when [synced]. */
    data class Found(val text: String, val synced: Boolean) : LyricsSearch

    /** The service knows the track as one without words. */
    data object Instrumental : LyricsSearch

    data object NothingFound : LyricsSearch

    /** No network or an error of the service. */
    data object Failed : LyricsSearch
}

/**
 * "Find lyrics online" for one track (task 2.8.10), shared by the tag editor and the screen opened from the player.
 * Nothing goes out before the user turned lrclib.net on ([ConsentGate]); what to do with the found text is up to
 * the screen.
 */
class LyricsLookup(
    private val source: OnlineLyricsSource,
    private val gate: ConsentGate,
    private val scope: CoroutineScope,
) {
    private val searchState = MutableStateFlow<LyricsSearch?>(null)
    private var job: Job? = null

    val search: StateFlow<LyricsSearch?> = searchState.asStateFlow()

    fun find(query: LyricsQuery) {
        scope.launch { gate.run(OnlineSource.LRCLIB) { start(query) } }
    }

    fun dismiss() {
        job?.cancel()
        searchState.value = null
    }

    private fun start(query: LyricsQuery) {
        job?.cancel()
        searchState.value = LyricsSearch.Searching
        job =
            scope.launch {
                searchState.value =
                    when (val answer = source.find(query)) {
                        is OnlineLookup.Found -> shown(answer.value)
                        OnlineLookup.NotFound -> LyricsSearch.NothingFound
                        OnlineLookup.Failed -> LyricsSearch.Failed
                    }
            }
    }

    private fun shown(found: FoundLyrics): LyricsSearch =
        when (found) {
            is FoundLyrics.Text -> LyricsSearch.Found(found.text, found.synced)
            FoundLyrics.Instrumental -> LyricsSearch.Instrumental
        }
}
