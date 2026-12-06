package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TrackSelectionTest {
    private val selector = TrackSelector()

    private fun track(id: Long) = Track(id, "content://$id", "T$id", emptyList(), null, null, 1_000, null)

    @Test
    fun `a tap does nothing until a long press starts picking`() {
        assertFalse(selector.onTap(1))
        assertFalse(selector.selection.value.active)

        selector.onLongPress(1)

        assertEquals(setOf(1L), selector.selection.value.ids)
    }

    @Test
    fun `while picking a tap picks and drops, dropping the last one ends picking`() {
        selector.onLongPress(1)
        assertTrue(selector.onTap(2))
        assertEquals(setOf(1L, 2L), selector.selection.value.ids)

        selector.onTap(1)
        selector.onTap(2)

        assertFalse(selector.selection.value.active)
    }

    @Test
    fun `a long press while picking toggles the row too`() {
        selector.onLongPress(1)
        selector.onLongPress(2)
        selector.onLongPress(1)

        assertEquals(setOf(2L), selector.selection.value.ids)
    }

    @Test
    fun `select all takes the whole list and clear ends picking`() {
        selector.onLongPress(1)
        selector.selectAll(listOf(1, 2, 3))
        assertEquals(3, selector.selection.value.count)

        selector.clear()

        assertFalse(selector.selection.value.active)
    }

    @Test
    fun `tracks gone from the list are dropped, picking ends when none is left`() {
        selector.selectAll(listOf(1, 2, 3))

        selector.retain(listOf(2, 3, 4))
        assertEquals(setOf(2L, 3L), selector.selection.value.ids)

        selector.retain(listOf(9))
        assertFalse(selector.selection.value.active)
    }

    @Test
    fun `picked tracks come in the order of the list, a track twice in a playlist once`() {
        val selection = TrackSelection(setOf(3, 1))

        assertEquals(listOf(1L, 3L), selection.pickedFrom(listOf(track(1), track(2), track(3), track(1))).map { it.id })
    }
}
