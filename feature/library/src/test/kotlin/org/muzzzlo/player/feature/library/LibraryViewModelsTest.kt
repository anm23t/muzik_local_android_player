package org.muzzzlo.player.feature.library

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.muzzzlo.player.core.designsystem.component.ArtistChoice
import org.muzzzlo.player.core.designsystem.component.PlaylistChoice
import org.muzzzlo.player.core.designsystem.component.TrackAction
import org.muzzzlo.player.core.designsystem.component.TrackMarksState
import org.muzzzlo.player.core.model.Album
import org.muzzzlo.player.core.model.Artist
import org.muzzzlo.player.core.model.ArtistCheckRepository
import org.muzzzlo.player.core.model.ArtistDiscography
import org.muzzzlo.player.core.model.ArtistRef
import org.muzzzlo.player.core.model.CalendarPeriod
import org.muzzzlo.player.core.model.CompoundNameProblem
import org.muzzzlo.player.core.model.CompoundNames
import org.muzzzlo.player.core.model.CompoundRepository
import org.muzzzlo.player.core.model.CompoundRule
import org.muzzzlo.player.core.model.ContinueItem
import org.muzzzlo.player.core.model.GeneratedKind
import org.muzzzlo.player.core.model.GeneratedPlaylist
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.PlayerState
import org.muzzzlo.player.core.model.Playlist
import org.muzzzlo.player.core.model.RecentAlbum
import org.muzzzlo.player.core.model.Season
import org.muzzzlo.player.core.model.SortedList
import org.muzzzlo.player.core.model.StatsPeriod
import org.muzzzlo.player.core.model.StatsRepository
import org.muzzzlo.player.core.model.StoredSort
import org.muzzzlo.player.core.model.TopTrack
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackMarks
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelsTest {
    private val first = Track(1, "content://1", "First", listOf("A"), 10, "Album", 1_000, 1)
    private val second = Track(2, "content://2", "Second", listOf("A", "B"), 10, "Album", 1_000, 2)
    private val album = Album(10, "Album", listOf("A"), 2010, 12, 100)
    private val older = Album(11, "Older", listOf("C"), 1999, 10, 50)

    private val topSecond = TopTrack(2, "Second", listOf("A", "B"), 4, 400)
    private val topFirst = TopTrack(1, "First", listOf("A"), 3, 300)

    private val anna = Artist(7, "A", 2)
    private val bob = Artist(8, "B", 1)

    private val library = FakeLibrary(listOf(first, second), listOf(album, older), listOf(anna, bob))
    private val player = FakePlayerController()
    private val stats = FakeStats()
    private val playlists = FakePlaylists()
    private val generated = FakeGeneratedPlaylists()
    private val summaries = FakeSummaries()

    /** A day outside the windows of the season and year summaries. */
    private val clock = clockOn("2026-10-15")

    private fun clockOn(day: String): Clock =
        Clock.fixed(LocalDate.parse(day).atStartOfDay(ZoneOffset.UTC).plusHours(12).toInstant(), ZoneOffset.UTC)

    private fun tracksViewModel(
        lib: LibraryRepository,
        savedState: SavedStateHandle = SavedStateHandle(),
        playlists: FakePlaylists = FakePlaylists(),
    ) = TracksViewModel(lib, player, playlists, FakeTrackMarks(), savedState)

    private fun albumViewModel(
        albumId: Long,
        lib: LibraryRepository = library,
    ) = AlbumViewModel(lib, player, FakePlaylists(), FakeTrackMarks(), SavedStateHandle(mapOf(ALBUM_ID_ARG to albumId)))

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @ParameterizedTest
    @EnumSource(TrackAction::class)
    fun `only queue actions reach the player`(action: TrackAction) {
        TracksViewModel(
            library,
            player,
            FakePlaylists(),
            FakeTrackMarks(),
            SavedStateHandle(),
        ).onTrackAction(first, action)

        assertEquals(if (action == TrackAction.PlayNext) listOf(first) else emptyList<Track>(), player.playedNext)
        assertEquals(if (action == TrackAction.AddToQueue) listOf(first) else emptyList<Track>(), player.addedToQueue)
    }

    @Test
    fun `the track menu loads the marks and saves a favorite and a rating`() =
        runTest {
            val marks = FakeTrackMarks().apply { marks[1] = TrackMarks(isFavorite = true, ratingTenths = 67) }
            val viewModel = TracksViewModel(library, player, FakePlaylists(), marks, SavedStateHandle())

            val menu = viewModel.trackMarks(1)
            assertEquals(TrackMarksState(isFavorite = true, ratingTenths = 67), menu.load())
            assertEquals(TrackMarksState(), viewModel.trackMarks(2).load())

            menu.onFavorite(false)
            menu.onRate(null)
            viewModel.trackMarks(2).onRate(85)

            assertEquals(listOf(1L to false), marks.favoriteCalls)
            assertEquals(TrackMarks(isFavorite = false, ratingTenths = null), marks.marks(1))
            assertEquals(85, marks.marks(2).ratingTenths)
        }

    @Test
    fun `the track menu gets the artists of the track in tag order with their photos`() =
        runTest {
            val lib = FakeLibrary(listOf(second), listOf(album), listOf(anna.copy(photoPath = "/p/a.jpg"), bob))
            val viewModel = TracksViewModel(lib, player, FakePlaylists(), FakeTrackMarks(), SavedStateHandle())

            assertEquals(
                listOf(ArtistChoice(7, "A", "/p/a.jpg"), ArtistChoice(8, "B", null)),
                viewModel.artistChoices(second.id),
            )
            assertEquals(emptyList<ArtistChoice>(), viewModel.artistChoices(999))
        }

    @Test
    fun `add to playlist lists playlists, adds to one and creates a new one`() =
        runTest {
            val playlists = FakePlaylists()
            val mix = playlists.create("Mix")
            val viewModel = tracksViewModel(library, playlists = playlists)
            val target = viewModel.addToPlaylist(second.id)

            assertEquals(listOf(PlaylistChoice(mix, "Mix")), target.load())
            target.onAdd(mix)
            target.onCreate("  Road   trip ")
            target.onCreate("   ")

            assertEquals(listOf(second.id), playlists.tracks[mix])
            val created = playlists.playlists.value.single { it.id != mix }
            assertEquals("Road trip", created.name)
            assertEquals(listOf(second.id), playlists.tracks[created.id])
            assertEquals(2, playlists.playlists.value.size)
        }

    @Test
    fun `the album card plays the whole album from the tapped track`() =
        runTest {
            val viewModel = albumViewModel(album.id, library)
            subscribe(viewModel.state)

            viewModel.onTrackClicked(1)
            viewModel.onPlayAlbum()

            assertEquals(album, viewModel.state.value.album)
            assertEquals(listOf(listOf(first, second) to 1, listOf(first, second) to 0), player.played)
        }

    @Test
    fun `the album card gives each album artist their photo and null when there is none`() =
        runTest {
            val twoArtists = Album(12, "Duo", listOf("A", "B", "Nobody"), 2020, 1, 10)
            val lib = FakeLibrary(listOf(first), listOf(twoArtists), listOf(anna.copy(photoPath = "/p/a.jpg"), bob))
            val viewModel = albumViewModel(twoArtists.id, lib)
            subscribe(viewModel.state)

            assertEquals(listOf("/p/a.jpg", null, null), viewModel.state.value.artistPhotos)
        }

    @Test
    fun `an album without artists has no photos`() =
        assertEquals(
            emptyList<String?>(),
            photosOf(emptyList(), listOf(anna)),
        )

    @Test
    fun `the album card marks the playing track`() =
        runTest {
            val viewModel = albumViewModel(album.id, library)
            subscribe(viewModel.state)

            player.state.value = PlayerState(currentTrack = second)

            assertEquals(second.id, viewModel.state.value.currentTrackId)
        }

    @Test
    fun `a tap outside the list does not start playback`() =
        runTest {
            val viewModel = TracksViewModel(library, player, FakePlaylists(), FakeTrackMarks(), SavedStateHandle())
            subscribe(viewModel.state)

            viewModel.onTrackClicked(5)

            assertEquals(emptyList<Pair<List<Track>, Int>>(), player.played)
        }

    @Test
    fun `the album list follows the chosen sort and a new screen starts with it`() =
        runTest {
            val settings = FakeSortSettings()
            val viewModel = AlbumListViewModel(library, settings)
            subscribe(viewModel.state)
            assertEquals(listOf(album, older), viewModel.state.value.albums)

            viewModel.onSortChosen(AlbumSortField.Year)
            assertEquals(listOf(older, album), viewModel.state.value.albums)

            viewModel.onSortChosen(AlbumSortField.Year)
            val restored = AlbumListViewModel(library, settings)
            subscribe(restored.state)
            assertEquals(AlbumSort(AlbumSortField.Year, ascending = false), restored.state.value.sort)
            assertEquals(listOf(album, older), restored.state.value.albums)
        }

    @Test
    fun `the album list sorted by rating keeps albums without a rating last`() =
        runTest {
            val middle = album.copy(ratingTenths = 60)
            val best = Album(12, "Best", listOf("C"), 2001, 9, 60, ratingTenths = 85)
            val lib = FakeLibrary(emptyList(), listOf(middle, older, best), emptyList())
            val viewModel = AlbumListViewModel(lib, FakeSortSettings())
            subscribe(viewModel.state)

            viewModel.onSortChosen(AlbumSortField.Rating)
            assertEquals(listOf(best, middle, older), viewModel.state.value.albums)

            viewModel.onSortChosen(AlbumSortField.Rating)
            assertEquals(listOf(middle, best, older), viewModel.state.value.albums)
        }

    @Test
    fun `the album list keeps releases of three tracks and fewer apart, sorted the same way`() =
        runTest {
            val late = Album(12, "Late single", listOf("C"), 2020, 1, 60)
            val early = Album(13, "Early EP", listOf("C"), 2001, 3, 60)
            val lib = FakeLibrary(emptyList(), listOf(album, late, older, early), emptyList())
            val viewModel = AlbumListViewModel(lib, FakeSortSettings())
            subscribe(viewModel.state)
            assertEquals(listOf(album, older), viewModel.state.value.albums)
            assertEquals(listOf(early, late), viewModel.state.value.singles)

            viewModel.onSortChosen(AlbumSortField.Year)
            viewModel.onSortChosen(AlbumSortField.Year)

            assertEquals(listOf(album, older), viewModel.state.value.albums)
            assertEquals(listOf(late, early), viewModel.state.value.singles)
        }

    @Test
    fun `an unknown stored sort falls back to the default`() =
        runTest {
            val stored = mapOf(SortedList.ALBUMS to StoredSort("Removed", ascending = false))
            val viewModel = AlbumListViewModel(library, FakeSortSettings(stored))
            subscribe(viewModel.state)

            assertEquals(DefaultAlbumSort, viewModel.state.value.sort)
            assertEquals(true, viewModel.state.value.isLoaded)
        }

    @Test
    fun `the artist list restores its stored sort and the album sort does not touch it`() =
        runTest {
            val settings = FakeSortSettings(mapOf(SortedList.ALBUMS to StoredSort("Year", ascending = false)))
            val viewModel = ArtistListViewModel(library, FakeCompounds(), settings)
            subscribe(viewModel.state)
            assertEquals(DefaultArtistSort, viewModel.state.value.sort)

            viewModel.onSortChosen(ArtistSortField.TrackCount)
            val restored = ArtistListViewModel(library, FakeCompounds(), settings)
            subscribe(restored.state)

            assertEquals(ArtistSort(ArtistSortField.TrackCount), restored.state.value.sort)
        }

    @Test
    fun `the summary of a season shows in its window and only with listens`() =
        runTest {
            val autumn = CalendarPeriod.SeasonOf(Season.AUTUMN, 2026)
            val year = CalendarPeriod.Year(2026)
            summaries.withListens.value = setOf(autumn, year)

            val outside = HomeViewModel(library, stats, player, playlists, generated, summaries, clock)
            subscribe(outside.state)
            assertEquals(emptyList<CalendarPeriod>(), outside.state.value.summaries)

            val inWindow = HomeViewModel(library, stats, player, playlists, generated, summaries, clockOn("2026-11-25"))
            subscribe(inWindow.state)
            assertEquals(listOf(autumn), inWindow.state.value.summaries)
            summaries.withListens.value = setOf(year)
            assertEquals(emptyList<CalendarPeriod>(), inWindow.state.value.summaries)

            val newYear = HomeViewModel(library, stats, player, playlists, generated, summaries, clockOn("2027-01-07"))
            subscribe(newYear.state)
            assertEquals(listOf(year), newYear.state.value.summaries)
        }

    @Test
    fun `the summary of the year shows from the day it opens`() =
        runTest {
            val year = CalendarPeriod.Year(2026)
            summaries.withListens.value = setOf(year)

            val before = HomeViewModel(library, stats, player, playlists, generated, summaries, clockOn("2026-12-13"))
            subscribe(before.state)
            assertEquals(emptyList<CalendarPeriod>(), before.state.value.summaries)

            val opened = HomeViewModel(library, stats, player, playlists, generated, summaries, clockOn("2026-12-14"))
            subscribe(opened.state)
            assertEquals(listOf(year), opened.state.value.summaries)
        }

    @Test
    fun `continue listening shows the album of the track in the queue while there is no history`() =
        runTest {
            val viewModel = HomeViewModel(library, stats, player, playlists, generated, summaries, clock)
            subscribe(viewModel.state)
            assertEquals(emptyList<ContinueItem>(), viewModel.state.value.continueItems)

            player.state.value = PlayerState(currentTrack = second)
            assertEquals(listOf(ContinueItem.AlbumItem(album)), viewModel.state.value.continueItems)

            player.state.value = PlayerState(currentTrack = second.copy(albumId = null))
            assertEquals(emptyList<ContinueItem>(), viewModel.state.value.continueItems)
        }

    @Test
    fun `continue listening follows the history and drops the queue album`() =
        runTest {
            val viewModel = HomeViewModel(library, stats, player, playlists, generated, summaries, clock)
            subscribe(viewModel.state)
            player.state.value = PlayerState(currentTrack = second)

            stats.recent.value = listOf(RecentAlbum(album.id, 10))
            assertEquals(listOf(ContinueItem.AlbumItem(album)), viewModel.state.value.continueItems)

            stats.recent.value = listOf(RecentAlbum(999L, 10))
            assertEquals(listOf(ContinueItem.AlbumItem(album)), viewModel.state.value.continueItems)
        }

    @Test
    fun `continue listening puts a started playlist among the albums`() =
        runTest {
            val viewModel = HomeViewModel(library, stats, player, playlists, generated, summaries, clock)
            subscribe(viewModel.state)
            stats.recent.value = listOf(RecentAlbum(album.id, 10))
            val mix = Playlist(1, "Mix", 2, first.id, 0, lastPlayedAtMs = 20)

            playlists.playlists.value = listOf(mix)

            assertEquals(
                listOf(ContinueItem.PlaylistItem(mix), ContinueItem.AlbumItem(album)),
                viewModel.state.value.continueItems,
            )
        }

    @Test
    fun `a failed scan is shown and the next attempt clears it`() =
        runTest {
            val failing =
                FakeLibrary(
                    listOf(first),
                    listOf(album),
                    emptyList(),
                ).apply { scanError = IllegalStateException() }
            val viewModel = HomeViewModel(failing, stats, player, playlists, generated, summaries, clock)
            subscribe(viewModel.state)

            viewModel.onScanRequested()
            assertEquals(true, viewModel.state.value.scanFailed)
            assertEquals(false, viewModel.state.value.isScanning)

            failing.scanError = null
            viewModel.onScanRequested()
            assertEquals(false, viewModel.state.value.scanFailed)
        }

    @Test
    fun `the generated playlists of the day are built after each scan and shown when big enough`() =
        runTest {
            val viewModel = HomeViewModel(library, stats, player, playlists, generated, summaries, clock)
            subscribe(viewModel.state)
            viewModel.onScanRequested()
            assertEquals(1, generated.ensured)

            val onRepeat = GeneratedPlaylist(GeneratedKind.ON_REPEAT, 1, 0, trackCount = 20, createdAtMs = 0)
            val tiny = GeneratedPlaylist(GeneratedKind.BEST_RATED, 1, 2, trackCount = 4, createdAtMs = 0)
            generated.playlists.value = listOf(onRepeat, tiny)
            assertEquals(listOf(onRepeat), viewModel.state.value.generated)
            assertEquals(emptyList<ContinueItem>(), viewModel.state.value.continueItems)

            val played = onRepeat.copy(lastStartedAtMs = 30)
            generated.playlists.value = listOf(played)
            assertEquals(listOf(ContinueItem.GeneratedItem(played)), viewModel.state.value.continueItems)
        }

    @Test
    fun `a missing album is told apart from a loading one`() =
        runTest {
            val viewModel = albumViewModel(999L, library)
            assertEquals(false, viewModel.state.value.isLoaded)
            subscribe(viewModel.state)

            assertEquals(null, viewModel.state.value.album)
            assertEquals(true, viewModel.state.value.isLoaded)
        }

    @Test
    fun `the artist list follows the chosen sort`() =
        runTest {
            val viewModel = ArtistListViewModel(library, FakeCompounds(), FakeSortSettings())
            subscribe(viewModel.state)
            assertEquals(listOf(anna, bob), viewModel.state.value.artists)

            viewModel.onSortChosen(ArtistSortField.Name)

            assertEquals(listOf(bob, anna), viewModel.state.value.artists)
        }

    @Test
    fun `the artist card shows the artist and their albums`() =
        runTest {
            val viewModel = ArtistViewModel(library, stats, player, SavedStateHandle(mapOf(ARTIST_ID_ARG to anna.id)))
            subscribe(viewModel.state)

            assertEquals(anna, viewModel.state.value.artist)
            assertEquals(ArtistDiscography(albums = listOf(album)), viewModel.state.value.discography)
        }

    @Test
    fun `the artist card follows the rating of the artist`() =
        runTest {
            val viewModel = ArtistViewModel(library, stats, player, SavedStateHandle(mapOf(ARTIST_ID_ARG to anna.id)))
            subscribe(viewModel.state)
            assertEquals(null, viewModel.state.value.artist?.ratingTenths)

            library.artists.value = listOf(anna.copy(ratingTenths = 84))

            assertEquals(84, viewModel.state.value.artist?.ratingTenths)
        }

    @Test
    fun `the artist card shows the top songs with their listens`() =
        runTest {
            stats.artistTop.value = listOf(topSecond, topFirst)
            val viewModel = ArtistViewModel(library, stats, player, SavedStateHandle(mapOf(ARTIST_ID_ARG to anna.id)))
            subscribe(viewModel.state)

            assertEquals(listOf(second to 4, first to 3), viewModel.state.value.topSongs.map { it.track to it.plays })
        }

    @Test
    fun `a top song that is no longer in the library is left out`() =
        runTest {
            stats.artistTop.value = listOf(TopTrack(99, "Gone", listOf("A"), 5, 500), topFirst)
            val viewModel = ArtistViewModel(library, stats, player, SavedStateHandle(mapOf(ARTIST_ID_ARG to anna.id)))
            subscribe(viewModel.state)

            assertEquals(listOf(first), viewModel.state.value.topSongs.map { it.track })
        }

    @Test
    fun `tapping a top song plays the top songs from it`() =
        runTest {
            stats.artistTop.value = listOf(topSecond, topFirst)
            val viewModel = ArtistViewModel(library, stats, player, SavedStateHandle(mapOf(ARTIST_ID_ARG to anna.id)))
            subscribe(viewModel.state)

            viewModel.onTopSongClicked(1)
            viewModel.onTopSongClicked(5)

            assertEquals(listOf(listOf(second, first) to 1), player.played)
        }

    @Test
    fun `the artist card opens by name`() =
        runTest {
            val viewModel =
                ArtistViewModel(
                    library,
                    stats,
                    player,
                    SavedStateHandle(mapOf(ARTIST_ID_ARG to NO_ARTIST, ARTIST_NAME_ARG to "B")),
                )
            subscribe(viewModel.state)

            assertEquals(bob, viewModel.state.value.artist)
        }

    @Test
    fun `an unknown name shows no artist once loaded`() =
        runTest {
            val viewModel =
                ArtistViewModel(library, stats, player, SavedStateHandle(mapOf(ARTIST_NAME_ARG to "Nobody")))
            subscribe(viewModel.state)

            assertNull(viewModel.state.value.artist)
            assertEquals(true, viewModel.state.value.isLoaded)
        }

    @Test
    fun `a picked photo goes to the library and a broken one is ignored`() =
        runTest {
            val viewModel = ArtistViewModel(library, stats, player, SavedStateHandle(mapOf(ARTIST_ID_ARG to anna.id)))
            subscribe(viewModel.state)

            viewModel.onPhotoPicked("content://media/picker/1")
            viewModel.onPhotoPicked(FakeLibrary.BROKEN_PICTURE)
            viewModel.onPhotoRemoved()

            assertEquals(listOf("set 7 content://media/picker/1", "remove 7"), library.photoCalls)
        }

    @Test
    fun `the songs of an artist are titled with their name`() =
        runTest {
            val viewModel = tracksViewModel(library, SavedStateHandle(mapOf(ARTIST_ID_ARG to anna.id)))
            subscribe(viewModel.state)

            assertEquals(listOf(first, second), viewModel.state.value.tracks)
            assertEquals("A", viewModel.state.value.artistName)
        }

    @Test
    fun `without an artist the list has every track`() =
        runTest {
            val viewModel = tracksViewModel(library, SavedStateHandle(mapOf(ARTIST_ID_ARG to NO_ARTIST)))
            subscribe(viewModel.state)

            assertEquals(listOf(first, second), viewModel.state.value.tracks)
            assertNull(viewModel.state.value.artistName)
        }

    @Test
    fun `home knows when the library is empty`() =
        runTest {
            val viewModel =
                HomeViewModel(
                    FakeLibrary(emptyList(), emptyList(), emptyList()),
                    stats,
                    player,
                    playlists,
                    generated,
                    summaries,
                    clock,
                )
            subscribe(viewModel.state)

            assertEquals(false, viewModel.state.value.hasMusic)
        }

    private fun <T> TestScope.subscribe(state: StateFlow<T>) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { state.collect {} }
    }

    @Test
    fun `the check finds doubled artists and merges the group into the chosen spelling`() =
        runTest {
            val doubled =
                FakeLibrary(emptyList(), emptyList(), listOf(Artist(1, "Beyoncé", 2), Artist(2, "Beyonce", 5), bob))
            val check = FakeCheck()
            val viewModel = ArtistCheckViewModel(doubled, check)
            subscribe(viewModel.state)

            val group = viewModel.state.value.groups.single()
            assertEquals(2L, group.keepId)

            viewModel.onKeepChosen(0, 1)
            viewModel.onApply(0)

            assertEquals(listOf(1L to listOf(2L)), check.merges)
            assertEquals(emptyList<CheckGroup>(), viewModel.state.value.groups)
            assertEquals(1, viewModel.state.value.appliedCount)
        }

    @Test
    fun `skipping a group merges nothing and a clean library has no groups`() =
        runTest {
            val doubled = FakeLibrary(emptyList(), emptyList(), listOf(Artist(1, "Pink", 1), Artist(2, "P!nk", 1)))
            val check = FakeCheck()
            val viewModel = ArtistCheckViewModel(doubled, check)
            subscribe(viewModel.state)
            viewModel.onSkip(0)
            assertEquals(emptyList<CheckGroup>(), viewModel.state.value.groups)
            assertEquals(emptyList<Pair<Long, List<Long>>>(), check.merges)

            val clean = ArtistCheckViewModel(library, check)
            subscribe(clean.state)
            assertEquals(true, clean.state.value.isLoaded)
            assertEquals(emptyList<CheckGroup>(), clean.state.value.groups)
        }

    @Test
    fun `ticked artists keep their order and unticking removes one`() =
        runTest {
            val viewModel = ArtistListViewModel(library, FakeCompounds(), FakeSortSettings())
            subscribe(viewModel.state)

            viewModel.onSelectionToggled()
            viewModel.onArtistTicked(bob.id)
            viewModel.onArtistTicked(anna.id)
            assertEquals(listOf(bob.id, anna.id), viewModel.state.value.selectedIds)

            viewModel.onArtistTicked(bob.id)
            assertEquals(listOf(anna.id), viewModel.state.value.selectedIds)

            viewModel.onSelectionToggled()
            assertEquals(false, viewModel.state.value.selecting)
            assertEquals(emptyList<Long>(), viewModel.state.value.selectedIds)
        }

    @Test
    fun `the remember dialog needs two artists and suggests their names in the ticked order`() =
        runTest {
            val viewModel = ArtistListViewModel(library, FakeCompounds(), FakeSortSettings())
            subscribe(viewModel.state)
            viewModel.onSelectionToggled()
            viewModel.onArtistTicked(bob.id)

            viewModel.onRememberClicked()
            assertNull(viewModel.state.value.remember)

            viewModel.onArtistTicked(anna.id)
            viewModel.onRememberClicked()
            assertEquals(listOf("B", "A"), viewModel.state.value.remember?.parts)
            assertEquals("B, A", viewModel.state.value.remember?.name)

            viewModel.onPartMoved(0, 1)
            assertEquals(listOf("A", "B"), viewModel.state.value.remember?.parts)
            assertEquals("A, B", viewModel.state.value.remember?.name)

            viewModel.onPartMoved(0, -1)
            assertEquals(listOf("A", "B"), viewModel.state.value.remember?.parts)
        }

    @Test
    fun `a wrong name is refused and a right one is saved and ends the choice mode`() =
        runTest {
            val compounds = FakeCompounds()
            val viewModel = ArtistListViewModel(library, compounds, FakeSortSettings())
            subscribe(viewModel.state)
            viewModel.onSelectionToggled()
            viewModel.onArtistTicked(anna.id)
            viewModel.onArtistTicked(bob.id)
            viewModel.onRememberClicked()

            viewModel.onNameChanged("A B")
            viewModel.onRememberConfirmed()
            assertEquals(CompoundNameProblem.TooShort, viewModel.state.value.remember?.problem)

            viewModel.onNameChanged("B, A")
            viewModel.onRememberConfirmed()
            assertEquals(CompoundNameProblem.NotSelectedParts, viewModel.state.value.remember?.problem)
            assertEquals(emptyList<String>(), compounds.remembered)

            viewModel.onNameChanged("A, B")
            viewModel.onRememberConfirmed()
            assertEquals(listOf("A, B"), compounds.remembered)
            assertNull(viewModel.state.value.remember)
            assertEquals(false, viewModel.state.value.selecting)
        }

    @Test
    fun `a name that is already a rule is reported and keeps the dialog open`() =
        runTest {
            val compounds = FakeCompounds(result = -1)
            val viewModel = ArtistListViewModel(library, compounds, FakeSortSettings())
            subscribe(viewModel.state)
            viewModel.onSelectionToggled()
            viewModel.onArtistTicked(anna.id)
            viewModel.onArtistTicked(bob.id)
            viewModel.onRememberClicked()

            viewModel.onRememberConfirmed()

            assertEquals(true, viewModel.state.value.remember?.duplicate)
            assertEquals(true, viewModel.state.value.selecting)
        }

    private class FakeCompounds(
        private val result: Int = 0,
        private val affected: Int = 0,
    ) : CompoundRepository {
        val remembered = mutableListOf<String>()
        val removed = mutableListOf<Long>()

        override fun observeRules(): Flow<List<CompoundRule>> = MutableStateFlow(emptyList())

        override suspend fun compoundNames() = CompoundNames.None

        override suspend fun syncBuiltIn() = Unit

        override suspend fun remember(name: String): Int {
            if (result >= 0) remembered += name
            return result
        }

        override suspend fun remove(id: Long): Int {
            removed += id
            return 0
        }

        override suspend fun countAffectedBy(id: Long) = affected

        override suspend fun enable(id: Long) = 0
    }

    private class FakeCheck : ArtistCheckRepository {
        val merges = mutableListOf<Pair<Long, List<Long>>>()

        override suspend fun merge(
            keepId: Long,
            variantIds: List<Long>,
        ) {
            merges += keepId to variantIds
        }
    }

    /** Only the history of albums matters to the home screen. */
    private class FakeStats : StatsRepository {
        val recent = MutableStateFlow<List<RecentAlbum>>(emptyList())
        val artistTop = MutableStateFlow<List<TopTrack>>(emptyList())

        override fun totals(period: StatsPeriod) = error("not used")

        override fun topTracks(
            period: StatsPeriod,
            limit: Int,
        ) = error("not used")

        override fun topAlbums(
            period: StatsPeriod,
            limit: Int,
        ) = error("not used")

        override fun topArtists(
            period: StatsPeriod,
            limit: Int,
        ) = error("not used")

        override fun artistTopTracks(
            artistId: Long,
            limit: Int,
        ) = artistTop

        override fun recentAlbums(limit: Int) = recent
    }

    internal class FakeLibrary(
        tracks: List<Track>,
        albums: List<Album>,
        artists: List<Artist>,
    ) : LibraryRepository {
        private val tracks = MutableStateFlow(tracks)
        private val albums = MutableStateFlow(albums)
        val artists = MutableStateFlow(artists)
        val photoCalls = mutableListOf<String>()

        /** The library now holds [list], as after a scan. */
        fun replaceTracks(list: List<Track>) {
            tracks.value = list
        }

        override fun observeArtists(): Flow<List<Artist>> = artists

        override fun observeArtistTracks(artistId: Long): Flow<List<Track>> =
            combine(tracks, artists) { list, artists ->
                val name = artists.firstOrNull { it.id == artistId }?.name
                list.filter { it.artists.contains(name) }
            }

        /** Albums credited to the artist go to "Albums", the rest of their albums to "Appears on". */
        override fun observeArtistAlbums(artistId: Long): Flow<ArtistDiscography> =
            combine(observeArtistTracks(artistId), albums, artists) { list, albums, artists ->
                val name = artists.firstOrNull { it.id == artistId }?.name
                val theirs = albums.filter { album -> list.any { it.albumId == album.id } }
                val (credited, others) = theirs.partition { name in it.artists }
                ArtistDiscography(albums = credited, appearsOn = others)
            }

        override suspend fun artistId(name: String): Long? = artists.value.firstOrNull { it.name == name }?.id

        override suspend fun artistsOfTrack(trackId: Long): List<ArtistRef> =
            tracks.value.firstOrNull { it.id == trackId }?.artists.orEmpty().mapNotNull { name ->
                artists.value.firstOrNull { it.name == name }?.let { ArtistRef(it.id, it.name, it.photoPath) }
            }

        override suspend fun setArtistPhoto(
            artistId: Long,
            sourceUri: String,
        ) {
            if (sourceUri == BROKEN_PICTURE) error("Not an image")
            photoCalls += "set $artistId $sourceUri"
        }

        override suspend fun removeArtistPhoto(artistId: Long) {
            photoCalls += "remove $artistId"
        }

        override fun observeTracks(): Flow<List<Track>> = tracks

        override fun observeAlbums(): Flow<List<Album>> = albums

        override fun observeAlbumTracks(albumId: Long): Flow<List<Track>> =
            tracks.map { list -> list.filter { it.albumId == albumId } }

        override suspend fun tracksByIds(ids: List<Long>): List<Track> = tracks.value.filter { it.id in ids }

        var scanError: Exception? = null

        override suspend fun scan() {
            scanError?.let { throw it }
        }

        companion object {
            const val BROKEN_PICTURE = "content://broken"
        }
    }
}
