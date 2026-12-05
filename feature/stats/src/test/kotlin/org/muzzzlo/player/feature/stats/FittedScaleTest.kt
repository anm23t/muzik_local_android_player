package org.muzzzlo.player.feature.stats

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FittedScaleTest {
    @Test
    fun `a line that fits keeps its size`() {
        assertEquals(1f, fittedScale(textWidth = 300, room = 300))
        assertEquals(1f, fittedScale(textWidth = 100, room = 300))
    }

    @Test
    fun `a longer line shrinks to the room`() {
        assertEquals(0.5f, fittedScale(textWidth = 600, room = 300))
    }

    @Test
    fun `nothing to measure or no room keeps the size`() {
        assertEquals(1f, fittedScale(textWidth = 0, room = 300))
        assertEquals(1f, fittedScale(textWidth = 600, room = 0))
    }
}
