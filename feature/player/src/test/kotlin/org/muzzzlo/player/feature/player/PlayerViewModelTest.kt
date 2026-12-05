package org.muzzzlo.player.feature.player

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.muzzzlo.player.core.designsystem.component.ArtistChoice
import org.muzzzlo.player.core.designsystem.component.TrackAction
import org.muzzzlo.player.core.model.ArtistRef
import org.muzzzlo.player.core.model.Track

class PlayerViewModelTest {
    private val track = Track(1, "content://1", "Title", listOf("A", "B"), null, null, 1_000, null)

    @ParameterizedTest
    @EnumSource(TrackAction::class)
    fun `only queue actions reach the player`(action: TrackAction) {
        val player = FakePlayerController()
        PlayerViewModel(player, FakeLibrary(), FakePlaylists(), FakeTrackMarks()).onTrackAction(track, action)

        val expectedNext = if (action == TrackAction.PlayNext) listOf(track) else emptyList()
        val expectedQueue = if (action == TrackAction.AddToQueue) listOf(track) else emptyList()
        assertEquals(expectedNext, player.playedNext)
        assertEquals(expectedQueue, player.addedToQueue)
    }

    @Test
    fun `the picker gets the artists of the track in order with their photos`() =
        runBlocking {
            val library = FakeLibrary(mapOf(1L to listOf(ArtistRef(5, "B", "/b.jpg"), ArtistRef(4, "A"))))
            val viewModel = PlayerViewModel(FakePlayerController(), library, FakePlaylists(), FakeTrackMarks())

            assertEquals(listOf(ArtistChoice(5, "B", "/b.jpg"), ArtistChoice(4, "A", null)), viewModel.artistChoices(1))
            assertEquals(emptyList<ArtistChoice>(), viewModel.artistChoices(2))
        }

    @Test
    fun `the title opens the album the library has for the track now`() =
        runBlocking {
            // The queue still holds the track as it was added; its tags were edited since.
            val library = FakeLibrary(tracks = listOf(track.copy(albumId = 9)))
            val player = FakePlayerController()

            assertEquals(9L, PlayerViewModel(player, library, FakePlaylists(), FakeTrackMarks()).albumOf(track.id))
        }

    @Test
    fun `a track without an album, or gone from the library, opens nothing`() =
        runBlocking {
            val library = FakeLibrary(tracks = listOf(track))
            val viewModel = PlayerViewModel(FakePlayerController(), library, FakePlaylists(), FakeTrackMarks())

            assertNull(viewModel.albumOf(track.id))
            assertNull(viewModel.albumOf(2))
        }
}
