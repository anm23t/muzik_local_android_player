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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.FoundLyrics
import org.muzzzlo.player.core.model.LyricsFileResult
import org.muzzzlo.player.core.model.LyricsFileStore
import org.muzzzlo.player.core.model.LyricsFileType
import org.muzzzlo.player.core.model.LyricsQuery
import org.muzzzlo.player.core.model.OnlineLookup
import org.muzzzlo.player.core.model.OnlineLyricsSource
import org.muzzzlo.player.core.model.OnlineSource
import org.muzzzlo.player.core.model.OnlineSourceSwitches
import org.muzzzlo.player.core.model.TagWriteResult
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackTags
import org.muzzzlo.player.core.tags.WritePermissionRequest

@OptIn(ExperimentalCoroutinesApi::class)
class LyricsFindViewModelTest {
    private val track = Track(1, "content://media/1", "Song", listOf("A", "B"), null, "Low Tide", 201_000, 1)
    private val repository =
        AlbumFakeTags(mapOf(1L to TrackTags(title = "Song", artists = listOf("A", "B"))), emptyMap())
    private val queries = mutableListOf<LyricsQuery>()
    private var found: OnlineLookup<FoundLyrics> = OnlineLookup.Found(FoundLyrics.Text("words", synced = false))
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
    private var permission: WritePermissionRequest = WritePermissionRequest.RuntimePermission("write")

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun build() =
        LyricsFindViewModel(
            source =
                OnlineLyricsSource { query ->
                    queries += query
                    found
                },
            switches = switches,
            library = AlbumFakeLibrary(listOf(track)),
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
            permissions = { permission },
            savedState = SavedStateHandle(mapOf(TRACK_ID_ARG to 1L)),
        )

    @Test
    fun `opening the screen searches for the track`() {
        val state = build().state.value

        assertEquals(listOf(LyricsQuery("A", "Song", "Low Tide", 201_000)), queries)
        assertEquals("Song", state.title)
        assertEquals(LyricsSearch.Found("words", synced = false), state.search)
        assertTrue(state.canSave)
    }

    @Test
    fun `saving writes the text into the tag and closes`() {
        val viewModel = build()

        viewModel.onSave()

        assertEquals("words", repository.writes.single().second.lyrics)
        assertEquals("Song", repository.writes.single().second.title)
        assertTrue(viewModel.state.value.done)
    }

    @Test
    fun `a write that needs permission is repeated once it is given`() {
        repository.results[1L] = TagWriteResult.NeedsPermission
        val viewModel = build()

        viewModel.onSave()
        assertEquals(permission, viewModel.state.value.permissionRequest)
        assertFalse(viewModel.state.value.done)

        viewModel.onPermissionResult(granted = true)
        assertEquals(2, repository.writes.size)
        assertTrue(viewModel.state.value.done)
    }

    @Test
    fun `a refused permission and a failed write are shown`() {
        repository.results[1L] = TagWriteResult.NeedsPermission
        val refused = build()
        refused.onSave()
        refused.onPermissionResult(granted = false)
        assertEquals(WriteProblem.PermissionDenied, refused.state.value.problem)

        repository.results[1L] = TagWriteResult.WriteFailed
        val failed = build()
        failed.onSave()
        assertEquals(WriteProblem.Failed(TagWriteResult.WriteFailed), failed.state.value.problem)
        failed.onDismissProblem()
        assertFalse(failed.state.value.done)
    }

    @Test
    fun `with lrclib off the screen asks first and a refusal closes it`() {
        switches.enabled.value = emptySet()
        val viewModel = build()
        assertEquals(OnlineSource.LRCLIB, viewModel.state.value.consent)
        assertEquals(emptyList<LyricsQuery>(), queries)

        viewModel.onConsent(false)

        assertTrue(viewModel.state.value.done)
        assertEquals(emptyList<LyricsQuery>(), queries)
    }

    @Test
    fun `a failed search can be tried again`() {
        found = OnlineLookup.Failed
        val viewModel = build()
        assertEquals(LyricsSearch.Failed, viewModel.state.value.search)

        found = OnlineLookup.Found(FoundLyrics.Instrumental)
        viewModel.onRetry()

        assertEquals(LyricsSearch.Instrumental, viewModel.state.value.search)
        assertFalse(viewModel.state.value.canSave)
    }

    @Test
    fun `the preview drops the times of synchronised lyrics`() {
        assertEquals("One\nTwo", previewText("[00:01.00] One\n[00:02.00] Two"))
        assertEquals("Plain words", previewText("Plain words"))
    }
}
