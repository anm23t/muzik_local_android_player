package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The lyrics in these tests are made up for them. */
class LyricsSyncTest {
    private val plain = SyncDraft.of(Lyrics.Plain("One\n\n  Two  \nThree\n"))

    @Test
    fun `plain text becomes lines without times, empty lines left out`() {
        assertEquals(listOf("One", "Two", "Three"), plain.lines.map { it.text })
        assertTrue(plain.lines.all { it.timeMs == null })
        assertFalse(plain.canSave)
    }

    @Test
    fun `a tap marks the selected line and moves on, the last line stays selected`() {
        val draft = plain.mark(1_000).mark(2_000).mark(3_000)

        assertEquals(listOf(1_000L, 2_000L, 3_000L), draft.lines.map { it.timeMs })
        assertEquals(2, draft.selected)
        assertTrue(draft.canSave)
    }

    @Test
    fun `undo brings back the last state, mark by mark`() {
        val draft = plain.mark(1_000).mark(2_000)

        val once = draft.undo()
        assertEquals(listOf(1_000L, null, null), once.lines.map { it.timeMs })
        assertEquals(1, once.selected)
        assertEquals(plain.lines, once.undo().lines)
        assertFalse(once.undo().canUndo)
        assertSame(plain, plain.undo())
    }

    @Test
    fun `a chosen line is marked again and its words move with it`() {
        val words = listOf(LyricWord("Hey ", 5_000, 5_400), LyricWord("you", 5_400, 6_000))
        val draft =
            SyncDraft(listOf(SyncLine("Hey you", 5_000, endMs = 6_000, words = words), SyncLine("Next", 8_000)))

        val marked = draft.select(0).mark(4_000)

        assertEquals(4_000, marked.lines[0].timeMs)
        assertEquals(5_000, marked.lines[0].endMs)
        assertEquals(listOf(4_000L to 4_400L, 4_400L to 5_000L), marked.lines[0].words.map { it.startMs to it.endMs })
        assertEquals(1, marked.selected)
    }

    @Test
    fun `nudging moves the selected line or the whole text by a tenth of a second, never below zero`() {
        val draft = plain.mark(50).mark(1_000).mark(2_000).select(1)

        assertEquals(listOf(50L, 1_100L, 2_000L), draft.shiftSelected(SyncDraft.NUDGE_MS).lines.map { it.timeMs })
        assertEquals(listOf(0L, 900L, 1_900L), draft.shiftAll(-SyncDraft.NUDGE_MS).lines.map { it.timeMs })
    }

    @Test
    fun `nudging a line without a time does nothing`() {
        assertSame(plain, plain.shiftSelected(SyncDraft.NUDGE_MS))
        assertSame(plain, plain.shiftAll(SyncDraft.NUDGE_MS))
    }

    @Test
    fun `a line earlier than one before it is out of order and blocks saving`() {
        val draft = plain.mark(2_000).mark(1_000).mark(3_000)

        assertEquals(setOf(1), draft.outOfOrder)
        assertFalse(draft.canSave)
        assertTrue(draft.select(1).mark(2_500).canSave)
    }

    @Test
    fun `lines with the same time are in order`() {
        assertTrue(plain.mark(1_000).mark(1_000).mark(1_000).canSave)
    }

    @Test
    fun `the lyrics keep the format and the source form of the original`() {
        val source = LrcParser.parse("[ar:X]\n[00:01.00] v1:One\n[00:02.00] v2:Two") as Lyrics.Synced

        val result = SyncDraft.of(source).shiftAll(SyncDraft.NUDGE_MS).toLyrics(source)

        assertEquals(source.origin, result.origin)
        assertEquals(listOf(1, 2), result.lines.map { it.voice })
        assertEquals("[ar:X]\n[00:01.10] v1:One\n[00:02.10] v2:Two\n", LyricsWriter.write(result))
    }

    @Test
    fun `lyrics go back where they came from`() {
        val synced = Lyrics.Synced(listOf(LyricLine(0, "x")), LyricsFormat.TTML)

        assertEquals(LyricsTarget.Tag(LyricsFormat.TTML), LyricsTarget.of(TrackLyrics(synced, LyricsSource.TAG)))
        assertEquals(
            LyricsTarget.Tag(LyricsFormat.LRC),
            LyricsTarget.of(TrackLyrics(Lyrics.Plain("x"), LyricsSource.TAG)),
        )
        val ttmlFile = LyricsTarget.of(TrackLyrics(Lyrics.Plain("x"), LyricsSource.FILE, LyricsFileType.TTML))
        assertEquals(LyricsTarget.File(LyricsFileType.TTML), ttmlFile)
        assertEquals(LyricsFormat.TTML, ttmlFile.format)
    }
}
