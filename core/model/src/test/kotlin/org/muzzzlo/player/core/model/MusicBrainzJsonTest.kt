package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MusicBrainzJsonTest {
    private fun sample(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/musicbrainz/$name")).bufferedReader().use { it.readText() }

    private val real by lazy { checkNotNull(MusicBrainzJson.recordings(sample("recording-search.json"))) }
    private val guests by lazy { checkNotNull(MusicBrainzJson.recordings(sample("recording-search-guests.json"))) }

    @Test
    fun `a real answer gives its recordings and the place on the release`() {
        val first = real.first()

        assertEquals(2, real.size)
        assertEquals("Monkeys Spinning Monkeys", first.title)
        assertEquals(listOf("Kevin MacLeod"), first.artists)
        assertEquals(125_016L, first.lengthMs)
        assertEquals(2024, first.firstReleaseYear)
        val release = first.releases.single()
        assertEquals("25 Years (Volume 2)", release.title)
        assertEquals(listOf("Kevin MacLeod"), release.albumArtists)
        assertEquals(2024, release.year)
        assertEquals(19, release.trackNumber)
        assertEquals(25, release.trackTotal)
        assertEquals(1, release.discNumber)
        assertNull(release.discTotal)
    }

    @Test
    fun `artists are the credits one by one without join phrases`() {
        assertEquals(listOf("Ada Example", "Tyler, The Tester", "Credited Without Name"), guests.first().artists)
    }

    @Test
    fun `genres are the three tags with the most votes, capitalised`() {
        assertEquals(listOf("Hip Hop", "Electronic", "Lo-fi"), guests.first().genres)
    }

    @Test
    fun `a second disc, a year alone and a total of discs are read`() {
        val release = guests.first().releases.first()

        assertEquals(2020, release.year)
        assertEquals(2, release.discNumber)
        assertEquals(2, release.discTotal)
        assertEquals(7, release.trackNumber)
        assertEquals(12, release.trackTotal)
    }

    @Test
    fun `a track number that is not a number and a release without artists are empty`() {
        val release = guests.first().releases[1]

        assertNull(release.trackNumber)
        assertTrue(release.albumArtists.isEmpty())
        assertNull(release.year)
    }

    @Test
    fun `a recording without length or releases is kept`() {
        val demo = guests.last()

        assertNull(demo.lengthMs)
        assertTrue(demo.releases.isEmpty())
    }

    @Test
    fun `text that is not an answer gives null`() {
        assertNull(MusicBrainzJson.recordings("not json"))
        assertNull(MusicBrainzJson.recordings("""{"error":"x"}"""))
    }
}
