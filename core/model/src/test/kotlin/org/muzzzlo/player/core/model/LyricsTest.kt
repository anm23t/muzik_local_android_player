package org.muzzzlo.player.core.model

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LyricsTest {
    private fun synced(text: String) = LrcParser.parse(text) as Lyrics.Synced

    private fun lines(vararg pairs: Pair<Long, String>) = pairs.map { LyricLine(it.first, it.second) }

    @Test
    fun `time tags of every precision`() {
        val cases =
            listOf(
                "[00:12]A" to 12_000L,
                "[00:12.5]A" to 12_500L,
                "[00:12.05]A" to 12_050L,
                "[00:12.005]A" to 12_005L,
                "[01:02.30]A" to 62_300L,
                "[00:12:30]A" to 12_300L,
                "[105:00.00]A" to 6_300_000L,
            )
        for ((text, time) in cases) assertEquals(lines(time to "A"), synced(text).lines, text)
    }

    @Test
    fun `several tags on a line give a line each, in time order`() {
        val lyrics = synced("[00:30.00]Verse\n[00:10.00][00:50.00]Chorus")
        assertEquals(lines(10_000L to "Chorus", 30_000L to "Verse", 50_000L to "Chorus"), lyrics.lines)
    }

    @Test
    fun `service tags are left out`() {
        val text = "[ar:Artist]\n[ti:Title]\n[al:Album]\n[by:Someone]\n[length:03:20]\n[re:Editor]\n[00:01.00]Line"
        assertEquals(lines(1_000L to "Line"), synced(text).lines)
    }

    @Test
    fun `a positive offset shows the lines earlier, a negative one later`() {
        assertEquals(lines(500L to "A", 9_500L to "B"), synced("[offset:+500]\n[00:01.00]A\n[00:10.00]B").lines)
        assertEquals(lines(1_250L to "A"), synced("[offset:-250]\n[00:01.00]A").lines)
        assertEquals(lines(0L to "A"), synced("[OFFSET: 3000]\n[00:01.00]A").lines)
    }

    @Test
    fun `an empty timed line is a pause, an empty untimed line is skipped`() {
        assertEquals(lines(1_000L to "A", 5_000L to "", 9_000L to "B"), synced("[00:01]A\n\n[00:05]\n[00:09]B").lines)
    }

    @Test
    fun `broken tags and untimed text in synced lyrics are left out`() {
        val text = "[00:01.00]Good\n[0a:12]Broken\n[00:61]Bad seconds\nNo tag\n[00:02.00]Also good"
        assertEquals(lines(1_000L to "Good", 2_000L to "Also good"), synced(text).lines)
    }

    @Test
    fun `word times of the extended format leave the text clean`() {
        assertEquals(listOf("Hello world"), synced("[00:01.00]<00:01.00>Hello <00:01.50>world").lines.map { it.text })
    }

    @Test
    fun `text without time tags is plain, brackets and all`() {
        assertEquals(Lyrics.Plain("[Chorus]\nLa la"), LrcParser.parse("[Chorus]\r\nLa la\r\n"))
        assertEquals(Lyrics.Plain("Just text"), LrcParser.parse("  Just text  "))
    }

    @Test
    fun `blank text has no lyrics`() {
        assertNull(LrcParser.parse(""))
        assertNull(LrcParser.parse(" \n\t\n"))
        assertNull(LrcParser.parse("﻿"))
    }

    @Test
    fun `the current line is the last one started`() {
        val lyrics = Lyrics.Synced(lines(1_000L to "A", 5_000L to "B", 5_000L to "B2", 9_000L to "C"))
        val cases =
            listOf(
                0L to -1,
                999L to -1,
                1_000L to 0,
                4_999L to 0,
                5_000L to 2,
                8_000L to 2,
                9_000L to 3,
                100_000L to 3,
            )
        for ((position, index) in cases) assertEquals(index, lyrics.lineAt(position), "at $position")
    }

    @Test
    fun `ttml in the tag is the most detailed, so no file is read`() =
        runBlocking {
            var fileRead = false
            val chosen =
                chooseLyrics(TTML_ONE_LINE) {
                    fileRead = true
                    "[00:01]File"
                }
            assertEquals(LyricsSource.TAG, chosen?.source)
            assertFalse(fileRead)
        }

    @Test
    fun `a ttml file beats lrc in the tag (tester's track)`() =
        runBlocking {
            val chosen =
                chooseLyrics("[00:01]From the tag") { type -> if (type == LyricsFileType.TTML) TTML_ONE_LINE else null }

            assertEquals(LyricsSource.FILE, chosen?.source)
            assertEquals(LyricsFileType.TTML, chosen?.file)
            assertEquals(LyricsFormat.TTML, (chosen?.lyrics as Lyrics.Synced).format)
        }

    @Test
    fun `the most detailed lyrics win, equal detail keeps the tag`() =
        runBlocking {
            val plain = "Just words"
            val lines = "[00:01]Line"
            val words = "[00:01]<00:01.00>Word <00:01.50>by <00:02.00>word"
            // tag, .ttml file, .lrc file -> where the chosen lyrics come from.
            val cases =
                listOf(
                    Triple(plain, null, lines) to (LyricsSource.FILE to LyricsFileType.LRC),
                    Triple(lines, null, words) to (LyricsSource.FILE to LyricsFileType.LRC),
                    Triple(words, null, lines) to (LyricsSource.TAG to null),
                    Triple(lines, null, lines) to (LyricsSource.TAG to null),
                    Triple(plain, null, plain) to (LyricsSource.TAG to null),
                    Triple(words, TTML_ONE_LINE, words) to (LyricsSource.FILE to LyricsFileType.TTML),
                    Triple(null, TTML_ONE_LINE, words) to (LyricsSource.FILE to LyricsFileType.TTML),
                    Triple(plain, null, null) to (LyricsSource.TAG to null),
                )
            for ((texts, expected) in cases) {
                val (tag, ttml, lrc) = texts
                val chosen =
                    chooseLyrics(tag) { type -> if (type == LyricsFileType.TTML) ttml else lrc }
                assertEquals(expected, chosen?.source to chosen?.file, "tag=$tag ttml=${ttml != null} lrc=$lrc")
            }
        }

    @Test
    fun `detail grows from plain text to ttml`() {
        assertEquals(LyricsDetail.PLAIN, Lyrics.Plain("a").detail())
        assertEquals(LyricsDetail.LRC_LINES, Lyrics.Synced(lines(1_000L to "a")).detail())
        val withWords = LyricLine(1_000, "a ", words = listOf(LyricWord("a ", 1_000, 1_500)))
        assertEquals(LyricsDetail.LRC_WORDS, Lyrics.Synced(listOf(withWords)).detail())
        val backingWords =
            LyricLine(1_000, "a", background = LyricBackground("b", listOf(LyricWord("b", 1_000, 1_200))))
        assertEquals(LyricsDetail.LRC_WORDS, Lyrics.Synced(listOf(backingWords)).detail())
        assertEquals(LyricsDetail.TTML, Lyrics.Synced(lines(1_000L to "a"), LyricsFormat.TTML).detail())
    }

    @Test
    fun `an empty tag falls back to the file, nothing gives none`() =
        runBlocking {
            val fromFile = chooseLyrics("  ") { type -> if (type == LyricsFileType.LRC) "[00:01]File" else null }
            assertEquals(LyricsSource.FILE, fromFile?.source)
            assertEquals(LyricsFileType.LRC, fromFile?.file)
            assertEquals(lines(1_000L to "File"), (fromFile?.lyrics as Lyrics.Synced).lines)
            assertNull(chooseLyrics(null) { null })
            assertNull(chooseLyrics(null) { "" })
        }

    @Test
    fun `the ttml file comes before the lrc file, which is then not read`() =
        runBlocking {
            val read = mutableListOf<LyricsFileType>()
            val chosen =
                chooseLyrics(null) { type ->
                    read += type
                    if (type == LyricsFileType.TTML) TTML_ONE_LINE else "[00:01]From LRC"
                }

            assertEquals(LyricsFileType.TTML, chosen?.file)
            assertEquals(LyricsFormat.TTML, (chosen?.lyrics as Lyrics.Synced).format)
            assertEquals(listOf(LyricsFileType.TTML), read)
        }

    @Test
    fun `a broken ttml file falls back to the lrc file`() =
        runBlocking {
            val chosen = chooseLyrics(null) { type -> if (type == LyricsFileType.TTML) "<tt><p>" else "[00:01]LRC" }

            assertEquals(LyricsFileType.LRC, chosen?.file)
        }

    @Test
    fun `ttml in the tag is recognised by its content`() =
        runBlocking {
            val chosen = chooseLyrics(TTML_ONE_LINE) { error("not read") }

            assertEquals(LyricsSource.TAG, chosen?.source)
            assertEquals(listOf(LyricLine(1_000, "Hello", endMs = 2_000)), (chosen?.lyrics as Lyrics.Synced).lines)
        }

    private companion object {
        const val TTML_ONE_LINE =
            """<tt xmlns="http://www.w3.org/ns/ttml"><body><div><p begin="1s" end="2s">Hello</p></div></body></tt>"""
    }

    @Test
    fun `auto scroll waits after the user scrolled`() {
        assertTrue(LyricsScroll.autoScrollAllowed(userScrolling = false, lastUserScrollEndMs = null, nowMs = 10))
        assertFalse(LyricsScroll.autoScrollAllowed(userScrolling = true, lastUserScrollEndMs = null, nowMs = 10))
        assertFalse(LyricsScroll.autoScrollAllowed(userScrolling = false, lastUserScrollEndMs = 1_000, nowMs = 4_999))
        assertTrue(LyricsScroll.autoScrollAllowed(userScrolling = false, lastUserScrollEndMs = 1_000, nowMs = 5_000))
    }
}
