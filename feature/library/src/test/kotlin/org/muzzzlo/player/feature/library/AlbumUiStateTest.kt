package org.muzzzlo.player.feature.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.HoursMinutes
import org.muzzzlo.player.core.model.Track

class AlbumUiStateTest {
    @Test
    fun `the album length is the sum of its tracks`() {
        val state = AlbumUiState(tracks = listOf(track(1, 2_400_000), track(2, 1_920_000)))

        assertEquals(HoursMinutes(1, 12), state.duration)
    }

    @Test
    fun `unknown lengths do not pull the sum down`() {
        val state = AlbumUiState(tracks = listOf(track(1, 180_000), track(2, -1)))

        assertEquals(HoursMinutes(0, 3), state.duration)
    }

    @Test
    fun `an album without tracks or lengths shows none`() {
        assertNull(AlbumUiState().duration)
        assertNull(AlbumUiState(tracks = listOf(track(1, 0))).duration)
    }

    private fun track(
        id: Long,
        durationMs: Long,
    ) = Track(id, "content://$id", "Song $id", emptyList(), 1, "Album", durationMs, null)
}
