package org.muzzzlo.player.core.model

/**
 * Reads LRC text (task 2.0.7). A line may carry several time tags (`[00:12.00][01:05.50]Chorus`) and becomes one
 * line per tag. `[offset:+500]` moves every line 500 ms earlier, as the format says. Service tags (`[ar:]`, `[ti:]`,
 * `[al:]`, `[by:]` and the like), lines with broken time tags and lines without tags are left out. Text without any
 * valid time tag is plain lyrics.
 *
 * A voice label at the start of the text (task 2.7.4, the owner's form `[00:08.00] v1:text`, also `v2: text` with a
 * space) gives the voice of the line and is taken out of the text; a label later in the line is text.
 *
 * Word times of the extended format (task 2.7.5, `[00:12.00]<00:12.00>word <00:12.50>word <00:13.10>`) become the
 * [LyricLine.words]: a word lasts until the next time, the last one until a closing time after it or else until the
 * next line starts. A time with no text after it only ends the word before it; text before the first time is a word
 * from the start of the line. On a line with several time tags the word times move along with each tag.
 */
object LrcParser {
    /** `[mm:ss]`, `[mm:ss.x]`, `[mm:ss.xx]`, `[mm:ss.xxx]`; `:` may stand for the dot, as some editors write it. */
    private val TIME_TAG = Regex("""\[(\d{1,3}):([0-5]\d)(?:[.:](\d{1,3}))?]""")

    /** A leading run of time tags. */
    private val LEADING_TIMES = Regex("""^(\s*\[\d{1,3}:[0-5]\d(?:[.:]\d{1,3})?])+""")

    private val OFFSET = Regex("""^\s*\[offset:\s*([+-]?\d+)\s*]\s*$""", RegexOption.IGNORE_CASE)
    private val HEADER = Regex("""^\s*\[[A-Za-z#][\w-]*:[^\]]*]\s*$""")
    private val WORD_TIME = Regex("""<(\d{1,3}):([0-5]\d)(?:[.:](\d{1,3}))?>""")
    private val VOICE_LABEL = Regex("""^[vV](\d{1,4}): ?""")
    private val SPACES = Regex("""\s+""")

    private const val BYTE_ORDER_MARK = "\uFEFF"
    private const val MS_PER_SECOND = 1000L
    private const val SECONDS_PER_MINUTE = 60L
    private const val FRACTION_DIGITS = 3

    /** The lyrics in [text], null when it is blank. */
    fun parse(text: String): Lyrics? {
        val clean = text.removePrefix(BYTE_ORDER_MARK).replace("\r\n", "\n").replace('\r', '\n')
        if (clean.isBlank()) return null
        val rows = clean.split('\n')
        val offsetMs = rows.firstNotNullOfOrNull { OFFSET.find(it)?.groupValues?.get(1)?.toLongOrNull() } ?: 0L
        val lines =
            rows.flatMap { row -> timedLines(row) }
                .map { it.shiftedBy(-offsetMs) }
                .sortedBy { it.timeMs }
        if (lines.isEmpty()) return Lyrics.Plain(clean.trim())
        return Lyrics.Synced(closeLastWords(lines), origin = originOf(rows))
    }

    /** The service tags and the spacing of [rows], for writing the lyrics back in the same form (task 2.7.6). */
    private fun originOf(rows: List<String>): SyncedOrigin.Lrc {
        val headers = rows.filter { HEADER.matches(it) && !OFFSET.matches(it) }.map(String::trim)
        val bodies =
            rows.mapNotNull { row ->
                LEADING_TIMES.find(row)?.let { row.substring(it.range.last + 1) }?.takeIf { it.isNotBlank() }
            }
        val voiced = bodies.firstOrNull { VOICE_LABEL.containsMatchIn(it.trimStart()) }
        val sample = voiced ?: bodies.firstOrNull()
        return SyncedOrigin.Lrc(
            headers = headers,
            spaceAfterTime = sample?.startsWith(' ') == true,
            spaceAfterVoice = voiced?.trimStart()?.let { VOICE_LABEL.find(it)?.value?.endsWith(' ') } == true,
        )
    }

    private fun timedLines(row: String): List<LyricLine> {
        val tags = LEADING_TIMES.find(row) ?: return emptyList()
        val times = TIME_TAG.findAll(tags.value).map(::timeOf).toList()
        val (voice, body) = voiceOf(row.substring(tags.range.last + 1).trim())
        val words = wordsOf(body, times.first())
        val text = if (words.isEmpty()) body.replace(WORD_TIME, "").trim() else words.joinToString("") { it.text }
        return times.map { time ->
            val shift = time - times.first()
            LyricLine(time, text, voice = voice, words = words.map { it.shiftedBy(shift) })
        }
    }

    /** The voice label at the start of [text], if any, and the text without it. */
    internal fun voiceOf(text: String): Pair<Int?, String> {
        val label = VOICE_LABEL.find(text) ?: return null to text
        val voice = label.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: return null to text
        return voice to text.substring(label.range.last + 1).trim()
    }

    /**
     * The timed words of [body], each with the space after it; empty when it has no word times. A word whose end is
     * not known yet ends at [Long.MIN_VALUE] until [closeLastWords] gives it the start of the next line.
     */
    private fun wordsOf(
        body: String,
        lineStartMs: Long,
    ): List<LyricWord> {
        val marks = WORD_TIME.findAll(body).toList()
        if (marks.isEmpty()) return emptyList()
        val pieces = mutableListOf<Pair<Long, String>>()
        val lead = body.substring(0, marks.first().range.first)
        if (lead.isNotBlank()) pieces += lineStartMs to lead
        marks.forEachIndexed { index, mark ->
            val end = marks.getOrNull(index + 1)?.range?.first ?: body.length
            pieces += timeOf(mark) to body.substring(mark.range.last + 1, end)
        }
        val words = mutableListOf<LyricWord>()
        pieces.forEachIndexed { index, (start, raw) ->
            val text = SPACES.replace(raw, " ")
            if (text.isBlank()) return@forEachIndexed
            val end = pieces.getOrNull(index + 1)?.first ?: OPEN_END
            words += LyricWord(text, start, if (end == OPEN_END) OPEN_END else end.coerceAtLeast(start))
        }
        return trimmed(words)
    }

    private fun trimmed(words: List<LyricWord>): List<LyricWord> {
        if (words.isEmpty()) return words
        val first = words.first().let { it.copy(text = it.text.trimStart()) }
        val all = listOf(first) + words.drop(1)
        return all.dropLast(1) + all.last().let { it.copy(text = it.text.trimEnd()) }
    }

    /** Words still open at the end of a line end where the next line starts; on the last line they take no time. */
    private fun closeLastWords(lines: List<LyricLine>): List<LyricLine> =
        lines.mapIndexed { index, line ->
            if (line.words.none { it.endMs == OPEN_END }) return@mapIndexed line
            val nextStart = lines.drop(index + 1).firstOrNull { it.timeMs > line.timeMs }?.timeMs
            line.copy(
                words =
                    line.words.map { word ->
                        if (word.endMs != OPEN_END) {
                            word
                        } else {
                            word.copy(
                                endMs = (nextStart ?: word.startMs).coerceAtLeast(word.startMs),
                            )
                        }
                    },
            )
        }

    private fun LyricLine.shiftedBy(deltaMs: Long): LyricLine =
        if (deltaMs == 0L) {
            this
        } else {
            copy(
                timeMs = (timeMs + deltaMs).coerceAtLeast(0),
                words =
                    words.map {
                        it.shiftedBy(deltaMs)
                    },
            )
        }

    private fun LyricWord.shiftedBy(deltaMs: Long): LyricWord =
        if (deltaMs == 0L) {
            this
        } else {
            copy(
                startMs = (startMs + deltaMs).coerceAtLeast(0),
                endMs = if (endMs == OPEN_END) OPEN_END else (endMs + deltaMs).coerceAtLeast(0),
            )
        }

    private fun timeOf(tag: MatchResult): Long {
        val (minutes, seconds, fraction) = tag.destructured
        // "5" is 500 ms, "05" 50 ms, "005" 5 ms.
        val fractionMs = if (fraction.isEmpty()) 0L else fraction.padEnd(FRACTION_DIGITS, '0').toLong()
        return (minutes.toLong() * SECONDS_PER_MINUTE + seconds.toLong()) * MS_PER_SECOND + fractionMs
    }

    /** Marks a word end that is known only once the next line is. */
    private const val OPEN_END = Long.MIN_VALUE
}
