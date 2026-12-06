package org.muzzzlo.player.core.model

import java.util.Locale

/**
 * Writes synchronised lyrics back as text (task 2.7.6), in the form they were read from where [Lyrics.Synced.origin]
 * says it.
 *
 * - LRC: the service tags first (`[offset:]` is dropped, the offset is already in the times), then a line per
 *   `[mm:ss.xx]`; voice labels in the spacing of the source (the owner's `[00:08.00] v1:text` for lyrics without
 *   a source); word times as `<mm:ss.xx>` before each word and after the last one.
 * - TTML with its source document: the document is kept, only `begin`, `end` (instead of `dur`) and the word times
 *   of the `<p>` of each line change, so its other elements and attributes stay. Without a source, a new document
 *   with the lines, their voices (`ttm:agent`), backing vocals (`x-bg`) and word times.
 */
object LyricsWriter {
    private const val MS_PER_CENTISECOND = 10L
    private const val CENTISECONDS_PER_SECOND = 100L
    private const val SECONDS_PER_MINUTE = 60L
    private const val MS_PER_SECOND = 1000L
    private const val SECONDS_PER_HOUR = 3600L

    /** [lyrics] in [format], by default the one they were read from. */
    fun write(
        lyrics: Lyrics.Synced,
        format: LyricsFormat = lyrics.format,
    ): String =
        when (format) {
            LyricsFormat.LRC -> lrc(lyrics)
            LyricsFormat.TTML -> ttml(lyrics)
        }

    /** [lyrics] as LRC text. */
    fun lrc(lyrics: Lyrics.Synced): String {
        val origin = lyrics.origin as? SyncedOrigin.Lrc
        val spaceAfterTime = origin?.spaceAfterTime ?: lyrics.lines.any { it.voice != null }
        val spaceAfterVoice = origin?.spaceAfterVoice ?: false
        val rows = origin?.headers.orEmpty().toMutableList()
        lyrics.lines.forEach { line ->
            val row = StringBuilder("[").append(lrcTime(line.timeMs)).append(']')
            val voice = line.voice
            if (spaceAfterTime && (line.text.isNotEmpty() || voice != null)) row.append(' ')
            if (voice != null) row.append('v').append(voice).append(':').append(if (spaceAfterVoice) " " else "")
            if (line.words.isEmpty()) {
                row.append(line.text)
            } else {
                line.words.forEach { word ->
                    row.append('<').append(lrcTime(word.startMs)).append('>').append(word.text)
                }
                row.append('<').append(lrcTime(line.words.last().endMs)).append('>')
            }
            rows += row.toString()
        }
        return rows.joinToString("\n", postfix = "\n")
    }

    /** `mm:ss.xx`, minutes growing past 99 when needed. */
    internal fun lrcTime(ms: Long): String {
        val centiseconds = (ms.coerceAtLeast(0) + MS_PER_CENTISECOND / 2) / MS_PER_CENTISECOND
        val seconds = centiseconds / CENTISECONDS_PER_SECOND
        return String.format(
            Locale.ROOT,
            "%02d:%02d.%02d",
            seconds / SECONDS_PER_MINUTE,
            seconds % SECONDS_PER_MINUTE,
            centiseconds % CENTISECONDS_PER_SECOND,
        )
    }

    /** `hh:mm:ss.mmm`, a TTML clock time. */
    internal fun ttmlTime(ms: Long): String {
        val value = ms.coerceAtLeast(0)
        val seconds = value / MS_PER_SECOND
        return String.format(
            Locale.ROOT,
            "%02d:%02d:%02d.%03d",
            seconds / SECONDS_PER_HOUR,
            seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE,
            seconds % SECONDS_PER_MINUTE,
            value % MS_PER_SECOND,
        )
    }

    /** [lyrics] as a TTML document ([TtmlWriter]). */
    fun ttml(lyrics: Lyrics.Synced): String = TtmlWriter.write(lyrics)

    internal fun escape(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
