package org.muzzzlo.player.feature.tageditor

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.AppSettings
import org.muzzzlo.player.core.model.FoundLyrics
import org.muzzzlo.player.core.model.Lyrics
import org.muzzzlo.player.core.model.LyricsFileResult
import org.muzzzlo.player.core.model.LyricsFileStore
import org.muzzzlo.player.core.model.LyricsFileType
import org.muzzzlo.player.core.model.LyricsRepository
import org.muzzzlo.player.core.model.LyricsSource
import org.muzzzlo.player.core.model.OnlineLookup
import org.muzzzlo.player.core.model.OnlineLyricsSource
import org.muzzzlo.player.core.model.OnlineSource
import org.muzzzlo.player.core.model.OnlineSourceSwitches
import org.muzzzlo.player.core.model.TagWriteResult
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackLyrics
import org.muzzzlo.player.core.model.TrackTags
import org.muzzzlo.player.core.tags.WritePermissionRequest

@OptIn(ExperimentalCoroutinesApi::class)
class LyricsBatchViewModelTest {
    private val tracks = (1L..5L).map { Track(it, "content://$it", "Song $it", listOf("A"), null, null, 1_000, null) }
    private val repository =
        AlbumFakeTags(tracks.associate { it.id to TrackTags(title = it.title) }, emptyMap())
    private val withLyrics = mutableSetOf<Long>()
    private val answers = mutableMapOf<String, OnlineLookup<FoundLyrics>>()
    private val asked = mutableListOf<String>()
    private var held: CompletableDeferred<Unit>? = null
    private var heldTitle = "Song 1"
    private val permissionAsks = mutableListOf<List<String>>()
    private var permission: WritePermissionRequest = WritePermissionRequest.NotNeeded
    private val settings = FakeSettings()
    private val switches =
        object : OnlineSourceSwitches {
            override val enabled = MutableStateFlow(setOf(OnlineSource.LRCLIB))

            override suspend fun setEnabled(
                source: OnlineSource,
                enabled: Boolean,
            ) {
                this.enabled.value = if (enabled) this.enabled.value + source else this.enabled.value - source
            }
        }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        settings.state.value = AppSettings(confirmBeforeWrite = false)
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun found(text: String) = OnlineLookup.Found(FoundLyrics.Text(text, synced = false))

    private fun build() =
        LyricsBatchViewModel(
            source =
                OnlineLyricsSource { query ->
                    asked += query.title
                    if (query.title == heldTitle) held?.await()
                    answers[query.title] ?: OnlineLookup.NotFound
                },
            switches = switches,
            library = AlbumFakeLibrary(tracks),
            lyrics =
                LyricsRepository { id ->
                    TrackLyrics(Lyrics.Plain("Has"), LyricsSource.TAG).takeIf { id in withLyrics }
                },
            tags = repository,
            files =
                object : LyricsFileStore {
                    override suspend fun replace(
                        trackId: Long,
                        type: LyricsFileType,
                        text: String,
                    ): LyricsFileResult = error("lyrics from the network go into the tag")

                    override suspend fun grantFolder(treeUri: String) = Unit
                },
            permissions = { uris ->
                permissionAsks += uris
                permission
            },
            settings = settings,
            savedState = SavedStateHandle(mapOf(BATCH_TRACK_IDS_ARG to "1,2,3")),
        )

    private val written get() = repository.writes.map { it.first to it.second.lyrics }

    @Test
    fun `tracks with lyrics are skipped and found lyrics are written one by one`() {
        withLyrics += 1L
        answers["Song 2"] = found("two")
        answers["Song 3"] = OnlineLookup.Found(FoundLyrics.Instrumental)

        val state = build().state.value

        assertEquals(listOf("Song 2", "Song 3"), asked)
        assertEquals(listOf(2L to "two"), written)
        assertEquals(LyricsBatchPhase.Finished, state.phase)
        assertEquals(1, state.written)
        assertEquals(2, state.wanted)
        assertEquals(1, state.skipped)
    }

    @Test
    fun `permission is asked once, only for the files that get lyrics`() {
        permission = WritePermissionRequest.RuntimePermission("write")
        answers["Song 1"] = found("one")
        answers["Song 3"] = found("three")
        val viewModel = build()

        assertEquals(listOf(listOf("content://1", "content://3")), permissionAsks)
        assertEquals(permission, viewModel.state.value.permissionRequest)
        assertEquals(emptyList<Pair<Long, String>>(), written)

        viewModel.onPermissionResult(granted = true)

        assertEquals(listOf(1L to "one", 3L to "three"), written)
        assertEquals(2, viewModel.state.value.written)
        assertEquals(LyricsBatchPhase.Finished, viewModel.state.value.phase)
    }

    @Test
    fun `a refused permission writes nothing`() {
        permission = WritePermissionRequest.RuntimePermission("write")
        answers["Song 1"] = found("one")
        val viewModel = build()

        viewModel.onPermissionResult(granted = false)

        assertEquals(emptyList<Pair<Long, String>>(), written)
        assertTrue(viewModel.state.value.permissionDenied)
        assertEquals(LyricsBatchPhase.Finished, viewModel.state.value.phase)
    }

    @Test
    fun `a file that cannot be written is named and the next one is still written`() {
        answers["Song 1"] = found("one")
        answers["Song 2"] = found("two")
        repository.results[1L] = TagWriteResult.WriteFailed

        val state = build().state.value

        assertEquals(listOf("Song 1"), state.notWritten)
        assertEquals(1, state.written)
        assertEquals(2, repository.writes.size)
    }

    @Test
    fun `a file that asks again gets its own request once`() {
        answers["Song 1"] = found("one")
        answers["Song 2"] = found("two")
        repository.results[2L] = TagWriteResult.NeedsPermission
        permission = WritePermissionRequest.RuntimePermission("write")
        val viewModel = build()
        viewModel.onPermissionResult(granted = true)

        assertEquals(listOf("content://2"), permissionAsks.last())
        viewModel.onPermissionResult(granted = true)

        assertEquals(2, viewModel.state.value.written)
        assertEquals(LyricsBatchPhase.Finished, viewModel.state.value.phase)
    }

    @Test
    fun `three failed searches in a row end the search, and what was found is written`() {
        answers["Song 1"] = OnlineLookup.Failed
        answers["Song 2"] = OnlineLookup.Failed
        answers["Song 3"] = OnlineLookup.Failed

        val state = build().state.value

        assertTrue(state.networkFailed)
        assertEquals(LyricsBatchPhase.Finished, state.phase)
        assertEquals(emptyList<List<String>>(), permissionAsks)
    }

    @Test
    fun `stop ends after the track in work and keeps what was found`() {
        answers["Song 1"] = found("one")
        answers["Song 2"] = found("two")
        held = CompletableDeferred()
        val viewModel = build()

        viewModel.onStop()
        held?.complete(Unit)

        assertEquals(listOf("Song 1"), asked)
        assertEquals(listOf(1L to "one"), written)
        assertTrue(viewModel.state.value.stopped)
        assertEquals(LyricsBatchPhase.Finished, viewModel.state.value.phase)
    }

    @Test
    fun `stop during the search still writes everything found before it`() {
        answers["Song 1"] = found("one")
        answers["Song 2"] = found("two")
        held = CompletableDeferred()
        heldTitle = "Song 2"
        val viewModel = build()

        viewModel.onStop()
        held?.complete(Unit)

        assertEquals(listOf("Song 1", "Song 2"), asked)
        assertEquals(listOf(1L to "one", 2L to "two"), written)
    }

    @Test
    fun `with the confirmation on nothing happens before start`() {
        settings.state.value = AppSettings(confirmBeforeWrite = true)
        val viewModel = build()

        assertEquals(LyricsBatchPhase.Confirm, viewModel.state.value.phase)
        assertEquals(3, viewModel.state.value.picked)
        assertEquals(emptyList<String>(), asked)

        viewModel.onStart()
        assertEquals(3, asked.size)
    }

    @Test
    fun `with lrclib off the screen asks first and a refusal closes it`() {
        switches.enabled.value = emptySet()
        val viewModel = build()
        assertEquals(OnlineSource.LRCLIB, viewModel.state.value.consent)

        viewModel.onConsent(false)

        assertTrue(viewModel.state.value.done)
        assertEquals(emptyList<String>(), asked)
    }
}
