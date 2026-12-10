package org.muzzzlo.player.core.model

/**
 * A release found by the search of `/ws/2/release` (task 2.8.9): what the list of candidates shows.
 *
 * @property formats the formats of its media, for example "CD" or "Digital Media", without repeats.
 */
data class MbReleaseSummary(
    val id: String,
    val title: String,
    val artists: List<String>,
    val year: Int?,
    val country: String?,
    val formats: List<String>,
    val trackCount: Int?,
    val mediumCount: Int,
    val score: Int,
)

/** A release with its tracks, from `/ws/2/release/{id}?inc=recordings+artist-credits` (task 2.8.9). */
data class MbRelease(
    val id: String,
    val title: String,
    val artists: List<String>,
    val year: Int?,
    val media: List<MbMedium>,
)

/** One disc of a release; [position] counts from 1. */
data class MbMedium(
    val position: Int,
    val tracks: List<MbTrack>,
)

/**
 * A track of a release.
 *
 * @property position the place on its disc from 1; the printed number can be "A1" on vinyl, so it is not used.
 * @property artists the artist credit of the track one by one (decision 3).
 */
data class MbTrack(
    val position: Int,
    val title: String,
    val artists: List<String>,
    val lengthMs: Long?,
)

/** The release search and lookup of MusicBrainz (task 2.8.9); implemented in `core:network`. */
interface MusicBrainzReleases {
    /** Releases for an album title and its artist, best first as MusicBrainz scores them. */
    suspend fun searchReleases(
        album: String,
        artist: String,
    ): OnlineLookup<List<MbReleaseSummary>>

    /** The release with its media and tracks. */
    suspend fun release(id: String): OnlineLookup<MbRelease>
}

/** Reading the release answers of the MusicBrainz web service. */
object MusicBrainzReleaseJson {
    /** The releases of an answer of `/ws/2/release?query=`; null when the text is not such an answer. */
    fun releases(json: String): List<MbReleaseSummary>? {
        val root = runCatching { Json.parse(json) }.getOrNull() as? Map<*, *> ?: return null
        val list = root["releases"] as? List<*> ?: return null
        return list.mapNotNull { (it as? Map<*, *>)?.let(::summary) }
    }

    /** The release of an answer of `/ws/2/release/{id}`; null when the text is not one. */
    fun release(json: String): MbRelease? {
        val map = runCatching { Json.parse(json) }.getOrNull() as? Map<*, *> ?: return null
        val id = map["id"] as? String ?: return null
        val media = (map["media"] as? List<*>).orEmpty().mapIndexedNotNull { index, medium -> medium(index, medium) }
        return MbRelease(
            id = id,
            title = (map["title"] as? String).orEmpty(),
            artists = MusicBrainzJson.credits(map["artist-credit"]),
            year = yearOf(map["date"] as? String),
            media = media,
        )
    }

    private fun summary(map: Map<*, *>): MbReleaseSummary? {
        val id = map["id"] as? String ?: return null
        val media = (map["media"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
        return MbReleaseSummary(
            id = id,
            title = (map["title"] as? String).orEmpty(),
            artists = MusicBrainzJson.credits(map["artist-credit"]),
            year = yearOf(map["date"] as? String),
            country = (map["country"] as? String)?.takeIf { it.isNotBlank() },
            formats = media.mapNotNull { (it["format"] as? String)?.takeIf { f -> f.isNotBlank() } }.distinct(),
            trackCount = number(map["track-count"])?.toInt(),
            mediumCount = media.size,
            score = number(map["score"])?.toInt() ?: 0,
        )
    }

    private fun medium(
        index: Int,
        value: Any?,
    ): MbMedium? {
        val map = value as? Map<*, *> ?: return null
        val tracks =
            (map["tracks"] as? List<*>).orEmpty().mapIndexedNotNull { trackIndex, track ->
                val trackMap = track as? Map<*, *> ?: return@mapIndexedNotNull null
                val recording = trackMap["recording"] as? Map<*, *>
                val credits = MusicBrainzJson.credits(trackMap["artist-credit"] ?: recording?.get("artist-credit"))
                MbTrack(
                    position = number(trackMap["position"])?.toInt() ?: (trackIndex + 1),
                    title = (trackMap["title"] as? String ?: recording?.get("title") as? String).orEmpty(),
                    artists = credits,
                    lengthMs = number(trackMap["length"]) ?: number(recording?.get("length")),
                )
            }
        return MbMedium(position = number(map["position"])?.toInt() ?: (index + 1), tracks = tracks)
    }

    private fun number(value: Any?): Long? =
        when (value) {
            is Long -> value
            is Double -> value.toLong()
            else -> null
        }

    private fun yearOf(date: String?): Int? =
        date?.take(
            YEAR_DIGITS,
        )?.takeIf { it.length == YEAR_DIGITS }?.toIntOrNull()

    private const val YEAR_DIGITS = 4
}

/** A track of the album as it lies in the library, for [AlbumMatching]. */
data class LocalAlbumTrack(
    val id: Long,
    val title: String,
    val discNumber: Int?,
    val trackNumber: Int?,
    val lengthMs: Long,
)

/** A track of the library and the track of the release it gets the tags of. */
data class AlbumPair(
    val local: LocalAlbumTrack,
    val disc: Int,
    val track: MbTrack,
)

/** A track of the release that no file of the library matched. */
data class MissingTrack(
    val disc: Int,
    val track: MbTrack,
)

/**
 * The result of [AlbumMatching.match].
 *
 * @property pairs in the order of the release.
 * @property extraLocal files of the album that are not on the release.
 * @property missing tracks of the release that are not in the library.
 */
data class AlbumMatch(
    val pairs: List<AlbumPair>,
    val extraLocal: List<LocalAlbumTrack>,
    val missing: List<MissingTrack>,
)

/** Matching the files of an album with the tracks of a release (task 2.8.9). */
object AlbumMatching {
    /**
     * First by disc and track number: a file without a disc number counts as disc 1, and the pair is kept unless
     * both the length (±3 s) and the title differ. The files left over are matched by the same title (letters and
     * digits only, any case) when the length fits or is unknown. What is still left is told apart.
     */
    fun match(
        local: List<LocalAlbumTrack>,
        release: MbRelease,
    ): AlbumMatch {
        val slots = release.media.flatMap { medium -> medium.tracks.map { MissingTrack(medium.position, it) } }
        val free = slots.toMutableList()
        val pairs = mutableListOf<AlbumPair>()
        val left = mutableListOf<LocalAlbumTrack>()
        for (file in local) {
            val slot = file.trackNumber?.let { number -> free.firstOrNull { it.at(file.discNumber ?: 1, number) } }
            if (slot != null && fits(file, slot.track)) {
                free -= slot
                pairs += AlbumPair(file, slot.disc, slot.track)
            } else {
                left += file
            }
        }
        val extra = mutableListOf<LocalAlbumTrack>()
        for (file in left) {
            val slot = free.firstOrNull { sameTitle(file.title, it.track.title) && lengthFits(file, it.track) }
            if (slot != null) {
                free -= slot
                pairs += AlbumPair(file, slot.disc, slot.track)
            } else {
                extra += file
            }
        }
        val order = slots.withIndex().associate { (index, slot) -> slot to index }
        return AlbumMatch(
            pairs = pairs.sortedBy { order[MissingTrack(it.disc, it.track)] },
            extraLocal = extra,
            missing = free,
        )
    }

    private fun MissingTrack.at(
        disc: Int,
        number: Int,
    ) = this.disc == disc && track.position == number

    private fun fits(
        file: LocalAlbumTrack,
        track: MbTrack,
    ) = MbMatching.lengthMatches(file.lengthMs, track.lengthMs) || sameTitle(file.title, track.title)

    private fun lengthFits(
        file: LocalAlbumTrack,
        track: MbTrack,
    ) = track.lengthMs == null || MbMatching.lengthMatches(file.lengthMs, track.lengthMs)

    /** Titles are the same when their letters and digits are, in any case: "Don't Stop" is "dont stop". */
    fun sameTitle(
        a: String,
        b: String,
    ): Boolean {
        val left = normalized(a)
        return left.isNotEmpty() && left == normalized(b)
    }

    private fun normalized(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }
}

/** The tags a file gets from a release (task 2.8.9). */
object AlbumTagEdits {
    /**
     * The edit of a file with [tags] for [pair]: title and artists of the track, album, album artists and year of the
     * release, track and disc with their totals. A year MusicBrainz does not know keeps the file's; genres and lyrics
     * stay as they are.
     */
    fun editFor(
        tags: TrackTags,
        release: MbRelease,
        pair: AlbumPair,
        cover: CoverEdit = CoverEdit.Keep,
    ): TagEdit {
        val medium = release.media.firstOrNull { it.position == pair.disc }
        return TagEdit.from(tags).copy(
            title = pair.track.title.ifBlank { tags.title.orEmpty() },
            artists = pair.track.artists.ifEmpty { release.artists }.ifEmpty { tags.artists },
            album = release.title.ifBlank { tags.album.orEmpty() },
            albumArtists = release.artists.ifEmpty { tags.albumArtists },
            year = release.year ?: tags.year,
            trackNumber = pair.track.position,
            trackTotal = medium?.tracks?.size ?: tags.trackTotal,
            discNumber = pair.disc,
            discTotal = release.media.size.takeIf { it > 0 } ?: tags.discTotal,
            cover = cover,
        )
    }

    /** Releases with as many tracks as the album has files first, then in the order of MusicBrainz. */
    fun ranked(
        releases: List<MbReleaseSummary>,
        fileCount: Int,
    ): List<MbReleaseSummary> = releases.sortedBy { if (it.trackCount == fileCount) 0 else 1 }

    /** The query of `/ws/2/release` for an album and its artist, as phrases (see [MbMatching.recordingQuery]). */
    fun releaseQuery(
        album: String,
        artist: String,
    ): String {
        val albumPart = "release:\"${escape(album.trim())}\""
        val mainArtist = artist.trim()
        return if (mainArtist.isEmpty()) albumPart else "$albumPart AND artist:\"${escape(mainArtist)}\""
    }

    private fun escape(text: String): String = text.replace("\\", "\\\\").replace("\"", "\\\"")
}
