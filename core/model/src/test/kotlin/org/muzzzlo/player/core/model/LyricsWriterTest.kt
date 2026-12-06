package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/** The lyrics in these tests are made up for them. */
class LyricsWriterTest {
    private fun lrc(text: String) = LrcParser.parse(text) as Lyrics.Synced

    private fun ttml(text: String) = TtmlParser.parse(text) as Lyrics.Synced

    @ParameterizedTest(name = "{0} ms is [{1}]")
    @CsvSource("0, 00:00.00", "1234, 00:01.23", "1235, 00:01.24", "61500, 01:01.50", "6000000, 100:00.00")
    fun `LRC times have hundredths`(
        ms: Long,
        expected: String,
    ) {
        assertEquals(expected, LyricsWriter.lrcTime(ms))
    }

    @Test
    fun `TTML times are clock times`() {
        assertEquals("00:01:02.345", LyricsWriter.ttmlTime(62_345))
        assertEquals("01:00:00.000", LyricsWriter.ttmlTime(3_600_000))
    }

    @Test
    fun `the owner's voice format and the service tags come back as they were`() {
        val source = "[ar:Somebody]\n[ti:Some song]\n[00:08.00] v1:Morning light\n[00:12.50] v2:Evening rain\n"

        assertEquals(source, LyricsWriter.write(lrc(source)))
    }

    @Test
    fun `a space after the voice colon and lines without a space after the time stay so`() {
        val spaced = "[00:01.00]v1: First\n[00:02.00]Second\n"

        assertEquals(spaced, LyricsWriter.write(lrc(spaced)))
    }

    @Test
    fun `the offset goes into the times and its tag is dropped`() {
        val written = LyricsWriter.write(lrc("[offset:+500]\n[00:02.00]Line\n"))

        assertEquals("[00:01.50]Line\n", written)
    }

    @Test
    fun `word times survive a round trip through LRC`() {
        val source = lrc("[00:12.00] v2:<00:12.00>Hello <00:12.50>there<00:13.10>\n[00:14.00]Next")

        val again = lrc(LyricsWriter.write(source))

        assertEquals(source.lines, again.lines)
    }

    @Test
    fun `lyrics without a source write voices in the owner's format`() {
        val lyrics = Lyrics.Synced(listOf(LyricLine(8_000, "Morning", voice = 1), LyricLine(9_000, "Plain")))

        assertEquals("[00:08.00] v1:Morning\n[00:09.00] Plain\n", LyricsWriter.lrc(lyrics))
    }

    private val ttmlSource =
        """<?xml version="1.0" encoding="UTF-8"?>
        |<tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" xml:lang="en" custom="kept">
        |<head><metadata><ttm:agent type="person" xml:id="v1"/></metadata><styling/></head>
        |<body><div begin="0s">
        |<p begin="2s" end="4s" ttm:agent="v2" note="b">Second <span ttm:role="x-bg">(echo)</span></p>
        |<p begin="1s" dur="1s" ttm:agent="v1" note="a"><span begin="1s" end="1.4s">Walk</span> <span begin="1.4s" end="2s">on</span><span ttm:role="x-bg"><span begin="1.5s" end="2s">(yeah)</span></span></p>
        |</div></body></tt>
        """.trimMargin()

    @Test
    fun `a TTML round trip keeps voices, backing vocals, word times and the lines`() {
        val source = ttml(ttmlSource)

        val again = ttml(LyricsWriter.write(source))

        assertEquals(source.lines, again.lines)
    }

    @Test
    fun `new times go into the source document and its other parts stay`() {
        val source = ttml(ttmlSource)
        val moved = SyncDraft.of(source).select(0).shiftSelected(500).toLyrics(source)

        val written = LyricsWriter.write(moved)
        val again = ttml(written)

        assertEquals(listOf(1_500L, 2_000L), again.lines.map { it.timeMs })
        assertEquals(listOf(1_900L, 2_500L), again.lines.first().words.map { it.endMs })
        assertEquals(listOf(2_000L), again.lines.first().background?.words?.map { it.startMs })
        assertTrue("custom=\"kept\"" in written)
        assertTrue("note=\"a\"" in written && "note=\"b\"" in written)
        assertTrue("<styling" in written)
        assertTrue("dur=" !in written)
    }

    @Test
    fun `TTML without a source is a new document that reads back the same`() {
        val lyrics =
            Lyrics.Synced(
                listOf(
                    LyricLine(
                        1_000,
                        "Rock & roll",
                        endMs = 2_000,
                        voice = 1,
                        words =
                            listOf(
                                LyricWord("Rock ", 1_000, 1_300),
                                LyricWord("& ", 1_300, 1_500),
                                LyricWord("roll", 1_500, 2_000),
                            ),
                        background = LyricBackground("(ooh)"),
                    ),
                    LyricLine(3_000, "Everyone", endMs = 4_000, voice = LyricVoices.TOGETHER),
                ),
                format = LyricsFormat.TTML,
            )

        assertEquals(lyrics.lines, ttml(LyricsWriter.write(lyrics)).lines)
    }

    @Test
    fun `plain lyrics synchronised for a ttml file become a new document`() {
        val draft = SyncDraft.of(Lyrics.Plain("One\nTwo")).mark(1_000).mark(2_000)

        val written = LyricsWriter.write(draft.toLyrics(Lyrics.Plain("One\nTwo")), LyricsFormat.TTML)

        assertEquals(listOf("One", "Two"), ttml(written).lines.map { it.text })
    }
}
