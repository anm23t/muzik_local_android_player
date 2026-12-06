package org.muzzzlo.player.feature.library

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.DuplicateGroup
import org.muzzzlo.player.core.model.DuplicateRepository
import org.muzzzlo.player.core.model.DuplicateTrack

@OptIn(ExperimentalCoroutinesApi::class)
class DuplicatesViewModelTest {
    private fun copy(
        id: Long,
        plays: Int,
    ) = DuplicateTrack(id, "Song", "song", listOf("A"), setOf(1), 200_000, plays = plays)

    private val group = DuplicateGroup(listOf(copy(1, 5), copy(2, 1), copy(3, 3)))
    private val groups = MutableStateFlow(listOf(group))
    private val dismissed = mutableListOf<DuplicateGroup>()
    private val repository =
        object : DuplicateRepository {
            override fun observeGroups(): Flow<List<DuplicateGroup>> = groups

            override suspend fun dismiss(group: DuplicateGroup) {
                dismissed += group
                groups.value = groups.value - group
            }

            override suspend fun moveData(
                fromTrackId: Long,
                toTrackId: Long,
            ) = Unit
        }

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `groups show and not duplicates hides one`() =
        runTest {
            val vm = DuplicatesViewModel(repository)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
            assertEquals(listOf(group), vm.state.value.groups)

            vm.onNotDuplicates(group)

            assertEquals(listOf(group), dismissed)
            assertEquals(emptyList<DuplicateGroup>(), vm.state.value.groups)
        }

    @Test
    fun `the most played copy left takes over the data of the deleted one`() {
        val vm = DuplicatesViewModel(repository)

        assertEquals(3L, vm.keeperFor(group, copy(1, 5))?.trackId)
        assertEquals(1L, vm.keeperFor(group, copy(3, 3))?.trackId)
    }
}
