package org.muzzzlo.player.feature.tageditor

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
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
import org.muzzzlo.player.core.model.Album
import org.muzzzlo.player.core.model.AppSettings
import org.muzzzlo.player.core.model.Artist
import org.muzzzlo.player.core.model.ArtistDiscography
import org.muzzzlo.player.core.model.ArtistRef
import org.muzzzlo.player.core.model.AudioFormat
import org.muzzzlo.player.core.model.EmbeddedPicture
import org.muzzzlo.player.core.model.FileTags
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.RenameOutcome
import org.muzzzlo.player.core.model.RenameStatus
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.core.model.TagEdit
import org.muzzzlo.player.core.model.TagReadResult
import org.muzzzlo.player.core.model.TagWriteResult
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackFileInfo
import org.muzzzlo.player.core.model.TrackFileRenamer
import org.muzzzlo.player.core.model.TrackTagRepository
import org.muzzzlo.player.core.model.TrackTags
import org.muzzzlo.player.core.tags.WritePermissionRequest
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class RenameViewModelTest {
    private val files =
        mutableMapOf(
            1L to TrackFileInfo("content://1", "a.mp3", "Music/A/"),
            2L to TrackFileInfo("content://2", "b.flac", "Music/A/"),
            3L to TrackFileInfo("content://3", "Clash.mp3", "Music/A/"),
        )
    private val tags =
        mapOf(
            1L to TrackTags(title = "First", trackNumber = 1, trackTotal = 3),
            2L to TrackTags(title = "Second", trackNumber = 2, trackTotal = 3),
            3L to TrackTags(title = "Third", trackNumber = 3, trackTotal = 3),
        )
    private val folderNames = mutableSetOf("a.mp3", "b.flac", "Clash.mp3", "03 - Third.mp3")
    private val answers = mutableMapOf<Long, ArrayDeque<RenameOutcome>>()
    private val renamed = mutableListOf<Pair<Long, String>>()
    private val savedTemplates = mutableListOf<String>()
    private val permissionRequests = mutableListOf<List<String>>()
    private var permissionAnswer: WritePermissionRequest = WritePermissionRequest.NotNeeded

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(ids: List<Long> = listOf(1, 2, 3)) =
        RenameViewModel(
            renamer = FakeRenamer(),
            tags = FakeTags(),
            library = FakeLibrary(),
            settings = settings(),
            permissions = { uris ->
                permissionRequests += uris
                permissionAnswer
            },
            savedState = SavedStateHandle(mapOf(RENAME_TRACK_IDS_ARG to trackIdsArgument(ids))),
        )

    @Test
    fun `the plan shows old and new names, a taken name is a conflict`() {
        val state = viewModel().state.value

        assertFalse(state.isLoading)
        assertEquals("{track} - {title}", state.template)
        assertEquals(listOf("01 - First.mp3", "02 - Second.flac", "03 - Third.mp3"), state.plans.map { it.to })
        assertEquals(
            listOf(RenameStatus.RENAME, RenameStatus.RENAME, RenameStatus.CONFLICT),
            state.plans.map { it.status },
        )
        assertEquals(2, state.toRename)
    }

    @Test
    fun `a new template changes the plan and is kept as a setting`() {
        val vm = viewModel()

        vm.onTemplateChange("{title}")

        assertEquals(listOf("First.mp3", "Second.flac", "Third.mp3"), vm.state.value.plans.map { it.to })
        assertEquals(listOf("{title}"), savedTemplates)
    }

    @Test
    fun `renaming asks once for all files and renames those that get a new name`() {
        val vm = viewModel()

        vm.onRename()

        assertEquals(listOf(listOf("content://1", "content://2")), permissionRequests)
        assertEquals(listOf(1L to "01 - First.mp3", 2L to "02 - Second.flac"), renamed)
        assertEquals(RenameResult(renamed = 2, failed = emptyList()), vm.state.value.result)
        vm.onResultDismissed()
        assertTrue(vm.state.value.done)
    }

    @Test
    fun `a refused permission renames nothing and says so`() {
        permissionAnswer = WritePermissionRequest.RuntimePermission("write")
        val vm = viewModel()

        vm.onRename()
        vm.onPermissionResult(granted = false)

        assertEquals(emptyList<Pair<Long, String>>(), renamed)
        assertEquals(RenameResult(0, listOf("a.mp3", "b.flac"), refused = true), vm.state.value.result)
    }

    @Test
    fun `a file that needs consent of its own pauses the run and goes on after it`() {
        answers[2L] = ArrayDeque(listOf(RenameOutcome.NEEDS_PERMISSION, RenameOutcome.RENAMED))
        val vm = viewModel()

        vm.onRename()

        assertEquals(listOf(listOf("content://1", "content://2"), listOf("content://2")), permissionRequests)
        assertEquals(RenameResult(renamed = 2, failed = emptyList()), vm.state.value.result)
    }

    @Test
    fun `a failed file keeps its name and is named in the result`() {
        answers[1L] = ArrayDeque(listOf(RenameOutcome.FAILED))
        val vm = viewModel()

        vm.onRename()

        assertEquals(RenameResult(renamed = 1, failed = listOf("a.mp3")), vm.state.value.result)
    }

    @Test
    fun `a track whose file is gone is left out`() {
        files.remove(2L)

        val plans = viewModel().state.value.plans

        assertEquals(listOf(1L, 3L), plans.map { it.trackId })
    }

    @Test
    fun `nothing to rename offers no button`() {
        val vm = viewModel(listOf(3))

        vm.onRename()

        assertFalse(vm.state.value.canRename)
        assertNull(vm.state.value.result)
    }

    private fun settings(): SettingsRepository {
        val flow = MutableStateFlow(AppSettings())
        return Proxy.newProxyInstance(
            SettingsRepository::class.java.classLoader,
            arrayOf(SettingsRepository::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getSettings" -> flow
                "setRenameTemplate" -> {
                    savedTemplates += args[0] as String
                    Unit
                }
                else -> error("Not used: ${method.name}")
            }
        } as SettingsRepository
    }

    private inner class FakeRenamer : TrackFileRenamer {
        override suspend fun fileOf(trackId: Long): TrackFileInfo? = files[trackId]

        override suspend fun namesIn(folders: Set<String>): Map<String, Set<String>> =
            folders.associateWith { folderNames }

        override suspend fun rename(
            trackId: Long,
            newName: String,
        ): RenameOutcome {
            val outcome = answers[trackId]?.removeFirstOrNull() ?: RenameOutcome.RENAMED
            if (outcome == RenameOutcome.RENAMED) renamed += trackId to newName
            return outcome
        }
    }

    private inner class FakeTags : TrackTagRepository {
        override suspend fun readTags(trackId: Long): TagReadResult =
            TagReadResult.Success(FileTags(AudioFormat.MP3, 4, tags.getValue(trackId), null))

        override suspend fun readCover(trackId: Long): EmbeddedPicture? = null

        override suspend fun writeTags(
            trackId: Long,
            edit: TagEdit,
        ): TagWriteResult = error("Not used")
    }

    private class FakeLibrary : LibraryRepository {
        override fun observeTracks(): Flow<List<Track>> = emptyFlow()

        override fun observeAlbums(): Flow<List<Album>> = emptyFlow()

        override fun observeAlbumTracks(albumId: Long): Flow<List<Track>> = emptyFlow()

        override fun observeArtists(): Flow<List<Artist>> = emptyFlow()

        override fun observeArtistTracks(artistId: Long): Flow<List<Track>> = emptyFlow()

        override fun observeArtistAlbums(artistId: Long): Flow<ArtistDiscography> = emptyFlow()

        override suspend fun artistId(name: String): Long? = null

        override suspend fun artistsOfTrack(trackId: Long): List<ArtistRef> = emptyList()

        override suspend fun setArtistPhoto(
            artistId: Long,
            sourceUri: String,
        ) = Unit

        override suspend fun removeArtistPhoto(artistId: Long) = Unit

        override suspend fun tracksByIds(ids: List<Long>): List<Track> = emptyList()

        override suspend fun scan() = Unit
    }
}
