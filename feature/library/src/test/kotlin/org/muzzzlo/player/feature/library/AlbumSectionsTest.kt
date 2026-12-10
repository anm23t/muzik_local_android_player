package org.muzzzlo.player.feature.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.Album

class AlbumSectionsTest {
    private fun album(
        id: Long,
        tracks: Int,
    ) = Album(id, "Album $id", listOf("A"), null, tracks)

    private fun idsOf(albums: List<Album>) = albums.map { it.id }

    @Test
    fun `three tracks make a single, four an album`() {
        val sections = listOf(album(1, 3), album(2, 4), album(3, 1), album(4, 12)).sections()

        assertEquals(listOf(2L, 4L), idsOf(sections.albums))
        assertEquals(listOf(1L, 3L), idsOf(sections.singles))
    }

    @Test
    fun `each section keeps the order of the list`() {
        val sections = listOf(album(4, 12), album(3, 1), album(2, 4), album(1, 3)).sections()

        assertEquals(listOf(4L, 2L), idsOf(sections.albums))
        assertEquals(listOf(3L, 1L), idsOf(sections.singles))
    }

    @Test
    fun `no albums, no sections`() {
        assertEquals(AlbumSections(emptyList(), emptyList()), emptyList<Album>().sections())
    }
}
