package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/** The lyrics in these tests are made up for them. */
class LyricVoicesTest {
    private fun synced(text: String) = (LrcParser.parse(text) as Lyrics.Synced).lines

    @ParameterizedTest(name = "\"{0}\" -> voice {1}, text \"{2}\"")
    @CsvSource(
        delimiter = '|',
        value = [
            "[00:08.00] v1:Morning light|1|Morning light",
            "[00:08.00]v2:Morning light|2|Morning light",
            "[00:08.00] v1: Morning light|1|Morning light",
            "[00:08.00] V2:Morning light|2|Morning light",
            "[00:08.00] v10:Morning light|10|Morning light",
            "[00:08.00] v1000:Everyone now|1000|Everyone now",
            "[00:08.00] Morning v1:light|null|Morning v1:light",
            "[00:08.00] v:Morning light|null|v:Morning light",
            "[00:08.00] v0:Morning light|null|v0:Morning light",
            "[00:08.00] vocal:Morning light|null|vocal:Morning light",
            "[00:08.00] v1:|1|''",
        ],
    )
    fun `a voice label at the start of an LRC line gives the voice and leaves the text`(
        row: String,
        voice: String,
        text: String,
    ) {
        val line = synced(row).single()

        assertEquals(voice.toIntOrNull(), line.voice)
        assertEquals(text, line.text)
    }

    @Test
    fun `lines with and without labels mix, a line in brackets is a line of its voice`() {
        val lines = synced("[00:01.00] v1:First\n[00:02.00]No label\n[00:03.00] v2:(Echo back)")

        assertEquals(listOf(1, null, 2), lines.map { it.voice })
        assertEquals("(Echo back)", lines[2].text)
        assertEquals(null, lines[2].background)
    }

    @Test
    fun `several time tags share the voice of the line`() {
        val lines = synced("[00:01.00][00:30.00] v2:Chorus")

        assertEquals(listOf(2, 2), lines.map { it.voice })
    }

    @Test
    fun `the voice label comes before the word times of the extended format`() {
        val line = synced("[00:12.00] v2:<00:12.00>Hello <00:12.50>there").single()

        assertEquals(2, line.voice)
        assertEquals("Hello there", line.text)
    }

    private fun sides(vararg voices: Int?) = lyricSides(voices.map { LyricLine(0, "x", voice = it) })

    @Test
    fun `lyrics without voices stand at the start as always`() {
        assertEquals(List(3) { LyricSide.START }, sides(null, null, null))
    }

    @Test
    fun `first voice at the start, second at the end, together and unvoiced in the middle`() {
        assertEquals(
            listOf(LyricSide.START, LyricSide.END, LyricSide.CENTER, LyricSide.CENTER, LyricSide.START),
            sides(1, 2, LyricVoices.TOGETHER, null, 1),
        )
    }

    @Test
    fun `further voices alternate and the order is by number, not by appearance`() {
        assertEquals(
            listOf(LyricSide.START, LyricSide.END, LyricSide.START, LyricSide.END),
            sides(4, 3, 1, 2).let { listOf(it[2], it[3], it[1], it[0]) },
        )
    }

    @Test
    fun `a single voice stands at the start`() {
        assertEquals(listOf(LyricSide.START, LyricSide.CENTER), sides(2, null))
    }
}
