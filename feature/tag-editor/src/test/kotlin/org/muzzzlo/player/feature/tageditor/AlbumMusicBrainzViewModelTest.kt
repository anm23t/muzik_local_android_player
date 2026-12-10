package org.muzzzlo.player.feature.tageditor

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.CoverEdit
import org.muzzzlo.player.core.model.EmbeddedPicture
import org.muzzzlo.player.core.model.MbMedium
import org.muzzzlo.player.core.model.MbRecording
import org.muzzzlo.player.core.model.MbRelease
import org.muzzzlo.player.core.model.MbReleaseSummary
import org.muzzzlo.player.core.model.MbTrack
import org.muzzzlo.player.core.model.MissingTrack
import org.muzzzlo.player.core.model.MusicBrainzReleases
import org.muzzzlo.player.core.model.MusicBrainzSource
import org.muzzzlo.player.core.model.OnlineLookup
import org.muzzzlo.player.core.model.OnlineSource
import org.muzzzlo.player.core.model.OnlineSourceSwitches
import org.muzzzlo.player.core.model.TagEdit
import org.muzzzlo.player.core.model.TagWriteResult
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackTags
import org.muzzzlo.player.core.tags.WritePermissionRequest

@OptIn(ExperimentalCoroutinesApi::class)
class AlbumMusicBrainzViewModelTest {
    private fun track(id: Long) =
        Track(id, "content://media/$id", "T$id", emptyList(), 9, "Album", 100_000L * id, id.toInt())

    private val tracks = listOf(track(1), track(2), track(3))
    private val tags =
        mapOf(
            1L to
                TrackTags(
                    title = "one",
                    artists = listOf("Ada"),
                    album = "Harbour",
                    albumArtists = listOf("Ada"),
                    trackNumber = 1,
                ),
            2L to TrackTags(title = "two", artists = listOf("Ada"), album = "Harbour", trackNumber = 2),
            3L to TrackTags(title = "Bonus", artists = listOf("Ada"), album = "Harbour", trackNumber = 7),
        )
    private val repository = AlbumFakeTags(tags, covers = emptyMap())
    private val release =
        MbRelease(
            "rel",
            "Harbour Lights",
            listOf("Ada Example"),
            2020,
            listOf(
                MbMedium(
                    1,
                    listOf(
                        MbTrack(1, "One", listOf("Ada Example"), 100_000),
                        MbTrack(2, "Two", listOf("Ada Example", "Guest"), 200_000),
                        MbTrack(3, "Three", listOf("Ada Example"), 300_000),
                    ),
                ),
            ),
        )
    private val summary =
        MbReleaseSummary("rel", "Harbour Lights", listOf("Ada Example"), 2020, "GB", listOf("CD"), 3, 1, 100)
    private val picture = EmbeddedPicture(byteArrayOf(5), "image/jpeg", EmbeddedPicture.TYPE_FRONT_COVER)
    private val switches = Switches()
    private val source = FakeReleases()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() =
        AlbumMusicBrainzViewModel(
            tags = repository,
            library = AlbumFakeLibrary(tracks),
            releases = source,
            covers = source,
            pictures = { bytes -> if (bytes.contentEquals(COVER)) picture else null },
            permissions = { WritePermissionRequest.NotNeeded },
            onlineSources = switches,
            savedState = SavedStateHandle(mapOf(BATCH_ALBUM_ID_ARG to 9L)),
        )

    private fun reviewed(): AlbumMusicBrainzViewModel {
        switches.enabled.value = setOf(OnlineSource.MUSICBRAINZ)
        source.found = OnlineLookup.Found(listOf(summary))
        source.release = OnlineLookup.Found(release)
        return viewModel().also { it.onReleaseChosen(summary) }
    }

    private val AlbumMusicBrainzViewModel.review get() = state.value.phase as AlbumMbPhase.Review

    @Test
    fun `with MusicBrainz off it asks first, and no closes the screen without a request`() {
        val viewModel = viewModel()

        assertEquals(OnlineSource.MUSICBRAINZ, viewModel.state.value.consent)
        viewModel.onConsent(false)

        assertTrue(viewModel.state.value.done)
        assertTrue(source.searches.isEmpty())
    }

    @Test
    fun `the search sends the album and its artist`() {
        switches.enabled.value = setOf(OnlineSource.MUSICBRAINZ)
        source.found = OnlineLookup.Found(listOf(summary))

        val viewModel = viewModel()

        assertEquals(listOf("Harbour" to "Ada"), source.searches)
        assertEquals(AlbumMbPhase.Releases(listOf(summary)), viewModel.state.value.phase)
    }

    @Test
    fun `the review pairs the files and tells the extra file and the missing track apart`() {
        val review = reviewed().review

        assertEquals(listOf(1L, 2L), review.rows.map { it.trackId })
        assertTrue(review.rows.all { it.checked })
        assertEquals(listOf("Bonus"), review.extraFiles)
        assertEquals(listOf(MissingTrack(1, MbTrack(3, "Three", listOf("Ada Example"), 300_000))), review.missing)
        assertTrue(review.rows.first().changes.any { it.field == TagField.Title && it.after == "One" })
    }

    @Test
    fun `apply writes the checked files with the tags of the release`() {
        val viewModel = reviewed()
        viewModel.onRowChecked(2, false)

        viewModel.onApply()

        val (id, edit) = repository.writes.single()
        assertEquals(1L, id)
        assertEquals("One", edit.title)
        assertEquals(listOf("Ada Example"), edit.artists)
        assertEquals("Harbour Lights", edit.album)
        assertEquals(2020, edit.year)
        assertEquals(3, edit.trackTotal)
        assertEquals(CoverEdit.Keep, edit.cover)
        assertTrue(viewModel.state.value.done)
    }

    @Test
    fun `the release cover goes to every checked file`() {
        source.cover = OnlineLookup.Found(COVER)
        val viewModel = reviewed()
        viewModel.onCoverWanted(true)

        assertEquals(ReleaseCover.Ready(picture), viewModel.state.value.cover)
        viewModel.onApply()

        assertEquals(
            listOf(CoverEdit.Replace(picture), CoverEdit.Replace(picture)),
            repository.writes.map { it.second.cover },
        )
    }

    @Test
    fun `a release without a cover says so and writes none`() {
        val viewModel = reviewed()
        viewModel.onCoverWanted(true)

        assertEquals(ReleaseCover.Missing, viewModel.state.value.cover)
        viewModel.onApply()
        assertTrue(repository.writes.all { it.second.cover == CoverEdit.Keep })
    }

    @Test
    fun `a failed file restores the files written before it`() {
        repository.results[2L] = TagWriteResult.WriteFailed
        val viewModel = reviewed()

        viewModel.onApply()

        assertEquals(listOf(1L, 2L, 1L), repository.writes.map { it.first })
        assertEquals(TagEdit.from(tags.getValue(1L)), repository.writes.last().second)
        assertEquals(true, viewModel.state.value.failure?.restored)
        assertFalse(viewModel.state.value.done)
    }

    @Test
    fun `nothing checked cannot be applied`() {
        val viewModel = reviewed()
        viewModel.onRowChecked(1, false)
        viewModel.onRowChecked(2, false)

        assertFalse(viewModel.state.value.canApply)
        viewModel.onApply()
        assertTrue(repository.writes.isEmpty())
    }

    @Test
    fun `back from the review goes to the releases, then leaves`() {
        val viewModel = reviewed()
        viewModel.onBack()

        assertTrue(viewModel.state.value.phase is AlbumMbPhase.Releases)
        viewModel.onBack()
        assertTrue(viewModel.state.value.done)
    }

    @Test
    fun `nothing found and a failure are told apart`() {
        switches.enabled.value = setOf(OnlineSource.MUSICBRAINZ)
        source.found = OnlineLookup.NotFound
        assertEquals(AlbumMbPhase.NothingFound, viewModel().state.value.phase)

        source.found = OnlineLookup.Failed
        assertEquals(AlbumMbPhase.Failed, viewModel().state.value.phase)
        assertNull(viewModel().state.value.consent)
    }

    private class Switches : OnlineSourceSwitches {
        override val enabled = MutableStateFlow<Set<OnlineSource>>(emptySet())

        override suspend fun setEnabled(
            source: OnlineSource,
            enabled: Boolean,
        ) {
            this.enabled.value = if (enabled) this.enabled.value + source else this.enabled.value - source
        }
    }

    private class FakeReleases : MusicBrainzReleases, MusicBrainzSource {
        var found: OnlineLookup<List<MbReleaseSummary>> = OnlineLookup.NotFound
        var release: OnlineLookup<MbRelease> = OnlineLookup.NotFound
        var cover: OnlineLookup<ByteArray> = OnlineLookup.NotFound
        val searches = mutableListOf<Pair<String, String>>()

        override suspend fun searchReleases(
            album: String,
            artist: String,
        ): OnlineLookup<List<MbReleaseSummary>> {
            searches += album to artist
            return found
        }

        override suspend fun release(id: String): OnlineLookup<MbRelease> = release

        override suspend fun searchRecordings(
            artist: String,
            title: String,
        ): OnlineLookup<List<MbRecording>> = OnlineLookup.NotFound

        override suspend fun frontCover(releaseId: String): OnlineLookup<ByteArray> = cover
    }

    private companion object {
        val COVER = byteArrayOf(7, 7)
    }
}
