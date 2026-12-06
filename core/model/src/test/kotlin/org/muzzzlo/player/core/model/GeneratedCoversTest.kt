package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class GeneratedCoversTest {
    private fun artist(
        id: Long,
        photo: String? = "/photos/$id.jpg",
    ) = ArtistRef(id, "Artist $id", photo)

    private fun track(
        vararg artists: ArtistRef,
        album: Long? = null,
    ) = CoverCandidate(artists.toList(), album)

    private fun choose(
        tracks: List<CoverCandidate>,
        albumsWithCover: Set<Long> = emptySet(),
        kind: GeneratedKind = GeneratedKind.ON_REPEAT,
    ) = GeneratedCovers.choose(kind, tracks, albumsWithCover)

    @Test
    fun `the artist with a photo and the most tracks wins`() {
        val tracks = listOf(track(artist(1)), track(artist(2)), track(artist(2)), track(artist(3), album = 7))

        assertEquals(GeneratedCover.Artist(2, "/photos/2.jpg"), choose(tracks, setOf(7)))
    }

    @Test
    fun `an artist without a photo is skipped even with the most tracks`() {
        val tracks = listOf(track(artist(1, null)), track(artist(1, null)), track(artist(2)))

        assertEquals(GeneratedCover.Artist(2, "/photos/2.jpg"), choose(tracks))
    }

    @Test
    fun `a blank photo path counts as no photo`() {
        assertEquals(GeneratedCover.Gradient, choose(listOf(track(artist(1, "")))))
    }

    @Test
    fun `a tie goes to the artist who comes first in the set`() {
        val tracks = listOf(track(artist(5)), track(artist(4)), track(artist(4)), track(artist(5)))

        assertEquals(GeneratedCover.Artist(5, "/photos/5.jpg"), choose(tracks))
    }

    @Test
    fun `each artist of a track counts once and every artist counts`() {
        val tracks = listOf(track(artist(1), artist(2), artist(1)), track(artist(2)))

        assertEquals(GeneratedCover.Artist(2, "/photos/2.jpg"), choose(tracks))
    }

    @Test
    fun `without photos the album with a cover and the most tracks wins`() {
        val tracks =
            listOf(
                track(artist(1, null), album = 10),
                track(artist(2, null), album = 20),
                track(artist(3, null), album = 20),
                track(artist(4, null), album = 30),
                track(artist(5, null), album = 30),
                track(artist(6, null), album = 30),
            )

        assertEquals(GeneratedCover.Album(20), choose(tracks, albumsWithCover = setOf(10, 20)))
    }

    @Test
    fun `a tie between albums goes to the one that comes first in the set`() {
        val tracks = listOf(track(album = 8), track(album = 9), track(album = 9), track(album = 8))

        assertEquals(GeneratedCover.Album(8), choose(tracks, setOf(8, 9)))
    }

    @Test
    fun `without photos and covers the gradient stays`() {
        val tracks = listOf(track(artist(1, null), album = 10), track(album = null))

        assertEquals(GeneratedCover.Gradient, choose(tracks, albumsWithCover = emptySet()))
    }

    @Test
    fun `an empty set has the gradient`() {
        assertEquals(GeneratedCover.Gradient, choose(emptyList()))
    }

    @Test
    fun `seasonal and yearly sets keep the gradient`() {
        val tracks = listOf(track(artist(1), album = 10))

        assertEquals(GeneratedCover.Gradient, choose(tracks, setOf(10), GeneratedKind.MOST_PLAYED_SEASON))
        assertEquals(GeneratedCover.Gradient, choose(tracks, setOf(10), GeneratedKind.MOST_PLAYED_YEAR))
    }

    @Test
    fun `every daily kind takes a photo`() {
        val tracks = listOf(track(artist(1)))

        GeneratedKind.daily.forEach {
            assertEquals(GeneratedCover.Artist(1, "/photos/1.jpg"), choose(tracks, kind = it))
        }
    }
}
