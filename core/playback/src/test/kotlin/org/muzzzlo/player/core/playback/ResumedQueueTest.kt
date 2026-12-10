package org.muzzzlo.player.core.playback

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.RepeatMode
import org.muzzzlo.player.core.model.Track

class ResumedQueueTest {
    private fun track(id: Long) = Track(id, "content://$id", "T$id", listOf("A"), null, null, 1000, null)

    private fun saved(
        index: Int = 1,
        shuffle: Boolean = false,
        original: List<Long>? = null,
    ) = SavedPlayback(listOf(1L, 2L, 3L), index, positionMs = 42_000, shuffle, RepeatMode.ALL, original)

    @Test
    fun `the saved track and position are kept`() {
        val queue = resumedQueue(saved(), listOf(track(1), track(2), track(3)))!!

        assertEquals(1, queue.startIndex)
        assertEquals(42_000, queue.startPositionMs)
        assertEquals(RepeatMode.ALL, queue.repeatMode)
    }

    @Test
    fun `a missing track before the current one moves the index`() {
        val queue = resumedQueue(saved(index = 2), listOf(track(1), track(3)))!!

        assertEquals(1, queue.startIndex)
        assertEquals(42_000, queue.startPositionMs)
    }

    @Test
    fun `a gone current track starts the queue from its beginning`() {
        val queue = resumedQueue(saved(index = 1), listOf(track(1), track(3)))!!

        assertEquals(0, queue.startIndex)
        assertEquals(0, queue.startPositionMs)
    }

    @Test
    fun `nothing is resumed when no track is left`() {
        assertNull(resumedQueue(saved(), emptyList()))
    }

    @Test
    fun `the order before shuffle is kept only with shuffle on`() {
        val tracks = listOf(track(1), track(2), track(3))

        assertEquals(
            listOf(3L, 1L, 2L),
            resumedQueue(saved(shuffle = true, original = listOf(3, 1, 2)), tracks)!!.originalIds,
        )
        assertNull(resumedQueue(saved(shuffle = false, original = listOf(3, 1, 2)), tracks)!!.originalIds)
    }
}
