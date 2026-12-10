package org.muzzzlo.player.core.model

/**
 * A recording found in MusicBrainz (task 2.8.8).
 *
 * @property artists the names of the artist credit one by one, as credited (decision 3: no splitting of a string).
 * @property genres the tags of the recording with the most votes first.
 */
data class MbRecording(
    val id: String,
    val title: String,
    val artists: List<String>,
    val lengthMs: Long?,
    val score: Int,
    val genres: List<String>,
    val releases: List<MbReleaseRef>,
    val firstReleaseYear: Int?,
)

/**
 * A release a recording is on, with the place of the recording in it.
 *
 * @property albumArtists the artist credit of the release; empty when MusicBrainz gives none.
 * @property discTotal the number of media; null when the answer does not say it.
 */
data class MbReleaseRef(
    val id: String,
    val title: String,
    val albumArtists: List<String>,
    val year: Int?,
    val trackNumber: Int?,
    val trackTotal: Int?,
    val discNumber: Int?,
    val discTotal: Int?,
)

/** One row of the list of candidates: a recording on one of its releases, or without a release. */
data class MbCandidate(
    val recording: MbRecording,
    val release: MbReleaseRef?,
) {
    /** The year of the release, else of the first release of the recording. */
    val year: Int? get() = release?.year ?: recording.firstReleaseYear
}

/** The answer of a source in the network (tasks 2.8.8–2.8.10). */
sealed interface OnlineLookup<out T> {
    data class Found<T>(val value: T) : OnlineLookup<T>

    /** The service answered, it has nothing. */
    data object NotFound : OnlineLookup<Nothing>

    /** No network, an error, a broken answer, or the service asked to come back later. */
    data object Failed : OnlineLookup<Nothing>
}

/** MusicBrainz and the Cover Art Archive (tasks 2.8.8, 2.8.9); implemented in `core:network`. */
interface MusicBrainzSource {
    /** Recordings for an artist and a title, best first as MusicBrainz scores them. */
    suspend fun searchRecordings(
        artist: String,
        title: String,
    ): OnlineLookup<List<MbRecording>>

    /** The front cover of the release, 1200 px, as the bytes of the picture. */
    suspend fun frontCover(releaseId: String): OnlineLookup<ByteArray>
}

/** Reading the JSON answers of the MusicBrainz web service (`/ws/2`, `fmt=json`). */
object MusicBrainzJson {
    /** The recordings of an answer of `/ws/2/recording?query=`; null when the text is not such an answer. */
    fun recordings(json: String): List<MbRecording>? {
        val root = runCatching { Json.parse(json) }.getOrNull() as? Map<*, *> ?: return null
        val list = root["recordings"] as? List<*> ?: return null
        return list.mapNotNull { (it as? Map<*, *>)?.let(::recording) }
    }

    private fun recording(map: Map<*, *>): MbRecording? {
        val id = map.string("id") ?: return null
        val title = map.string("title") ?: return null
        return MbRecording(
            id = id,
            title = title,
            artists = credits(map["artist-credit"]),
            lengthMs = map.long("length"),
            score = map.long("score")?.toInt() ?: 0,
            genres = genres(map["tags"]),
            releases = (map["releases"] as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.let(::release) },
            firstReleaseYear = yearOf(map.string("first-release-date")),
        )
    }

    private fun release(map: Map<*, *>): MbReleaseRef? {
        val id = map.string("id") ?: return null
        val medium = (map["media"] as? List<*>)?.firstOrNull() as? Map<*, *>
        val track = (medium?.get("track") as? List<*>)?.firstOrNull() as? Map<*, *>
        return MbReleaseRef(
            id = id,
            title = map.string("title").orEmpty(),
            albumArtists = credits(map["artist-credit"]),
            year = yearOf(map.string("date")),
            trackNumber = track?.string("number")?.trim()?.toIntOrNull(),
            trackTotal = medium?.long("track-count")?.toInt(),
            discNumber = medium?.long("position")?.toInt(),
            discTotal = map.long("medium-count")?.toInt(),
        )
    }

    /** The credited names one by one; the join phrases ("feat.", "&") are left out. */
    internal fun credits(value: Any?): List<String> =
        (value as? List<*>).orEmpty().mapNotNull { credit ->
            val map = credit as? Map<*, *> ?: return@mapNotNull null
            (map.string("name") ?: (map["artist"] as? Map<*, *>)?.string("name"))?.trim()?.takeIf { it.isNotEmpty() }
        }

    /** At most [MAX_GENRES] tags, most votes first, each word with a capital letter ("hip hop" is "Hip Hop"). */
    private fun genres(value: Any?): List<String> =
        (value as? List<*>).orEmpty()
            .mapNotNull { tag ->
                val map = tag as? Map<*, *> ?: return@mapNotNull null
                val name = map.string("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                name to (map.long("count") ?: 0)
            }
            .sortedByDescending { it.second }
            .map { capitalizeWords(it.first) }
            .distinct()
            .take(MAX_GENRES)

    private fun capitalizeWords(text: String): String =
        text.split(' ').joinToString(" ") { word -> word.replaceFirstChar { it.titlecase() } }

    private fun yearOf(date: String?): Int? =
        date?.take(
            YEAR_DIGITS,
        )?.takeIf { it.length == YEAR_DIGITS }?.toIntOrNull()

    private fun Map<*, *>.string(key: String): String? = this[key] as? String

    private fun Map<*, *>.long(key: String): Long? =
        when (val value = this[key]) {
            is Long -> value
            is Double -> value.toLong()
            else -> null
        }

    /** Genres taken from MusicBrainz, the assistant's decision in task 2.8.8. */
    const val MAX_GENRES = 3
    private const val YEAR_DIGITS = 4
}

/** Ordering the candidates for a track (task 2.8.8). */
object MbMatching {
    /** A recording is of the same length when it differs by no more than this. */
    const val LENGTH_TOLERANCE_MS = 3_000L

    /** Rows shown at most. */
    const val MAX_CANDIDATES = 20

    fun lengthMatches(
        trackMs: Long,
        recordingMs: Long?,
    ): Boolean = recordingMs != null && kotlin.math.abs(trackMs - recordingMs) <= LENGTH_TOLERANCE_MS

    /**
     * One row per recording and release, a recording without releases as one row. Recordings of the same length
     * as the track (±3 s) come first, then the others, then those without a length; inside each group the order of
     * MusicBrainz (its score) stays.
     */
    fun candidates(
        recordings: List<MbRecording>,
        trackLengthMs: Long,
    ): List<MbCandidate> =
        recordings
            .sortedBy { rank(trackLengthMs, it.lengthMs) }
            .flatMap { recording ->
                if (recording.releases.isEmpty()) {
                    listOf(MbCandidate(recording, null))
                } else {
                    recording.releases.map { MbCandidate(recording, it) }
                }
            }
            .take(MAX_CANDIDATES)

    private fun rank(
        trackMs: Long,
        recordingMs: Long?,
    ): Int =
        when {
            recordingMs == null -> 2
            lengthMatches(trackMs, recordingMs) -> 0
            else -> 1
        }

    /**
     * The query of `/ws/2/recording` for an artist and a title, in the search syntax of MusicBrainz (Lucene): both
     * as phrases, with quotes and backslashes escaped. Only the first artist goes in, so a track with guests is
     * still found by its main artist.
     */
    fun recordingQuery(
        artist: String,
        title: String,
    ): String {
        val titlePart = "recording:\"${escape(title.trim())}\""
        val mainArtist = artist.trim()
        return if (mainArtist.isEmpty()) titlePart else "$titlePart AND artist:\"${escape(mainArtist)}\""
    }

    private fun escape(text: String): String = text.replace("\\", "\\\\").replace("\"", "\\\"")
}
