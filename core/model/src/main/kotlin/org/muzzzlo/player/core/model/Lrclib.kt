package org.muzzzlo.player.core.model

import kotlin.math.abs

/**
 * One track of lrclib.net (task 2.8.10).
 *
 * @property durationMs the length of the recording the lyrics were made for; null when the service gives none.
 * @property synced lyrics with times, as LRC.
 */
data class LrclibTrack(
    val durationMs: Long?,
    val instrumental: Boolean,
    val plain: String?,
    val synced: String?,
)

/** What the service has for a track of the library. */
sealed interface FoundLyrics {
    /** @property synced [text] is LRC with times. */
    data class Text(val text: String, val synced: Boolean) : FoundLyrics

    /** The service knows the track as one without words. */
    data object Instrumental : FoundLyrics
}

/** What goes out to find the lyrics of a track: the first artist, the title, the album and the length. */
data class LyricsQuery(
    val artist: String,
    val title: String,
    val album: String,
    val durationMs: Long,
)

/** Lyrics from the network (task 2.8.10). Implemented in `core:network`. */
fun interface OnlineLyricsSource {
    suspend fun find(query: LyricsQuery): OnlineLookup<FoundLyrics>
}

/** Reads the answers of lrclib.net. */
object LrclibJson {
    /** The answer of `/api/get`; null for anything but a JSON object. */
    fun track(text: String): LrclibTrack? = (parse(text) as? Map<*, *>)?.let(::trackOf)

    /** The answer of `/api/search`; null for anything but a JSON list. */
    fun tracks(text: String): List<LrclibTrack>? =
        (parse(text) as? List<*>)?.filterIsInstance<Map<*, *>>()?.map(::trackOf)

    private fun parse(text: String): Any? = runCatching { Json.parse(text) }.getOrNull()

    private fun trackOf(map: Map<*, *>): LrclibTrack =
        LrclibTrack(
            durationMs = (map["duration"] as? Number)?.let { (it.toDouble() * MS_PER_SECOND).toLong() },
            instrumental = map["instrumental"] == true,
            plain = map["plainLyrics"] as? String,
            synced = map["syncedLyrics"] as? String,
        )

    private const val MS_PER_SECOND = 1000
}

/** Which lyrics of an answer are taken: synchronised before plain (task 2.8.10). */
object LyricsChoice {
    /** A recording this far from the length of the file is another one, as in [MbMatching]. */
    const val DURATION_TOLERANCE_MS = 3_000L

    /** The lyrics of one track, null when it has neither text nor the mark "instrumental". */
    fun found(track: LrclibTrack): FoundLyrics? {
        val synced = track.synced?.takeIf { it.isNotBlank() }
        val plain = track.plain?.takeIf { it.isNotBlank() }
        return when {
            synced != null -> FoundLyrics.Text(synced, synced = true)
            plain != null -> FoundLyrics.Text(plain, synced = false)
            track.instrumental -> FoundLyrics.Instrumental
            else -> null
        }
    }

    /**
     * The best of a search for a file of [lengthMs]: only recordings within [DURATION_TOLERANCE_MS] (any, when the
     * length of the file is unknown); synchronised before plain before instrumental, then the closest length.
     */
    fun best(
        tracks: List<LrclibTrack>,
        lengthMs: Long,
    ): FoundLyrics? {
        fun distance(track: LrclibTrack): Long =
            when {
                lengthMs <= 0 -> 0
                track.durationMs == null -> Long.MAX_VALUE
                else -> abs(track.durationMs - lengthMs)
            }
        return tracks
            .filter { distance(it) <= DURATION_TOLERANCE_MS }
            .mapNotNull { track -> found(track)?.let { it to distance(track) } }
            .minWithOrNull(compareBy<Pair<FoundLyrics, Long>> { rank(it.first) }.thenBy { it.second })
            ?.first
    }

    private fun rank(lyrics: FoundLyrics): Int =
        when {
            lyrics is FoundLyrics.Text && lyrics.synced -> 0
            lyrics is FoundLyrics.Text -> 1
            else -> 2
        }
}
