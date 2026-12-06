package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/** The lyrics in these tests are made up for them. */
class WordHighlightTest {
    private fun synced(text: String) = (LrcParser.parse(text) as Lyrics.Synced).lines

    @Test
    fun `extended LRC gives each word its time and the closing time ends the last word`() {
        val line = synced("[00:12.00]<00:12.00>слово <00:12.50>другое <00:13.10>").single()

        assertEquals("слово другое", line.text)
        assertEquals(listOf(LyricWord("слово ", 12_000, 12_500), LyricWord("другое", 12_500, 13_100)), line.words)
    }

    @Test
    fun `without a closing time the last word ends where the next line starts`() {
        val lines = synced("[00:01.00]<00:01.00>One <00:01.50>two\n[00:04.00]<00:04.00>Three")

        assertEquals(4_000, lines[0].words.last().endMs)
        assertEquals(4_000, lines[1].words.single().endMs)
    }

    @Test
    fun `empty words only end the word before them`() {
        val line = synced("[00:01.00]<00:01.00>Up <00:01.40><00:01.60>down<00:02.00>").single()

        assertEquals(listOf(LyricWord("Up ", 1_000, 1_400), LyricWord("down", 1_600, 2_000)), line.words)
    }

    @Test
    fun `times out of order never give a word a negative length`() {
        val line = synced("[00:01.00]<00:02.00>Late <00:01.50>early<00:03.00>").single()

        assertEquals(listOf(LyricWord("Late ", 2_000, 2_000), LyricWord("early", 1_500, 3_000)), line.words)
    }

    @Test
    fun `lines with and without word times mix, text before the first time starts with the line`() {
        val lines = synced("[00:01.00]Plain line\n[00:03.00]Hey <00:03.50>you<00:04.00>")

        assertEquals(emptyList<LyricWord>(), lines[0].words)
        assertEquals(listOf(LyricWord("Hey ", 3_000, 3_500), LyricWord("you", 3_500, 4_000)), lines[1].words)
    }

    @Test
    fun `the voice label before the words is read and the words follow the offset and repeated tags`() {
        val lines = synced("[offset:+500]\n[00:10.00][00:40.00] v1:<00:10.00>La <00:10.50>la<00:11.00>")

        assertEquals(listOf(1, 1), lines.map { it.voice })
        assertEquals(listOf(9_500L, 10_000L), lines[0].words.map { it.startMs })
        assertEquals(listOf(39_500L, 40_000L), lines[1].words.map { it.startMs })
    }

    @ParameterizedTest(name = "{0} has {1} syllables")
    @CsvSource(
        "солнце, 2",
        "Здравствуйте, 3",
        "моя, 2",
        "ёлка, 2",
        "light, 1",
        "beautiful, 3",
        "rhythm, 1",
        "one, 2",
        "мой, 1",
        "brr, 1",
        "2026, 1",
        "—, 1",
        "Éclair, 2",
    )
    fun `syllables are groups of vowels and a word without vowels is one`(
        word: String,
        expected: Int,
    ) {
        assertEquals(expected, WordHighlight.syllables(word))
    }

    @Test
    fun `the line time is shared by syllables`() {
        val words = WordHighlight.approximateWords("Над рекой туман", 10_000, 13_000)

        // Syllables 1 + 2 + 2 = 5, 3000 ms / 5 = 600 ms each, but at most 500 ms a syllable.
        assertEquals(
            listOf(
                LyricWord("Над ", 10_000, 10_500),
                LyricWord("рекой ", 10_500, 11_500),
                LyricWord("туман", 11_500, 12_500),
            ),
            words,
        )
    }

    @Test
    fun `a short line fills its whole time`() {
        val words = WordHighlight.approximateWords("cat dog", 0, 400)

        assertEquals(listOf(LyricWord("cat ", 0, 200), LyricWord("dog", 200, 400)), words)
    }

    @Test
    fun `a line of one word gets one word`() {
        assertEquals(listOf(LyricWord("Hey", 5_000, 5_500)), WordHighlight.approximateWords("Hey", 5_000, 9_000))
    }

    @Test
    fun `lines without word times get approximate ones, real word times stay and pauses stay empty`() {
        val real = listOf(LyricWord("Real ", 0, 300), LyricWord("words", 300, 900))
        val lyrics =
            Lyrics.Synced(
                listOf(
                    LyricLine(0, "Real words", words = real),
                    LyricLine(1_000, "Guess me"),
                    LyricLine(2_000, ""),
                    LyricLine(3_000, "Last song"),
                ),
            )

        val lines = WordHighlight.approximated(lyrics, trackDurationMs = 3_600).lines

        assertSame(real, lines[0].words)
        assertEquals(listOf(LyricWord("Guess ", 1_000, 1_500), LyricWord("me", 1_500, 2_000)), lines[1].words)
        assertEquals(emptyList<LyricWord>(), lines[2].words)
        assertEquals(listOf(LyricWord("Last ", 3_000, 3_300), LyricWord("song", 3_300, 3_600)), lines[3].words)
    }

    @Test
    fun `the last line without a track length stops at the syllable limit`() {
        val lines = WordHighlight.approximated(Lyrics.Synced(listOf(LyricLine(0, "cat dog"))), null).lines

        assertEquals(1_000, lines.single().words.last().endMs)
    }

    @Test
    fun `lyrics with every line timed by words are returned as they are`() {
        val lyrics = Lyrics.Synced(listOf(LyricLine(0, "A", words = listOf(LyricWord("A", 0, 1)))))

        assertSame(lyrics, WordHighlight.approximated(lyrics, 1_000))
    }

    @ParameterizedTest(name = "at {0} ms the fill is {1}")
    @CsvSource("500, 0.0", "1000, 0.0", "1250, 0.25", "1999, 0.999", "2000, 1.0", "9000, 1.0")
    fun `the fill of a word follows the position`(
        positionMs: Long,
        expected: Float,
    ) {
        assertEquals(expected, WordHighlight.fillOf(LyricWord("x", 1_000, 2_000), positionMs), 1e-6f)
    }

    @Test
    fun `a word of no length is filled once reached`() {
        val word = LyricWord("x", 1_000, 1_000)

        assertEquals(0f, WordHighlight.fillOf(word, 999))
        assertEquals(1f, WordHighlight.fillOf(word, 1_000))
    }

    @Test
    fun `the current word is the last one started`() {
        val words = listOf(LyricWord("a ", 0, 100), LyricWord("b ", 100, 200), LyricWord("c", 200, 300))

        assertEquals(listOf(-1, 0, 1, 2, 2), listOf(-5L, 50L, 100L, 250L, 900L).map { WordHighlight.wordAt(words, it) })
    }

    @Test
    fun `while playing the position moves at the speed`() {
        assertEquals(10_400, PositionClock.positionAt(10_000, 1_000, 1_400, isPlaying = true, speed = 1f))
        assertEquals(10_800, PositionClock.positionAt(10_000, 1_000, 1_400, isPlaying = true, speed = 2f))
        assertEquals(10_200, PositionClock.positionAt(10_000, 1_000, 1_400, isPlaying = true, speed = 0.5f))
    }

    @Test
    fun `paused, the position stands`() {
        assertEquals(10_000, PositionClock.positionAt(10_000, 1_000, 9_000, isPlaying = false, speed = 1f))
    }

    @Test
    fun `a stalled update does not let the position run away, nor past the end`() {
        assertEquals(11_500, PositionClock.positionAt(10_000, 0, 60_000, isPlaying = true, speed = 1f))
        assertEquals(
            10_100,
            PositionClock.positionAt(10_000, 0, 500, isPlaying = true, speed = 1f, durationMs = 10_100),
        )
    }

    @Test
    fun `a report a little behind the shown position does not pull the fill back, a seek does`() {
        assertEquals(10_250, PositionClock.smoothed(shownMs = 10_250, reportedMs = 10_000))
        assertEquals(10_000, PositionClock.smoothed(shownMs = 10_400, reportedMs = 10_000))
        assertEquals(12_000, PositionClock.smoothed(shownMs = 10_250, reportedMs = 12_000))
    }

    @Test
    fun `after a seek the new report starts the count again`() {
        assertEquals(30_000, PositionClock.positionAt(30_000, 5_000, 5_000, isPlaying = true, speed = 1f))
        assertEquals(30_000, PositionClock.positionAt(30_000, 5_000, 4_000, isPlaying = true, speed = 1f))
    }
}
