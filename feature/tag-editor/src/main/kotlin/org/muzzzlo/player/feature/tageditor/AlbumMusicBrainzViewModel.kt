package org.muzzzlo.player.feature.tageditor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.AlbumMatching
import org.muzzzlo.player.core.model.AlbumTagEdits
import org.muzzzlo.player.core.model.ConsentGate
import org.muzzzlo.player.core.model.CoverEdit
import org.muzzzlo.player.core.model.EmbeddedPicture
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.LocalAlbumTrack
import org.muzzzlo.player.core.model.MbRelease
import org.muzzzlo.player.core.model.MbReleaseSummary
import org.muzzzlo.player.core.model.MissingTrack
import org.muzzzlo.player.core.model.MusicBrainzReleases
import org.muzzzlo.player.core.model.MusicBrainzSource
import org.muzzzlo.player.core.model.OnlineLookup
import org.muzzzlo.player.core.model.OnlineSource
import org.muzzzlo.player.core.model.OnlineSourceSwitches
import org.muzzzlo.player.core.model.TagReadResult
import org.muzzzlo.player.core.model.TrackTagRepository
import org.muzzzlo.player.core.tags.WritePermissionRequest
import javax.inject.Inject

/** Where the screen "Tags from MusicBrainz" of an album is (task 2.8.9). */
sealed interface AlbumMbPhase {
    data object Loading : AlbumMbPhase

    /** No file of the album can be read. */
    data object Unreadable : AlbumMbPhase

    data object Searching : AlbumMbPhase

    /** The releases found, those with as many tracks as the album first. */
    data class Releases(val releases: List<MbReleaseSummary>) : AlbumMbPhase

    data object NothingFound : AlbumMbPhase

    /** No network or an error of the service. */
    data object Failed : AlbumMbPhase

    data object LoadingRelease : AlbumMbPhase

    /**
     * The release matched with the files: a row per matched file, the files that are not on the release
     * ([extraFiles], their titles) and the tracks of the release that are not in the library ([missing]).
     */
    data class Review(
        val release: MbRelease,
        val rows: List<ReviewRow>,
        val extraFiles: List<String>,
        val missing: List<MissingTrack>,
    ) : AlbumMbPhase
}

/**
 * One file in the review: what it was and what it will be.
 *
 * @property checked written by "Apply"; a file whose tags would not change starts unchecked.
 */
data class ReviewRow(
    val trackId: Long,
    val fileTitle: String,
    val changes: List<TagChange>,
    val checked: Boolean,
)

/** The switch "Cover from Cover Art Archive" of the review, one cover for every checked file. */
sealed interface ReleaseCover {
    data object Off : ReleaseCover

    data object Loading : ReleaseCover

    data class Ready(val picture: EmbeddedPicture) : ReleaseCover

    /** The release has no front cover there, or it could not be loaded; the switch is off again. */
    data object Missing : ReleaseCover
}

/**
 * State of the screen.
 *
 * @property progress files written so far while "Apply" runs, null otherwise.
 * @property failure a write that stopped; the files written before it got their old tags back.
 */
data class AlbumMbState(
    val albumTitle: String = "",
    val phase: AlbumMbPhase = AlbumMbPhase.Loading,
    val consent: OnlineSource? = null,
    val cover: ReleaseCover = ReleaseCover.Off,
    val progress: Int? = null,
    val permissionRequest: WritePermissionRequest? = null,
    val failure: AlbumWriteFailure? = null,
    val done: Boolean = false,
) {
    val checkedCount: Int get() = (phase as? AlbumMbPhase.Review)?.rows?.count { it.checked } ?: 0
    val canApply: Boolean get() = checkedCount > 0 && progress == null && cover != ReleaseCover.Loading
}

/**
 * "Tags from MusicBrainz" of an album card (task 2.8.9): searches the releases of the album, matches the chosen one
 * with the files by disc and track number, then by title, shows "was → will be" per file and writes the checked
 * files through [AlbumWriter] (the safe operation, one file at a time, restored on failure). The review is the
 * confirmation; nothing goes out before the user turned MusicBrainz on.
 */
@HiltViewModel
class AlbumMusicBrainzViewModel
    @Inject
    constructor(
        private val tags: TrackTagRepository,
        private val library: LibraryRepository,
        private val releases: MusicBrainzReleases,
        private val covers: MusicBrainzSource,
        private val pictures: PictureBytes,
        permissions: WritePermissions,
        onlineSources: OnlineSourceSwitches,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        private val albumId: Long = checkNotNull(savedState[BATCH_ALBUM_ID_ARG])
        private val mutableState = MutableStateFlow(AlbumMbState())
        val state: StateFlow<AlbumMbState> = mutableState.asStateFlow()

        private val gate = ConsentGate(onlineSources)
        private var files: List<AlbumTrack> = emptyList()
        private var albumArtist = ""
        private var job: Job? = null

        private val writer =
            AlbumWriter(
                tags,
                permissions,
                object : AlbumWriter.Listener {
                    override fun onProgress(index: Int?) = mutableState.update { it.copy(progress = index) }

                    override fun onPermissionNeeded(request: WritePermissionRequest) =
                        mutableState.update { it.copy(permissionRequest = request) }

                    override fun onDone() = mutableState.update { it.copy(done = true) }

                    override fun onFailed(failure: AlbumWriteFailure) =
                        mutableState.update {
                            it.copy(
                                failure = failure,
                            )
                        }
                },
            )

        init {
            viewModelScope.launch {
                gate.asking.collect {
                        source ->
                    mutableState.update { it.copy(consent = source) }
                }
            }
            viewModelScope.launch {
                load()
                if (files.isNotEmpty()) gate.run(OnlineSource.MUSICBRAINZ) { search() }
            }
        }

        /** The answer of the consent window; "no" closes the screen, nothing was sent. */
        fun onConsent(agreed: Boolean) {
            viewModelScope.launch {
                gate.answer(agreed)
                if (!agreed) mutableState.update { it.copy(done = true) }
            }
        }

        fun onReleaseChosen(summary: MbReleaseSummary) {
            job?.cancel()
            mutableState.update { it.copy(phase = AlbumMbPhase.LoadingRelease, cover = ReleaseCover.Off) }
            job =
                viewModelScope.launch {
                    val phase =
                        when (val found = releases.release(summary.id)) {
                            is OnlineLookup.Found -> review(found.value)
                            OnlineLookup.NotFound -> AlbumMbPhase.NothingFound
                            OnlineLookup.Failed -> AlbumMbPhase.Failed
                        }
                    mutableState.update { it.copy(phase = phase) }
                }
        }

        fun onRowChecked(
            trackId: Long,
            checked: Boolean,
        ) = updateReview { review ->
            review.copy(rows = review.rows.map { if (it.trackId == trackId) it.copy(checked = checked) else it })
        }

        fun onCoverWanted(wanted: Boolean) {
            val review = state.value.phase as? AlbumMbPhase.Review ?: return
            if (!wanted) {
                mutableState.update { it.copy(cover = ReleaseCover.Off) }
                return
            }
            mutableState.update { it.copy(cover = ReleaseCover.Loading) }
            viewModelScope.launch {
                val bytes = (covers.frontCover(review.release.id) as? OnlineLookup.Found)?.value
                val picture = bytes?.let { pictures.picture(it) }
                mutableState.update { it.copy(cover = picture?.let(ReleaseCover::Ready) ?: ReleaseCover.Missing) }
            }
        }

        fun onApply() {
            val current = state.value
            val review = current.phase as? AlbumMbPhase.Review ?: return
            if (!current.canApply) return
            val cover = (current.cover as? ReleaseCover.Ready)?.let { CoverEdit.Replace(it.picture) } ?: CoverEdit.Keep
            val match = matchOf(review.release)
            val checked = review.rows.filter { it.checked }.map { it.trackId }.toSet()
            val items =
                match.pairs.filter { it.local.id in checked }.mapNotNull { pair ->
                    val file = files.firstOrNull { it.track.id == pair.local.id } ?: return@mapNotNull null
                    AlbumWriteItem(file.track, file.tags, AlbumTagEdits.editFor(file.tags, review.release, pair, cover))
                }
            viewModelScope.launch { writer.start(items) }
        }

        fun onPermissionResult(granted: Boolean) {
            mutableState.update { it.copy(permissionRequest = null) }
            viewModelScope.launch { writer.onPermissionResult(granted) }
        }

        fun onFailureClosed() = mutableState.update { it.copy(failure = null) }

        /** Back from the review goes to the list of releases; back from elsewhere leaves. */
        fun onBack() {
            val current = state.value
            when {
                current.progress != null -> Unit
                current.phase is AlbumMbPhase.Review || current.phase is AlbumMbPhase.LoadingRelease -> {
                    job?.cancel()
                    viewModelScope.launch { search() }
                }
                else -> mutableState.update { it.copy(done = true) }
            }
        }

        private suspend fun load() {
            val albumTracks = library.observeAlbumTracks(albumId).first()
            files =
                albumTracks.mapNotNull { track ->
                    (tags.readTags(track.id) as? TagReadResult.Success)?.let { AlbumTrack(track, it.fileTags.tags) }
                }
            if (files.isEmpty()) {
                mutableState.update { it.copy(phase = AlbumMbPhase.Unreadable) }
                return
            }
            val title =
                files.firstNotNullOfOrNull { it.tags.album?.takeIf(String::isNotBlank) }
                    ?: albumTracks.firstNotNullOfOrNull { it.albumTitle }.orEmpty()
            albumArtist = albumArtistOf(files)
            mutableState.update { it.copy(albumTitle = title) }
        }

        private suspend fun search() {
            mutableState.update { it.copy(phase = AlbumMbPhase.Searching, cover = ReleaseCover.Off) }
            val phase =
                when (val found = releases.searchReleases(state.value.albumTitle, albumArtist)) {
                    is OnlineLookup.Found -> AlbumMbPhase.Releases(AlbumTagEdits.ranked(found.value, files.size))
                    OnlineLookup.NotFound -> AlbumMbPhase.NothingFound
                    OnlineLookup.Failed -> AlbumMbPhase.Failed
                }
            mutableState.update { it.copy(phase = phase) }
        }

        private fun review(release: MbRelease): AlbumMbPhase.Review {
            val match = matchOf(release)
            val rows =
                match.pairs.mapNotNull { pair ->
                    val file = files.firstOrNull { it.track.id == pair.local.id } ?: return@mapNotNull null
                    val changes = changesOf(file.tags, AlbumTagEdits.editFor(file.tags, release, pair))
                    ReviewRow(pair.local.id, pair.local.title, changes, checked = changes.isNotEmpty())
                }
            return AlbumMbPhase.Review(release, rows, match.extraLocal.map { it.title }, match.missing)
        }

        private fun matchOf(release: MbRelease) = AlbumMatching.match(files.map(::localOf), release)

        private fun localOf(file: AlbumTrack) =
            LocalAlbumTrack(
                id = file.track.id,
                title = file.tags.title?.takeIf(String::isNotBlank) ?: file.track.title,
                discNumber = file.tags.discNumber,
                trackNumber = file.tags.trackNumber,
                lengthMs = file.track.durationMs,
            )

        private fun updateReview(change: (AlbumMbPhase.Review) -> AlbumMbPhase.Review) {
            mutableState.update { current ->
                val review = current.phase as? AlbumMbPhase.Review ?: return@update current
                current.copy(phase = change(review))
            }
        }

        private companion object {
            /** The album artist of the tags, else the first artist most of the files have. */
            fun albumArtistOf(files: List<AlbumTrack>): String =
                files.firstNotNullOfOrNull { it.tags.albumArtists.firstOrNull()?.takeIf(String::isNotBlank) }
                    ?: files.mapNotNull { it.tags.artists.firstOrNull() }.groupingBy { it }.eachCount()
                        .maxByOrNull { it.value }?.key
                    ?: ""
        }
    }
