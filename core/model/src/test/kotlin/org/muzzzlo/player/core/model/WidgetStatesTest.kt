package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class WidgetStatesTest {
    private val playing =
        PlayerSnapshot(
            trackId = 7,
            title = "Song",
            artists = "A, B",
            isPlaying = true,
            positionMs = 30_000,
            durationMs = 120_000,
        )

    @Test
    fun `an empty queue shows nothing playing`() {
        val state = WidgetStates.of(PlayerSnapshot(), true, 0xFF00FF00.toInt(), "c.jpg")

        assertEquals(WidgetState.NothingPlaying, state)
    }

    @Test
    fun `a track carries its title, artists, cover and play state`() {
        val state =
            WidgetStates.of(
                playing,
                dynamicAccent = true,
                coverAccent = 0xFF112233.toInt(),
                coverPath = "c.jpg",
            )

        assertEquals(WidgetTrack(7, "Song", "A, B", "c.jpg"), state.track)
        assertEquals(true, state.isPlaying)
        assertEquals(0xFF112233.toInt(), state.accentArgb)
    }

    @Test
    fun `the dynamic accent off gives the default red`() {
        val state = WidgetStates.of(playing, dynamicAccent = false, coverAccent = 0xFF112233.toInt(), coverPath = null)

        assertNull(state.accentArgb)
    }

    @Test
    fun `a cover without an accent gives the default red`() {
        assertNull(WidgetStates.of(playing, dynamicAccent = true, coverAccent = null, coverPath = null).accentArgb)
    }

    @Test
    fun `a stopped service leaves the same track paused`() {
        val state = WidgetStates.of(playing, true, null, "c.jpg")
        val stopped = WidgetStates.stopped(state)

        assertEquals(state.track, stopped.track)
        assertFalse(stopped.isPlaying)
    }

    @ParameterizedTest(name = "{0} of {1} ms is {2}")
    @CsvSource(
        "30000, 120000, 250",
        "0, 120000, 0",
        "120000, 120000, 1000",
        "150000, 120000, 1000",
        "-5, 120000, 0",
        "5000, 0, 0",
    )
    fun `progress is the played part in thousandths`(
        positionMs: Long,
        durationMs: Long,
        expected: Int,
    ) {
        assertEquals(expected, WidgetState(positionMs = positionMs, durationMs = durationMs).progress)
    }

    @ParameterizedTest(name = "{0} dp is {1}")
    @CsvSource("0, COMPACT", "40, COMPACT", "99, COMPACT", "100, LARGE", "219, LARGE", "220, TALL", "420, TALL")
    fun `the layout follows the height`(
        heightDp: Int,
        expected: WidgetLayout,
    ) {
        assertEquals(expected, WidgetLayouts.forHeight(heightDp))
    }
}
