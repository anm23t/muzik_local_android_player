package org.muzzzlo.player.core.model

/** The lyrics of a track as the player shows them (task 2.0.7). */
sealed interface Lyrics {
    /** Lyrics without times: the player only scrolls them. */
    data class Plain(val text: String) : Lyrics

    /**
     * Synchronised lyrics: [lines] in time order, at least one.
     *
     * @property format the format they were read from (LRC, or TTML since task 2.7.3).
     */
    data class Synced(
        val lines: List<LyricLine>,
        val format: LyricsFormat = LyricsFormat.LRC,
    ) : Lyrics
}

/** The text formats of synchronised lyrics (decision 7 of CLAUDE.md). */
enum class LyricsFormat {
    LRC,
    TTML,
}

/**
 * One line of synchronised lyrics; an empty [text] is a pause between verses.
 *
 * @property endMs where the line ends, when the source says (TTML `end`); null otherwise.
 * @property voice who sings the line (task 2.7.4): 1, 2, … or [LyricVoices.TOGETHER]; null when the source names
 *   nobody.
 * @property words the time of each word (task 2.7.5); empty when the source gives none. When present, the words put
 *   together are [text].
 * @property background backing vocals sung with the line (TTML `ttm:role="x-bg"`); null when there are none.
 */
data class LyricLine(
    val timeMs: Long,
    val text: String,
    val endMs: Long? = null,
    val voice: Int? = null,
    val words: List<LyricWord> = emptyList(),
    val background: LyricBackground? = null,
)

/**
 * One word of a line with its time. [text] keeps the space that follows the word, so the words of a line put together
 * give the text of the line.
 */
data class LyricWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
)

/** Backing vocals of a line: their own text and, when the source gives them, word times. */
data class LyricBackground(
    val text: String,
    val words: List<LyricWord> = emptyList(),
)

/** The voices of lyrics sung by several people (task 2.7.4). */
object LyricVoices {
    /** Everyone together, as Apple Music exports it (`v1000`). */
    const val TOGETHER = 1000
}

/**
 * Reads LRC text (task 2.0.7). A line may carry several time tags (`[00:12.00][01:05.50]Chorus`) and becomes one
 * line per tag. `[offset:+500]` moves every line 500 ms earlier, as the format says. Service tags (`[ar:]`, `[ti:]`,
 * `[al:]`, `[by:]` and the like), lines with broken time tags and lines without tags are left out; word times of
 * the extended format (`<00:12.34>`) are dropped from the text. Text without any valid time tag is plain lyrics.
 *
 * A voice label at the start of the text (task 2.7.4, the owner's form `[00:08.00] v1:text`, also `v2: text` with a
 * space) gives the voice of the line and is taken out of the text; a label later in the line is text.
 */
object LrcParser {
    /** `[mm:ss]`, `[mm:ss.x]`, `[mm:ss.xx]`, `[mm:ss.xxx]`; `:` may stand for the dot, as some editors write it. */
    private val TIME_TAG = Regex("""\[(\d{1,3}):([0-5]\d)(?:[.:](\d{1,3}))?]""")

    /** A leading run of time tags. */
    private val LEADING_TIMES = Regex("""^(\s*\[\d{1,3}:[0-5]\d(?:[.:]\d{1,3})?])+""")

    private val OFFSET = Regex("""^\s*\[offset:\s*([+-]?\d+)\s*]\s*$""", RegexOption.IGNORE_CASE)
    private val WORD_TIME = Regex("""<\d{1,3}:[0-5]\d(?:[.:]\d{1,3})?>""")
    private val VOICE_LABEL = Regex("""^[vV](\d{1,4}): ?""")

    private const val MS_PER_SECOND = 1000L
    private const val SECONDS_PER_MINUTE = 60L
    private const val FRACTION_DIGITS = 3

    /** The lyrics in [text], null when it is blank. */
    fun parse(text: String): Lyrics? {
        val clean = text.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n')
        if (clean.isBlank()) return null
        val rows = clean.split('\n')
        val offsetMs = rows.firstNotNullOfOrNull { OFFSET.find(it)?.groupValues?.get(1)?.toLongOrNull() } ?: 0L
        val lines =
            rows.flatMap { row -> timedLines(row) }
                .map { it.copy(timeMs = (it.timeMs - offsetMs).coerceAtLeast(0)) }
                .sortedBy { it.timeMs }
        return if (lines.isEmpty()) Lyrics.Plain(clean.trim()) else Lyrics.Synced(lines)
    }

    private fun timedLines(row: String): List<LyricLine> {
        val tags = LEADING_TIMES.find(row) ?: return emptyList()
        val (voice, text) = voiceOf(row.substring(tags.range.last + 1).replace(WORD_TIME, "").trim())
        return TIME_TAG.findAll(tags.value).map { LyricLine(timeOf(it), text, voice = voice) }.toList()
    }

    /** The voice label at the start of [text], if any, and the text without it. */
    internal fun voiceOf(text: String): Pair<Int?, String> {
        val label = VOICE_LABEL.find(text) ?: return null to text
        val voice = label.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: return null to text
        return voice to text.substring(label.range.last + 1).trim()
    }

    private fun timeOf(tag: MatchResult): Long {
        val (minutes, seconds, fraction) = tag.destructured
        // "5" is 500 ms, "05" 50 ms, "005" 5 ms.
        val fractionMs = if (fraction.isEmpty()) 0L else fraction.padEnd(FRACTION_DIGITS, '0').toLong()
        return (minutes.toLong() * SECONDS_PER_MINUTE + seconds.toLong()) * MS_PER_SECOND + fractionMs
    }
}

/**
 * Index of the line sung at [positionMs]: the last line that started at or before it, -1 before the first line.
 * Lines with the same time count as one moment, the last of them is the current one.
 */
fun Lyrics.Synced.lineAt(positionMs: Long): Int {
    var low = 0
    var high = lines.size - 1
    var found = -1
    while (low <= high) {
        val middle = (low + high) ushr 1
        if (lines[middle].timeMs <= positionMs) {
            found = middle
            low = middle + 1
        } else {
            high = middle - 1
        }
    }
    return found
}

/** Where a line of lyrics stands across the pane (task 2.7.4). */
enum class LyricSide {
    START,
    CENTER,
    END,
}

/**
 * Where each of [lines] stands (task 2.7.4, assistant's decisions). Lyrics without voices stand at the start, as
 * always. With voices, the first voice (the lowest number) stands at the start, the second at the end, the third and
 * further alternate start and end; everyone together ([LyricVoices.TOGETHER]) and lines without a voice stand in the
 * middle.
 */
fun lyricSides(lines: List<LyricLine>): List<LyricSide> {
    val voices = lines.mapNotNull { it.voice }.filter { it != LyricVoices.TOGETHER }.distinct().sorted()
    val anyVoice = lines.any { it.voice != null }
    return lines.map { line ->
        val rank = voices.indexOf(line.voice)
        when {
            !anyVoice -> LyricSide.START
            rank < 0 -> LyricSide.CENTER
            rank % 2 == 0 -> LyricSide.START
            else -> LyricSide.END
        }
    }
}

/** Where the lyrics of a track come from (task 2.0.7). */
enum class LyricsSource {
    /** The lyrics tag of the file. */
    TAG,

    /** A lyrics file of the same name next to the audio file ([TrackLyrics.file] says which). */
    FILE,
}

/** The lyrics files read next to an audio file, in the order they are tried (task 2.7.3). */
enum class LyricsFileType(val extension: String) {
    TTML("ttml"),
    LRC("lrc"),
}

/**
 * Lyrics with their source.
 *
 * @property file the type of the file they were read from; null for the tag.
 */
data class TrackLyrics(
    val lyrics: Lyrics,
    val source: LyricsSource,
    val file: LyricsFileType? = null,
)

/**
 * The lyrics in [text] of a tag or a file: TTML when it looks like a TTML document (an element `<tt`), LRC or plain
 * text otherwise. Null when there are none.
 */
fun parseLyrics(text: String): Lyrics? =
    if (TtmlParser.looksLikeTtml(text)) TtmlParser.parse(text) else LrcParser.parse(text)

/**
 * The lyrics of a track: the tag of the file wins; only when it gives none are the files of the same name read, the
 * `.ttml` before the `.lrc` (assistant's decision, task 2.7.3). [readFile] is called only as far as needed and gives
 * null for a file that is not there. Null when nothing has any.
 */
suspend fun chooseLyrics(
    tagText: String?,
    readFile: suspend (LyricsFileType) -> String?,
): TrackLyrics? {
    tagText?.let(::parseLyrics)?.let { return TrackLyrics(it, LyricsSource.TAG) }
    for (type in LyricsFileType.entries) {
        val text = readFile(type) ?: continue
        val lyrics = if (type == LyricsFileType.TTML) TtmlParser.parse(text) else parseLyrics(text)
        if (lyrics != null) return TrackLyrics(lyrics, LyricsSource.FILE, type)
    }
    return null
}

/** Reads the lyrics of tracks, from the file on every call (decision 1). Implemented in `core:library`. */
interface LyricsRepository {
    /** The lyrics of [trackId], null when it has none or its file cannot be read. Switches to the I/O dispatcher. */
    suspend fun lyricsOf(trackId: Long): TrackLyrics?
}

/** How the player keeps synchronised lyrics in view. */
object LyricsScroll {
    /** After the user scrolls the lyrics, the player waits this long before it brings the current line back. */
    const val USER_PAUSE_MS = 4_000L

    /** True when the player may scroll to the current line again: the user's last scroll ended long enough ago. */
    fun autoScrollAllowed(
        userScrolling: Boolean,
        lastUserScrollEndMs: Long?,
        nowMs: Long,
    ): Boolean {
        if (userScrolling) return false
        return lastUserScrollEndMs == null || nowMs - lastUserScrollEndMs >= USER_PAUSE_MS
    }
}
