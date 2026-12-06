package org.muzzzlo.player.feature.library

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.Track

/** Picking tracks in the list of all songs (task 2.7.8). */
@OptIn(ExperimentalCoroutinesApi::class)
class TrackPickingTest {
    private val one = Track(1, "content://1", "One", listOf("A"), null, null, 1_000, null)
    private val two = Track(2, "content://2", "Two", listOf("A"), null, null, 1_000, null)
    private val three = Track(3, "content://3", "Three", listOf("B"), null, null, 1_000, null)
    private val library = LibraryViewModelsTest.FakeLibrary(listOf(one, two, three), emptyList(), emptyList())
    private val player = FakePlayerController()
    private val playlists = FakePlaylists()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): TracksViewModel =
        TracksViewModel(library, player, playlists, FakeTrackMarks(), SavedStateHandle()).also { vm ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        }

    @Test
    fun `a long press starts picking and taps then pick instead of playing`() =
        runTest {
            val vm = viewModel()

            vm.onTrackLongPressed(2)
            vm.onTrackClicked(2)

            assertEquals(setOf(2L, 3L), vm.selection.value.ids)
            assertEquals(emptyList<Pair<List<Track>, Int>>(), player.played)
        }

    @Test
    fun `dropping the last picked track ends picking and taps play again`() =
        runTest {
            val vm = viewModel()
            vm.onTrackLongPressed(1)

            vm.onTrackClicked(0)
            vm.onTrackClicked(1)

            assertFalse(vm.selection.value.active)
            assertEquals(listOf(listOf(one, two, three) to 1), player.played)
        }

    @Test
    fun `select all picks the whole list and closing ends picking`() =
        runTest {
            val vm = viewModel()
            vm.onTrackLongPressed(1)

            vm.onSelectAll()
            assertEquals(3, vm.selection.value.count)

            vm.onSelectionClosed()
            assertFalse(vm.selection.value.active)
        }

    @Test
    fun `the editor gets the picked tracks in list order and picking ends`() =
        runTest {
            val vm = viewModel()
            vm.onTrackLongPressed(3)
            vm.onTrackClicked(0)

            assertEquals(listOf(1L, 3L), vm.takePicked())
            assertFalse(vm.selection.value.active)
        }

    @Test
    fun `a picked track gone from the library is dropped`() =
        runTest {
            val vm = viewModel()
            vm.onTrackLongPressed(1)
            vm.onTrackClicked(1)

            library.replaceTracks(listOf(two, three))

            assertEquals(setOf(2L), vm.selection.value.ids)
        }

    @Test
    fun `picked tracks go into a playlist together and picking ends`() =
        runTest {
            val vm = viewModel()
            vm.onTrackLongPressed(1)
            vm.onTrackClicked(2)

            vm.addPickedToPlaylist().onCreate("Picked")

            assertEquals(listOf(listOf(1L, 3L)), playlists.tracks.values.map { it.toList() })
            assertTrue(!vm.selection.value.active)
        }
}
