package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LrclibTest {
    private fun sample(name: String): String = checkNotNull(javaClass.getResource("/lrclib/$name")).readText()

    private fun track(
        duration: Long? = 200_000,
        instrumental: Boolean = false,
        plain: String? = null,
        synced: String? = null,
    ) = LrclibTrack(duration, instrumental, plain, synced)

    @Test
    fun `a track is read with its length and both texts`() {
        val track = checkNotNull(LrclibJson.track(sample("get.json")))

        assertEquals(201_400L, track.durationMs)
        assertEquals("First invented line\nSecond invented line", track.plain)
        assertEquals("[00:12.00] First invented line\n[00:17.50] Second invented line", track.synced)
        assertEquals(false, track.instrumental)
    }

    @Test
    fun `a list is read in its order and odd answers are not`() {
        assertEquals(4, LrclibJson.tracks(sample("search.json"))?.size)
        assertEquals(emptyList<LrclibTrack>(), LrclibJson.tracks("[]"))
        assertNull(LrclibJson.tracks("<html>"))
        assertNull(LrclibJson.tracks("""{"message":"x"}"""))
        assertNull(LrclibJson.track("[]"))
        assertNull(LrclibJson.track("not json"))
    }

    @Test
    fun `synchronised lyrics win over plain ones`() {
        val found = LyricsChoice.found(track(plain = "words", synced = "[00:01.00] words"))

        assertEquals(FoundLyrics.Text("[00:01.00] words", synced = true), found)
    }

    @Test
    fun `plain lyrics, instrumental and nothing`() {
        assertEquals(
            FoundLyrics.Text("words", synced = false),
            LyricsChoice.found(track(plain = "words", synced = " ")),
        )
        assertEquals(FoundLyrics.Instrumental, LyricsChoice.found(track(instrumental = true)))
        assertNull(LyricsChoice.found(track(plain = "", synced = null)))
    }

    @Test
    fun `the search takes synchronised lyrics of the same length`() {
        val tracks = checkNotNull(LrclibJson.tracks(sample("search.json")))

        assertEquals(FoundLyrics.Text("[00:02.00] Timed words", synced = true), LyricsChoice.best(tracks, 201_000))
    }

    @Test
    fun `a length further than three seconds off is not taken`() {
        val synced = track(duration = 204_001, synced = "[00:01.00] far")
        val plain = track(duration = 197_000, plain = "near")

        assertEquals(FoundLyrics.Text("near", synced = false), LyricsChoice.best(listOf(synced, plain), 200_000))
        assertNull(LyricsChoice.best(listOf(synced), 200_000))
        assertNull(LyricsChoice.best(listOf(track(duration = null, plain = "x")), 200_000))
    }

    @Test
    fun `of equal kinds the closest length is taken, and text before instrumental`() {
        val further = track(duration = 202_000, plain = "further")
        val closer = track(duration = 200_500, plain = "closer")
        val instrumental = track(duration = 200_000, instrumental = true)

        assertEquals(
            FoundLyrics.Text("closer", synced = false),
            LyricsChoice.best(listOf(instrumental, further, closer), 200_000),
        )
        assertEquals(FoundLyrics.Instrumental, LyricsChoice.best(listOf(instrumental), 200_000))
    }

    @Test
    fun `without the length of the file any length is taken`() {
        val any = track(duration = 500_000, plain = "words")

        assertEquals(FoundLyrics.Text("words", synced = false), LyricsChoice.best(listOf(any), 0))
    }
}
