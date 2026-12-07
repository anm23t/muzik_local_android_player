package org.muzzzlo.player.core.model

/** The lyrics of a track as the player shows them (task 2.0.7). */
sealed interface Lyrics {
    /** Lyrics without times: the player only scrolls them. */
    data class Plain(val text: String) : Lyrics

    /**
     * Synchronised lyrics: [lines] in time order, at least one.
     *
     * @property format the format they were read from (LRC, or TTML since task 2.7.3).
     * @property origin what of the source text is kept for writing the lyrics back in its own form (task 2.7.6);
     *   null for lyrics not read from text.
     */
    data class Synced(
        val lines: List<LyricLine>,
        val format: LyricsFormat = LyricsFormat.LRC,
        val origin: SyncedOrigin? = null,
    ) : Lyrics
}

/** The parts of the source of synchronised lyrics that [LyricsWriter] keeps when it writes them back (task 2.7.6). */
sealed interface SyncedOrigin {
    /**
     * An LRC text.
     *
     * @property headers the service tags (`[ar:]`, `[ti:]` and the like) as written; `[offset:]` is not kept, the
     *   offset is already in the times.
     * @property spaceAfterTime a space stands between the time tag and the text (the owner's `[00:08.00] v1:text`).
     * @property spaceAfterVoice a space follows the colon of a voice label (`v1: text`).
     */
    data class Lrc(
        val headers: List<String> = emptyList(),
        val spaceAfterTime: Boolean = false,
        val spaceAfterVoice: Boolean = false,
    ) : SyncedOrigin

    /**
     * A TTML document.
     *
     * @property document the text of the document, so its other elements and attributes stay.
     * @property paragraphs for each line, the index of its `<p>` among all `<p>` of the document in document order.
     */
    data class Ttml(
        val document: String,
        val paragraphs: List<Int>,
    ) : SyncedOrigin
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
 * The lyrics of a track (decision 016, task 2.7.15): the most detailed of the tag and the files of the same name
 * wins, TTML before LRC with word times before LRC by lines before plain text ([detail]). With equal detail the tag
 * comes first, then the `.ttml` file, then the `.lrc` file. [readFile] is called only as far as needed: nothing can
 * beat TTML, so the files after the first TTML are not read; it gives null for a file that is not there. Null when
 * nothing has any.
 */
suspend fun chooseLyrics(
    tagText: String?,
    readFile: suspend (LyricsFileType) -> String?,
): TrackLyrics? {
    var best = tagText?.let(::parseLyrics)?.let { TrackLyrics(it, LyricsSource.TAG) }
    for (type in LyricsFileType.entries) {
        if (best?.lyrics?.detail() == LyricsDetail.TTML) break
        val lyrics = readFile(type)?.let { text -> parseFile(type, text) }
        if (lyrics != null && (best == null || lyrics.detail() > best.lyrics.detail())) {
            best = TrackLyrics(lyrics, LyricsSource.FILE, type)
        }
    }
    return best
}

/** The lyrics in a file of [type]: a `.ttml` file is always read as TTML, a `.lrc` file as LRC or plain text. */
private fun parseFile(
    type: LyricsFileType,
    text: String,
): Lyrics? = if (type == LyricsFileType.TTML) TtmlParser.parse(text) else parseLyrics(text)

/** How much lyrics say, from least to most; [chooseLyrics] takes the most (decision 016). */
enum class LyricsDetail {
    PLAIN,
    LRC_LINES,
    LRC_WORDS,
    TTML,
}

/** The [LyricsDetail] of these lyrics: LRC counts as with words when any line or backing vocal has word times. */
fun Lyrics.detail(): LyricsDetail =
    when (this) {
        is Lyrics.Plain -> LyricsDetail.PLAIN
        is Lyrics.Synced ->
            when {
                format == LyricsFormat.TTML -> LyricsDetail.TTML
                lines.any { it.words.isNotEmpty() || it.background?.words?.isNotEmpty() == true } ->
                    LyricsDetail.LRC_WORDS
                else -> LyricsDetail.LRC_LINES
            }
    }

/** Reads the lyrics of tracks, from the file on every call (decision 1). Implemented in `core:library`. */
fun interface LyricsRepository {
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
