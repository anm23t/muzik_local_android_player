package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MusicBrainzReleaseJsonTest {
    private fun sample(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/musicbrainz/$name")).bufferedReader().use { it.readText() }

    @Test
    fun `a real release gives its tracks in order`() {
        val release = checkNotNull(MusicBrainzReleaseJson.release(sample("release.json")))

        assertEquals("2426dd36-24a6-4de7-a5d8-7574feeb5a83", release.id)
        assertEquals("25 Years (Volume 2)", release.title)
        assertEquals(listOf("Kevin MacLeod"), release.artists)
        assertEquals(2024, release.year)
        val medium = release.media.single()
        assertEquals(1, medium.position)
        assertEquals(25, medium.tracks.size)
        assertEquals(MbTrack(1, "Aces High", listOf("Kevin MacLeod"), 193_027), medium.tracks.first())
        assertEquals((1..25).toList(), medium.tracks.map { it.position })
    }

    @Test
    fun `the search gives year, country, formats and counts`() {
        val releases = checkNotNull(MusicBrainzReleaseJson.releases(sample("release-search.json")))

        assertEquals(3, releases.size)
        assertEquals(
            MbReleaseSummary(
                id = "00000000-0000-4000-8000-0000000000b1",
                title = "Harbour Lights",
                artists = listOf("Ada Example"),
                year = 2020,
                country = "GB",
                formats = listOf("CD"),
                trackCount = 24,
                mediumCount = 2,
                score = 100,
            ),
            releases.first(),
        )
        assertEquals(listOf("Digital Media"), releases[1].formats)
        assertNull(releases[2].country)
        assertNull(releases[2].trackCount)
        assertEquals(0, releases[2].mediumCount)
    }

    @Test
    fun `text that is not an answer gives null`() {
        assertNull(MusicBrainzReleaseJson.releases("""{"error":"busy"}"""))
        assertNull(MusicBrainzReleaseJson.release("nope"))
    }
}
