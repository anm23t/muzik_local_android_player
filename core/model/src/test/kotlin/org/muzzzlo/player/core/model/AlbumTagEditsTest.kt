package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AlbumTagEditsTest {
    private val tags =
        TrackTags(
            title = "old",
            artists = listOf("Old"),
            album = "Old album",
            year = 1999,
            genres = listOf("Rock"),
            lyrics = "la",
            trackNumber = 9,
        )
    private val track = MbTrack(2, "Two", listOf("Ada", "Tyler, The Tester"), 200_000)
    private val release =
        MbRelease(
            "r",
            "Album",
            listOf("Ada"),
            2020,
            listOf(MbMedium(1, listOf(MbTrack(1, "One", emptyList(), null), track)), MbMedium(2, emptyList())),
        )
    private val pair = AlbumPair(LocalAlbumTrack(1, "old", null, 9, 200_000), 1, track)

    @Test
    fun `a file gets the tags of its track and of the release`() {
        val edit = AlbumTagEdits.editFor(tags, release, pair)

        assertEquals(
            TagEdit.from(tags).copy(
                title = "Two",
                artists = listOf("Ada", "Tyler, The Tester"),
                album = "Album",
                albumArtists = listOf("Ada"),
                year = 2020,
                trackNumber = 2,
                trackTotal = 2,
                discNumber = 1,
                discTotal = 2,
            ),
            edit,
        )
    }

    @Test
    fun `genres and lyrics stay, an unknown year keeps the file's, the cover is passed on`() {
        val picture = EmbeddedPicture(byteArrayOf(1), "image/jpeg", EmbeddedPicture.TYPE_FRONT_COVER)
        val edit = AlbumTagEdits.editFor(tags, release.copy(year = null), pair, CoverEdit.Replace(picture))

        assertEquals(listOf("Rock"), edit.genres)
        assertEquals("la", edit.lyrics)
        assertEquals(1999, edit.year)
        assertEquals(CoverEdit.Replace(picture), edit.cover)
    }

    @Test
    fun `a track without its own credit takes the artists of the release`() {
        val bare = pair.copy(track = MbTrack(1, "One", emptyList(), null))

        assertEquals(listOf("Ada"), AlbumTagEdits.editFor(tags, release, bare).artists)
    }

    @Test
    fun `releases with as many tracks as files come first`() {
        fun summary(
            id: String,
            tracks: Int?,
        ) = MbReleaseSummary(id, "A", emptyList(), null, null, emptyList(), tracks, 1, 100)

        val ranked =
            AlbumTagEdits.ranked(
                listOf(summary("a", 24), summary("b", 12), summary("c", null)),
                fileCount = 12,
            )

        assertEquals(listOf("b", "a", "c"), ranked.map { it.id })
    }

    @Test
    fun `the release query has the album and the artist as phrases`() {
        assertEquals("release:\"Harbour\" AND artist:\"Ada\"", AlbumTagEdits.releaseQuery("Harbour", "Ada"))
        assertEquals("release:\"Harbour\"", AlbumTagEdits.releaseQuery("Harbour", ""))
    }
}
