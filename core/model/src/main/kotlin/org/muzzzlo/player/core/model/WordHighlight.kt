package org.muzzzlo.player.core.model

/**
 * Rules of the word-by-word highlight of synchronised lyrics (task 2.7.5, the owner's decision of 2026-12-06).
 *
 * Real word times from the file always win. Lines that have a time but no word times get approximate ones when the
 * setting allows ([approximated]): the time of the line is shared among its words by their syllables (every
 * Cyrillic vowel, every group of Latin vowels, a word without vowels counts one), up to the start of the next line
 * but never longer than [MAX_MS_PER_SYLLABLE] a syllable, so the fill does not stretch over an instrumental break
 * (assistant's decision). The last line runs to the end of the track on the same terms.
 */
object WordHighlight {
    /** The longest an approximate syllable lasts. */
    const val MAX_MS_PER_SYLLABLE = 500L

    /** Every Cyrillic vowel is a syllable; Latin vowels next to each other (`ea`, `ou`) are one. */
    private val VOWELS = Regex("""[аеёиоуыэюяіїє]|[aeiouyàáâãäåæèéêëìíîïòóôõöøùúûüýÿœ]+""")
    private val WORD = Regex("""\S+\s*""")

    /** Syllables of [word]: its Cyrillic vowels and groups of Latin vowels, at least one. */
    fun syllables(word: String): Int = VOWELS.findAll(word.lowercase()).count().coerceAtLeast(1)

    /**
     * [lyrics] with approximate word times for every line that has text and no word times of its own;
     * [trackDurationMs] ends the last line (null or not positive: the syllable limit alone).
     */
    fun approximated(
        lyrics: Lyrics.Synced,
        trackDurationMs: Long?,
    ): Lyrics.Synced {
        val lines = lyrics.lines
        val approximated =
            lines.mapIndexed { index, line ->
                if (line.words.isNotEmpty() || line.text.isBlank()) return@mapIndexed line
                val nextStart =
                    lines.drop(index + 1).firstOrNull { it.timeMs > line.timeMs }?.timeMs
                        ?: trackDurationMs?.takeIf { it > line.timeMs }
                line.copy(words = approximateWords(line.text, line.timeMs, nextStart))
            }
        return if (approximated == lines) lyrics else lyrics.copy(lines = approximated)
    }

    /** Approximate times for the words of [text] starting at [startMs]; [endMs] is where the next line starts. */
    fun approximateWords(
        text: String,
        startMs: Long,
        endMs: Long?,
    ): List<LyricWord> {
        val pieces = WORD.findAll(text.trim()).map { it.value }.toList()
        if (pieces.isEmpty()) return emptyList()
        val counts = pieces.map(::syllables)
        val total = counts.sum()
        val limit = total * MAX_MS_PER_SYLLABLE
        val length = endMs?.let { (it - startMs).coerceIn(0, limit) } ?: limit
        var done = 0
        return pieces.mapIndexed { index, piece ->
            val from = startMs + length * done / total
            done += counts[index]
            LyricWord(piece, from, startMs + length * done / total)
        }
    }

    /** Index of the word sung at [positionMs]: the last one started at or before it, -1 before the first. */
    fun wordAt(
        words: List<LyricWord>,
        positionMs: Long,
    ): Int = words.indexOfLast { it.startMs <= positionMs }

    /** How much of [word] is filled at [positionMs]: 0 before it starts, 1 once it ended; a word of no length is 1. */
    fun fillOf(
        word: LyricWord,
        positionMs: Long,
    ): Float {
        val length = word.endMs - word.startMs
        return when {
            positionMs < word.startMs -> 0f
            length <= 0 || positionMs >= word.endMs -> 1f
            else -> (positionMs - word.startMs).toFloat() / length
        }
    }
}

/**
 * The playback position between the updates of the player (task 2.7.5): the player reports its position about twice
 * a second, the fill of a word moves every frame. While playing, the time since the update counts at the playback
 * speed, but not further than [MAX_AHEAD_MS] of real time, so a stalled update does not let the fill run away; paused
 * or after a seek the reported position stands as it is.
 */
object PositionClock {
    /** The most real time that is added to a reported position. */
    const val MAX_AHEAD_MS = 1_500L

    /** A new report this far behind the position already shown is taken as jitter of the reports, not a seek. */
    const val JITTER_MS = 300L

    /**
     * Where the fill continues from when the player reports [reportedMs] while [shownMs] is on screen: the shown
     * position when the report lags only a little behind it (the fill does not step back), the report otherwise.
     */
    fun smoothed(
        shownMs: Long,
        reportedMs: Long,
    ): Long = if (shownMs > reportedMs && shownMs - reportedMs <= JITTER_MS) shownMs else reportedMs

    /**
     * The position at [nowMs] after the player reported [positionMs] at [reportedAtMs] on the same clock, playing at
     * [speed]; never past [durationMs] when it is known.
     */
    fun positionAt(
        positionMs: Long,
        reportedAtMs: Long,
        nowMs: Long,
        isPlaying: Boolean,
        speed: Float,
        durationMs: Long = 0,
    ): Long {
        if (!isPlaying) return positionMs
        val elapsed = (nowMs - reportedAtMs).coerceIn(0, MAX_AHEAD_MS)
        val position = positionMs + (elapsed * speed).toLong()
        return if (durationMs > 0) position.coerceAtMost(durationMs) else position
    }
}
