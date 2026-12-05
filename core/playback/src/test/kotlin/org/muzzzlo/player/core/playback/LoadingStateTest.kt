package org.muzzzlo.player.core.playback

import androidx.media3.common.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

internal class LoadingStateTest {
    @ParameterizedTest
    @CsvSource(
        "${Player.STATE_IDLE}, true, false",
        "${Player.STATE_IDLE}, false, false",
        "${Player.STATE_BUFFERING}, true, true",
        "${Player.STATE_BUFFERING}, false, false",
        "${Player.STATE_READY}, true, true",
        "${Player.STATE_READY}, false, false",
        "${Player.STATE_ENDED}, true, false",
        "${Player.STATE_ENDED}, false, false",
    )
    fun `a stopped or ended player never loads`(
        playbackState: Int,
        deckIsLoading: Boolean,
        expected: Boolean,
    ) {
        assertEquals(expected, isLoadingIn(playbackState, deckIsLoading))
    }
}
