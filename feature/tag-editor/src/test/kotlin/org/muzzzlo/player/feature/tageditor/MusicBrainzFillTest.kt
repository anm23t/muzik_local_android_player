package org.muzzzlo.player.feature.tageditor

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.CoverEdit
import org.muzzzlo.player.core.model.MbCandidate
import org.muzzzlo.player.core.model.MbRecording
import org.muzzzlo.player.core.model.MbReleaseRef

class MusicBrainzFillTest {
    private val draft =
        TagDraft(
            title = "old",
            artists = listOf("Old"),
            album = "Old album",
            albumArtists = listOf("Old"),
            trackNumber = "1",
            trackTotal = "9",
            discNumber = "1",
            discTotal = "1",
            year = "1999",
            genres = listOf("Rock"),
            lyrics = "la la",
            cover = CoverEdit.Remove,
        )
    private val recording =
        MbRecording("r", "New", listOf("Ada", "Tyler, The Tester"), 1000, 100, listOf("Hip Hop"), emptyList(), 2019)
    private val release = MbReleaseRef("rel", "New album", listOf("Ada"), 2020, 3, 12, 2, 2)

    @Test
    fun `every field MusicBrainz knows is taken`() {
        val filled = draft.filledFrom(MbCandidate(recording, release))

        assertEquals(
            draft.copy(
                title = "New",
                artists = listOf("Ada", "Tyler, The Tester"),
                album = "New album",
                albumArtists = listOf("Ada"),
                trackNumber = "3",
                trackTotal = "12",
                discNumber = "2",
                discTotal = "2",
                year = "2020",
                genres = listOf("Hip Hop"),
            ),
            filled,
        )
    }

    @Test
    fun `the lyrics and the cover are never touched`() {
        val filled = draft.filledFrom(MbCandidate(recording, release))

        assertEquals("la la", filled.lyrics)
        assertEquals(CoverEdit.Remove, filled.cover)
    }

    @Test
    fun `a field MusicBrainz says nothing about keeps the draft`() {
        val bare = MbReleaseRef("rel", "", emptyList(), null, null, null, null, null)
        val filled = draft.filledFrom(MbCandidate(recording.copy(genres = emptyList(), firstReleaseYear = null), bare))

        assertEquals("Old album", filled.album)
        assertEquals(listOf("Old"), filled.albumArtists)
        assertEquals("1999", filled.year)
        assertEquals("1", filled.trackNumber)
        assertEquals("1", filled.discTotal)
        assertEquals(listOf("Rock"), filled.genres)
    }

    @Test
    fun `a recording without a release keeps the album and takes the first year`() {
        val filled = draft.filledFrom(MbCandidate(recording, null))

        assertEquals("Old album", filled.album)
        assertEquals("2019", filled.year)
        assertEquals("1", filled.trackNumber)
    }
}
