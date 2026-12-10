package org.muzzzlo.player.feature.tageditor

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.ConsentGate
import org.muzzzlo.player.core.model.CoverEdit
import org.muzzzlo.player.core.model.EmbeddedPicture
import org.muzzzlo.player.core.model.MbCandidate
import org.muzzzlo.player.core.model.MbMatching
import org.muzzzlo.player.core.model.MusicBrainzSource
import org.muzzzlo.player.core.model.OnlineLookup
import org.muzzzlo.player.core.model.OnlineSource

/** Where the search of the tag editor in MusicBrainz is (task 2.8.8); null when no window is shown. */
sealed interface MbSearch {
    data object Searching : MbSearch

    /** The candidates, best first; [withCover] is the switch "Cover from Cover Art Archive". */
    data class Results(
        val candidates: List<MbCandidate>,
        val trackLengthMs: Long,
        val withCover: Boolean = false,
    ) : MbSearch

    data object NothingFound : MbSearch

    /** No network or an error of the service. */
    data object Failed : MbSearch

    data object LoadingCover : MbSearch

    /** The cover of the chosen release, to take or to leave. */
    data class CoverPreview(val picture: EmbeddedPicture) : MbSearch

    /** The release has no front cover in the Cover Art Archive, or it could not be loaded. */
    data object CoverMissing : MbSearch
}

/**
 * "Find in MusicBrainz" of the tag editor (task 2.8.8), kept apart from [TagEditorViewModel]. The search sends the
 * first artist and the title; the chosen candidate fills the draft as an unsaved change, which "Undo" takes back.
 * Nothing goes out before the user turned MusicBrainz on ([ConsentGate]), and nothing is written before "Save".
 *
 * @param draft the current draft of the editor.
 * @param trackLengthMs the length of the track, to put candidates of the same length first.
 * @param apply puts a new draft into the editor.
 */
class TrackMusicBrainz(
    private val source: MusicBrainzSource,
    private val pictures: PictureBytes,
    private val gate: ConsentGate,
    private val scope: CoroutineScope,
    private val draft: () -> TagDraft?,
    private val trackLengthMs: () -> Long,
    private val apply: (TagDraft) -> Unit,
) {
    private val searchState = MutableStateFlow<MbSearch?>(null)
    private val undoState = MutableStateFlow<TagDraft?>(null)
    private var job: Job? = null

    val search: StateFlow<MbSearch?> = searchState.asStateFlow()

    /** The source the consent window asks about. */
    val consent: StateFlow<OnlineSource?> = gate.asking

    /** The draft before the first candidate was taken; null when there is nothing to undo. */
    val undoDraft: StateFlow<TagDraft?> = undoState.asStateFlow()

    fun find() {
        val current = draft() ?: return
        if (current.title.isBlank()) return
        scope.launch { gate.run(OnlineSource.MUSICBRAINZ) { search(current) } }
    }

    fun onConsent(agreed: Boolean) {
        scope.launch { gate.answer(agreed) }
    }

    fun onCoverWanted(wanted: Boolean) {
        val results = searchState.value as? MbSearch.Results ?: return
        searchState.value = results.copy(withCover = wanted)
    }

    fun choose(candidate: MbCandidate) {
        val results = searchState.value as? MbSearch.Results ?: return
        val current = draft() ?: return
        if (undoState.value == null) undoState.value = current
        apply(current.filledFrom(candidate))
        val release = candidate.release
        if (results.withCover && release != null) loadCover(release.id) else searchState.value = null
    }

    fun acceptCover() {
        val picture = (searchState.value as? MbSearch.CoverPreview)?.picture ?: return
        draft()?.let { apply(it.copy(cover = CoverEdit.Replace(picture))) }
        searchState.value = null
    }

    fun dismiss() {
        job?.cancel()
        searchState.value = null
    }

    fun undo() {
        val before = undoState.value ?: return
        undoState.value = null
        apply(before)
    }

    private fun search(current: TagDraft) {
        job?.cancel()
        searchState.value = MbSearch.Searching
        job =
            scope.launch {
                val length = trackLengthMs()
                searchState.value =
                    when (val found = source.searchRecordings(current.artists.firstOrNull().orEmpty(), current.title)) {
                        is OnlineLookup.Found ->
                            MbMatching.candidates(found.value, length)
                                .takeIf { it.isNotEmpty() }
                                ?.let { MbSearch.Results(it, length) }
                                ?: MbSearch.NothingFound
                        OnlineLookup.NotFound -> MbSearch.NothingFound
                        OnlineLookup.Failed -> MbSearch.Failed
                    }
            }
    }

    private fun loadCover(releaseId: String) {
        searchState.value = MbSearch.LoadingCover
        job =
            scope.launch {
                val bytes = (source.frontCover(releaseId) as? OnlineLookup.Found)?.value
                val picture = bytes?.let { pictures.picture(it) }
                searchState.value = picture?.let(MbSearch::CoverPreview) ?: MbSearch.CoverMissing
            }
    }
}
