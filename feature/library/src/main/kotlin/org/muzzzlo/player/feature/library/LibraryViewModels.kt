package org.muzzzlo.player.feature.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.designsystem.component.AddToPlaylist
import org.muzzzlo.player.core.designsystem.component.ArtistChoice
import org.muzzzlo.player.core.designsystem.component.TrackAction
import org.muzzzlo.player.core.designsystem.component.TrackMarksMenu
import org.muzzzlo.player.core.model.Album
import org.muzzzlo.player.core.model.Artist
import org.muzzzlo.player.core.model.ArtistDiscography
import org.muzzzlo.player.core.model.CalendarPeriod
import org.muzzzlo.player.core.model.CompoundNameProblem
import org.muzzzlo.player.core.model.CompoundRepository
import org.muzzzlo.player.core.model.CompoundRules
import org.muzzzlo.player.core.model.ContinueItem
import org.muzzzlo.player.core.model.ContinueListening
import org.muzzzlo.player.core.model.GeneratedPlaylist
import org.muzzzlo.player.core.model.GeneratedPlaylistRepository
import org.muzzzlo.player.core.model.HoursMinutes
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.PlayerController
import org.muzzzlo.player.core.model.PlaylistRepository
import org.muzzzlo.player.core.model.SeasonalWindow
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.core.model.SortedList
import org.muzzzlo.player.core.model.StatsRepository
import org.muzzzlo.player.core.model.SummaryRepository
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackMarksRepository
import org.muzzzlo.player.core.model.TrackSelection
import org.muzzzlo.player.core.model.TrackSelector
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** Navigation argument of the album card: the id of the album. */
const val ALBUM_ID_ARG = "albumId"

/** Navigation argument of the artist card and of the artist's songs: the id of the artist. */
const val ARTIST_ID_ARG = "artistId"

/** Navigation argument of the artist card opened by name (player, album card). */
const val ARTIST_NAME_ARG = "artistName"

/** Value of an optional [ARTIST_ID_ARG] that means "no artist": the list of all tracks, or the card by name. */
const val NO_ARTIST = -1L

private const val STOP_TIMEOUT_MS = 5_000L

private fun <T> Flow<T>.stateIn(
    viewModel: ViewModel,
    initial: T,
): StateFlow<T> = stateIn(viewModel.viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initial)

private fun PlayerController.currentTrackId(): Flow<Long?> = state.map { it.currentTrack?.id }.distinctUntilChanged()

/**
 * What the home screen renders.
 *
 * @property continueItems tiles of "Continue listening": up to five albums and playlists of the latest listens
 * ([ContinueListening]), the album of the restored queue while there is no history. Empty hides the section.
 * @property generated "Playlists for you": today's generated playlists (task 2.5.7). Empty hides the section.
 * @property summaries the season and the year whose summary shows now (task 2.5.13): in the window of the seasonal
 *   playlists ([SeasonalWindow]) and only with listens. Empty hides the row.
 */
data class HomeUiState(
    val continueItems: List<ContinueItem> = emptyList(),
    val generated: List<GeneratedPlaylist> = emptyList(),
    val summaries: List<CalendarPeriod> = emptyList(),
    val hasMusic: Boolean = true,
    val isScanning: Boolean = false,
    val scanFailed: Boolean = false,
)

/** Home screen (28:620): scanning, the entry points of the library and "Continue listening". */
@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val library: LibraryRepository,
        stats: StatsRepository,
        player: PlayerController,
        playlists: PlaylistRepository,
        private val generatedPlaylists: GeneratedPlaylistRepository,
        summaries: SummaryRepository,
        clock: Clock,
    ) : ViewModel() {
        private val scanning = MutableStateFlow(false)
        private val shownSummaries = shownSummaries(summaries, LocalDate.now(clock))
        private val scanFailed = MutableStateFlow(false)
        private val currentAlbumId = player.state.map { it.currentTrack?.albumId }.distinctUntilChanged()

        val state: StateFlow<HomeUiState> =
            combine(
                library.observeAlbums(),
                library.observeTracks().map { it.isNotEmpty() }.distinctUntilChanged(),
                currentAlbumId,
                combine(
                    stats.recentAlbums(ContinueListening.MAX_TILES),
                    playlists.observePlaylists(),
                    combine(generatedPlaylists.observePlaylists(), shownSummaries, ::Pair),
                    ::Triple,
                ),
                combine(scanning, scanFailed) { isScanning, failed -> isScanning to failed },
            ) { albums, hasMusic, currentId, (recent, playlistList, forYou), scan ->
                val queueAlbum = albums.firstOrNull { it.id == currentId }
                val (generated, summaryPeriods) = forYou
                HomeUiState(
                    ContinueListening.items(recent, albums, playlistList, queueAlbum, generated = generated),
                    generated = generated,
                    summaries = summaryPeriods,
                    hasMusic = hasMusic,
                    isScanning = scan.first,
                    scanFailed = scan.second,
                )
            }.stateIn(this, HomeUiState())

        /**
         * Called once the audio permission is granted. After the scan the generated playlists of the day are built,
         * so the first run of a day sees the library as it is now.
         */
        fun onScanRequested() {
            if (scanning.value) return
            viewModelScope.launch {
                scanning.update { true }
                scanFailed.update { false }
                try {
                    runCatching { library.scan() }.onFailure {
                        if (it is CancellationException) throw it
                        scanFailed.update { true }
                    }
                } finally {
                    scanning.update { false }
                }
                runCatching { generatedPlaylists.ensureToday() }.onFailure { if (it is CancellationException) throw it }
            }
        }
    }

/** The periods of [SeasonalWindow.shownOn] on [today] that have listens, in that order. */
private fun shownSummaries(
    summaries: SummaryRepository,
    today: LocalDate,
): Flow<List<CalendarPeriod>> {
    val shown = SeasonalWindow.shownOn(today)
    if (shown.isEmpty()) return flowOf(emptyList())
    return combine(shown.map { period -> summaries.hasListens(period).map { period to it } }) { periods ->
        periods.filter { it.second }.map { it.first }
    }
}

/** What the album list renders: albums and, below them, [singles], both already in the chosen order. */
data class AlbumListUiState(
    val albums: List<Album> = emptyList(),
    val singles: List<Album> = emptyList(),
    val sort: AlbumSort = DefaultAlbumSort,
    val isLoaded: Boolean = false,
)

/** Album list (15:3) with the sort dialog (15:111). */
@HiltViewModel
class AlbumListViewModel
    @Inject
    constructor(
        library: LibraryRepository,
        settings: SettingsRepository,
    ) : ViewModel() {
        private val sort = SavedSort(settings, SortedList.ALBUMS, AlbumSortField.entries, DefaultAlbumSort)

        val state: StateFlow<AlbumListUiState> =
            combine(library.observeAlbums(), sort.sort) { albums, sort ->
                val sections = albums.sortedBy(sort).sections()
                AlbumListUiState(sections.albums, sections.singles, sort, isLoaded = true)
            }.stateIn(this, AlbumListUiState())

        /** A sort option was tapped: the list follows at once, a second tap flips the direction. */
        fun onSortChosen(field: AlbumSortField) {
            viewModelScope.launch { sort.choose(field) }
        }
    }

/**
 * The "Remember as one artist" dialog (no mockup, DESIGN.md, section 7).
 *
 * @property parts the selected artists in the order the name will be written.
 * @property name the compound name as typed, starts as the parts joined by a comma.
 * @property problem why [name] cannot be saved yet; null while it is fine or nothing was tried.
 * @property duplicate the name is already a rule.
 */
data class RememberState(
    val parts: List<String>,
    val name: String,
    val problem: CompoundNameProblem? = null,
    val duplicate: Boolean = false,
    val isSaving: Boolean = false,
)

/**
 * What the artist list renders: artists already in the chosen order.
 *
 * @property selecting the multiple choice mode is on, a tap ticks a row instead of opening the artist.
 * @property selectedIds ticked artists in the order they were ticked.
 */
data class ArtistListUiState(
    val artists: List<Artist> = emptyList(),
    val sort: ArtistSort = DefaultArtistSort,
    val isLoaded: Boolean = false,
    val selecting: Boolean = false,
    val selectedIds: List<Long> = emptyList(),
    val remember: RememberState? = null,
)

/** Artist list (23:403): the same screen as the album list with other rows (DESIGN.md, section 3). */
@HiltViewModel
class ArtistListViewModel
    @Inject
    constructor(
        library: LibraryRepository,
        private val compounds: CompoundRepository,
        settings: SettingsRepository,
    ) : ViewModel() {
        private val sort = SavedSort(settings, SortedList.ARTISTS, ArtistSortField.entries, DefaultArtistSort)
        private val selection = MutableStateFlow(Selection())
        private val artists = library.observeArtists().stateIn(this, emptyList())

        val state: StateFlow<ArtistListUiState> =
            combine(artists, sort.sort, selection) { artists, sort, selection ->
                ArtistListUiState(
                    artists = artists.sortedBy(sort),
                    sort = sort,
                    isLoaded = true,
                    selecting = selection.selecting,
                    selectedIds = selection.ids,
                    remember = selection.remember,
                )
            }.stateIn(this, ArtistListUiState())

        /** A sort option was tapped: the list follows at once, a second tap flips the direction. */
        fun onSortChosen(field: ArtistSortField) {
            viewModelScope.launch { sort.choose(field) }
        }

        /** The choice mode button: turns the mode on, or off with the ticks cleared. */
        fun onSelectionToggled() = selection.update { if (it.selecting) Selection() else Selection(selecting = true) }

        /** A row was tapped in the choice mode: ticks it, or unticks it. */
        fun onArtistTicked(artistId: Long) =
            selection.update { it.copy(ids = if (artistId in it.ids) it.ids - artistId else it.ids + artistId) }

        /** "Remember as one artist": opens the dialog for two or more ticked artists. */
        fun onRememberClicked() {
            val names = selection.value.ids.mapNotNull { id -> artists.value.firstOrNull { it.id == id }?.name }
            if (names.size < 2) return
            selection.update { it.copy(remember = RememberState(names, CompoundRules.suggestedName(names))) }
        }

        /** Moves the part at [index] one place up ([delta] = -1) or down (1); the name follows the new order. */
        fun onPartMoved(
            index: Int,
            delta: Int,
        ) = updateRemember { dialog ->
            val target = index + delta
            if (index !in dialog.parts.indices || target !in dialog.parts.indices) return@updateRemember dialog
            val parts = dialog.parts.toMutableList().apply { add(target, removeAt(index)) }
            RememberState(parts, CompoundRules.suggestedName(parts))
        }

        fun onNameChanged(name: String) = updateRemember { it.copy(name = name, problem = null, duplicate = false) }

        fun onRememberDismissed() = selection.update { it.copy(remember = null) }

        /** Saves the name as a compound rule when it is the ticked artists in order; leaves the choice mode. */
        fun onRememberConfirmed() {
            val dialog = selection.value.remember ?: return
            if (dialog.isSaving) return
            val problem = CompoundRules.problemWith(dialog.name, dialog.parts)
            if (problem != null) {
                updateRemember { it.copy(problem = problem) }
                return
            }
            updateRemember { it.copy(isSaving = true) }
            viewModelScope.launch {
                try {
                    if (compounds.remember(dialog.name.trim()) < 0) {
                        updateRemember { it.copy(duplicate = true) }
                    } else {
                        selection.value = Selection()
                    }
                } finally {
                    updateRemember { it.copy(isSaving = false) }
                }
            }
        }

        private fun updateRemember(change: (RememberState) -> RememberState) =
            selection.update { state -> state.remember?.let { state.copy(remember = change(it)) } ?: state }

        private data class Selection(
            val selecting: Boolean = false,
            val ids: List<Long> = emptyList(),
            val remember: RememberState? = null,
        )
    }

/**
 * What the artist card renders.
 *
 * @property artist null while loading and when there is no such artist ([isLoaded] tells them apart).
 */
data class ArtistUiState(
    val artist: Artist? = null,
    val discography: ArtistDiscography = ArtistDiscography(),
    val topSongs: List<ArtistTopSong> = emptyList(),
    val isLoaded: Boolean = false,
)

/** A row of the artist's top songs: the [track] to play and its counted listens. */
data class ArtistTopSong(
    val track: Track,
    val plays: Int,
)

/**
 * Artist card (33:714): photo, number of songs and mean rating, top songs (up to five, all time) and albums.
 * Every artist of a track gets its listens and its rating, so a feature track counts for each of them.
 *
 * Opened by id from the artist list ([ARTIST_ID_ARG]) or by name from the player and the album card
 * ([ARTIST_NAME_ARG]), where only names are at hand.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ArtistViewModel
    @Inject
    constructor(
        private val library: LibraryRepository,
        private val stats: StatsRepository,
        private val player: PlayerController,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        private val artistId: Flow<Long?> =
            savedState.get<Long>(ARTIST_ID_ARG)?.takeIf { it != NO_ARTIST }?.let { flowOf(it) }
                ?: flow { emit(savedState.get<String>(ARTIST_NAME_ARG)?.let { library.artistId(it) }) }

        val state: StateFlow<ArtistUiState> =
            artistId.flatMapLatest { id ->
                if (id == null) {
                    flowOf(ArtistUiState(isLoaded = true))
                } else {
                    combine(
                        library.observeArtists().map { artists -> artists.firstOrNull { it.id == id } },
                        library.observeArtistAlbums(id),
                        topSongs(id),
                    ) { artist, discography, top ->
                        ArtistUiState(artist, discography, top, isLoaded = true)
                    }
                }
            }.stateIn(this, ArtistUiState())

        private fun topSongs(artistId: Long): Flow<List<ArtistTopSong>> =
            stats.artistTopTracks(artistId).map { top ->
                val tracks = library.tracksByIds(top.mapNotNull { it.trackId }).associateBy { it.id }
                top.mapNotNull { row -> tracks[row.trackId]?.let { ArtistTopSong(it, row.plays) } }
            }

        /** A top song was tapped: the queue is the top songs, starting with it. */
        fun onTopSongClicked(index: Int) {
            val tracks = state.value.topSongs.map { it.track }
            if (index in tracks.indices) player.play(tracks, index)
        }

        /** The user picked a picture ([uri] from the photo picker); it becomes the artist photo. */
        fun onPhotoPicked(uri: String) {
            val id = state.value.artist?.id ?: return
            viewModelScope.launch {
                // A picture that cannot be read leaves the old photo; there is nothing the user can fix.
                runCatching { library.setArtistPhoto(id, uri) }
            }
        }

        fun onPhotoRemoved() {
            val id = state.value.artist?.id ?: return
            viewModelScope.launch { library.removeArtistPhoto(id) }
        }
    }

/**
 * What the album card renders. [album] is null while loading and after the album disappeared ([isLoaded] tells
 * them apart).
 *
 * @property artistPhotos photo path of each of `album.artists`, in the same order; null where the artist has no photo.
 */
data class AlbumUiState(
    val album: Album? = null,
    val tracks: List<Track> = emptyList(),
    val currentTrackId: Long? = null,
    val artistPhotos: List<String?> = emptyList(),
    val isLoaded: Boolean = false,
) {
    /** The total length of the album's tracks (task 2.7.13); null while there are none or no lengths are known. */
    val duration: HoursMinutes? get() = HoursMinutes.of(tracks.sumOf { it.durationMs.coerceAtLeast(0) })
}

/** Photo path of each name in [names] taken from the library's [artists] (null when the artist has none). */
internal fun photosOf(
    names: List<String>,
    artists: List<Artist>,
): List<String?> {
    val byName = artists.associate { it.name to it.photoPath }
    return names.map { byName[it] }
}

/** Album card (4:311). */
@HiltViewModel
class AlbumViewModel
    @Inject
    constructor(
        private val library: LibraryRepository,
        private val player: PlayerController,
        private val playlists: PlaylistRepository,
        private val marks: TrackMarksRepository,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        private val albumId: Long = checkNotNull(savedState[ALBUM_ID_ARG])

        val state: StateFlow<AlbumUiState> =
            combine(
                library.observeAlbums().map { albums -> albums.firstOrNull { it.id == albumId } },
                library.observeAlbumTracks(albumId),
                player.currentTrackId(),
                library.observeArtists(),
            ) { album, tracks, current, artists ->
                AlbumUiState(album, tracks, current, photosOf(album?.artists.orEmpty(), artists), isLoaded = true)
            }.stateIn(this, AlbumUiState())

        /** The "Play" button: the whole album from the first track. */
        fun onPlayAlbum() = onTrackClicked(0)

        fun onTrackClicked(index: Int) {
            val tracks = state.value.tracks
            if (index in tracks.indices) player.play(tracks, index)
        }

        fun onTrackAction(
            track: Track,
            action: TrackAction,
        ) = player.onTrackAction(track, action)

        /** Artists of the track for the track menu ("Go to artist"). */
        suspend fun artistChoices(trackId: Long): List<ArtistChoice> = library.artistChoices(trackId)

        /** "Add to playlist" of the track menu. */
        fun addToPlaylist(trackId: Long): AddToPlaylist = playlists.addToPlaylist(viewModelScope, trackId)

        /** "Add to favorites" and "Rate" of the track menu. */
        fun trackMarks(trackId: Long): TrackMarksMenu = marks.menuFor(viewModelScope, trackId)
    }

/**
 * What the list of tracks renders.
 *
 * @property artistName set when the list shows the songs of one artist; the screen uses it as the title.
 */
data class TracksUiState(
    val tracks: List<Track> = emptyList(),
    val currentTrackId: Long? = null,
    val artistName: String? = null,
    val isLoaded: Boolean = false,
)

/**
 * All tracks of the library ("All songs" on the home screen) or of one artist ("All Songs" on the artist card,
 * when [ARTIST_ID_ARG] is set). A screen without a mockup, DESIGN.md, section 7.
 */
@HiltViewModel
class TracksViewModel
    @Inject
    constructor(
        private val library: LibraryRepository,
        private val player: PlayerController,
        private val playlists: PlaylistRepository,
        private val marks: TrackMarksRepository,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        private val artistId: Long? = savedState.get<Long>(ARTIST_ID_ARG)?.takeIf { it != NO_ARTIST }

        private val tracks = artistId?.let(library::observeArtistTracks) ?: library.observeTracks()
        private val artistName =
            artistId?.let {
                    id ->
                library.observeArtists().map { artists -> artists.firstOrNull { it.id == id }?.name }
            }
                ?: flowOf(null)

        val state: StateFlow<TracksUiState> =
            combine(tracks, player.currentTrackId(), artistName) { tracks, current, name ->
                TracksUiState(tracks, current, name, isLoaded = true)
            }.stateIn(this, TracksUiState())

        private val selector = TrackSelector()

        /** The tracks picked for a common action (task 2.7.8). */
        val selection: StateFlow<TrackSelection> = selector.selection

        init {
            viewModelScope.launch { tracks.collect { list -> selector.retain(list.map(Track::id)) } }
        }

        /** A tap plays from the track, or while picking picks or drops it. */
        fun onTrackClicked(index: Int) {
            val tracks = state.value.tracks
            if (index !in tracks.indices || selector.onTap(tracks[index].id)) return
            player.play(tracks, index)
        }

        fun onTrackLongPressed(trackId: Long) = selector.onLongPress(trackId)

        fun onSelectAll() = selector.selectAll(state.value.tracks.map(Track::id))

        fun onSelectionClosed() = selector.clear()

        /** The picked tracks in list order; picking ends, the action takes them over. */
        fun takePicked(): List<Long> =
            selection.value.pickedFrom(state.value.tracks).map(Track::id).also { selector.clear() }

        /** "Add to playlist" for the picked tracks; picking ends once they are added. */
        fun addPickedToPlaylist(): AddToPlaylist =
            playlists.addToPlaylist(viewModelScope, selection.value.pickedFrom(state.value.tracks).map(Track::id)) {
                selector.clear()
            }

        fun onTrackAction(
            track: Track,
            action: TrackAction,
        ) = player.onTrackAction(track, action)

        /** Artists of the track for the track menu ("Go to artist"). */
        suspend fun artistChoices(trackId: Long): List<ArtistChoice> = library.artistChoices(trackId)

        /** "Add to playlist" of the track menu. */
        fun addToPlaylist(trackId: Long): AddToPlaylist = playlists.addToPlaylist(viewModelScope, trackId)

        /** "Add to favorites" and "Rate" of the track menu. */
        fun trackMarks(trackId: Long): TrackMarksMenu = marks.menuFor(viewModelScope, trackId)
    }

/** Artists of the track as the artist picker shows them. */
internal suspend fun LibraryRepository.artistChoices(trackId: Long): List<ArtistChoice> =
    artistsOfTrack(trackId).map { ArtistChoice(it.id, it.name, it.photoPath) }
