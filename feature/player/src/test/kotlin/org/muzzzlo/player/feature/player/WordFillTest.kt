package org.muzzzlo.player.feature.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.LyricLine
import org.muzzzlo.player.core.model.LyricWord
import org.muzzzlo.player.core.model.Lyrics

class WordFillTest {
    private val words = listOf(LyricWord("Walk ", 0, 100), LyricWord("the ", 100, 200), LyricWord("line", 200, 300))

    @Test
    fun `words start where the words before them end`() {
        assertEquals(listOf(0, 5, 9), wordStarts("Walk the line", words))
    }

    @Test
    fun `words that do not add up to the text are not drawn word by word`() {
        assertNull(wordStarts("Walk the line!", words))
        assertNull(wordStarts("Walk the line", emptyList()))
    }

    @Test
    fun `approximate words are added only while the setting is on`() {
        val lyrics = Lyrics.Synced(listOf(LyricLine(0, "cat dog"), LyricLine(5_000, "next")))

        assertSame(lyrics, highlighted(lyrics, approximate = false, durationMs = 9_000))
        val lit = highlighted(lyrics, approximate = true, durationMs = 9_000) as Lyrics.Synced
        assertEquals(listOf("cat ", "dog"), lit.lines.first().words.map { it.text })
        // One syllable of the last line: at most 500 ms, though the track runs on to 9 s.
        assertEquals(5_500, lit.lines.last().words.single().endMs)
    }

    @Test
    fun `plain lyrics stay as they are`() {
        val plain = Lyrics.Plain("Just text")

        assertSame(plain, highlighted(plain, approximate = true, durationMs = 1_000))
    }
}
