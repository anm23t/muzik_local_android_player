package org.muzzzlo.player.core.model

import kotlinx.coroutines.flow.Flow

/**
 * A track as the duplicate search sees it (task 2.7.10).
 *
 * @property titleKey the normalised title (`track.title_key`).
 * @property artistIds the artists of the track; their order does not matter for the rule.
 * @property folder the MediaStore folder of the file, shown to tell the copies apart.
 * @property plays counted listens of the track.
 */
data class DuplicateTrack(
    val trackId: Long,
    val title: String,
    val titleKey: String,
    val artists: List<String>,
    val artistIds: Set<Long>,
    val durationMs: Long,
    val album: String? = null,
    val format: String? = null,
    val bitrate: Int? = null,
    val fileSize: Long? = null,
    val folder: String? = null,
    val plays: Int = 0,
    val uri: String = "",
)

/**
 * Tracks taken for copies of one song.
 *
 * @property key the sorted ids of the tracks, how a group the user called "Not duplicates" is remembered.
 */
data class DuplicateGroup(
    val tracks: List<DuplicateTrack>,
) {
    val key: String get() = Duplicates.keyOf(tracks.map { it.trackId })
}

/** Rating and favorite of a track, as they move to the copy that stays. */
data class DuplicateMarks(
    val ratingTenths: Int?,
    val favorite: Boolean,
    val favoritedAtMs: Long? = null,
)

/**
 * The duplicate rule (DATABASE.md; task 2.7.10): the same `title_key`, the same set of artists and lengths within
 * [TOLERANCE_MS] of each other (assistant's decision: a tolerance instead of rounding, so two tracks near the edge of
 * a rounding step do not fall apart). Different albums do not matter: the same song on an album and on a compilation
 * is a duplicate. Missing and deleted tracks are not passed here.
 */
object Duplicates {
    /** The most two copies may differ in length. */
    const val TOLERANCE_MS = 2_000L

    private val MOST_PLAYED_FIRST = compareByDescending<DuplicateTrack> { it.plays }.thenBy { it.trackId }

    /**
     * The groups of [tracks], without the groups whose key is in [dismissed]. Within one title and set of artists the
     * tracks are taken in order of length; a track joins the group when it is at most [TOLERANCE_MS] longer than the
     * shortest one of it, so every two tracks of a group are within the tolerance. Groups come by title, the tracks
     * of a group by most plays.
     */
    fun groups(
        tracks: List<DuplicateTrack>,
        dismissed: Set<String> = emptySet(),
    ): List<DuplicateGroup> =
        tracks
            .groupBy { it.titleKey to it.artistIds }
            .values
            .flatMap(::byLength)
            .filter { it.size > 1 }
            .map { group -> DuplicateGroup(group.sortedWith(MOST_PLAYED_FIRST)) }
            .filter { it.key !in dismissed }
            .sortedWith(compareBy({ it.tracks.first().titleKey }, { it.key }))

    private fun byLength(tracks: List<DuplicateTrack>): List<List<DuplicateTrack>> {
        val result = mutableListOf<MutableList<DuplicateTrack>>()
        for (track in tracks.sortedBy { it.durationMs }) {
            val current = result.lastOrNull()
            if (current != null && track.durationMs - current.first().durationMs <= TOLERANCE_MS) {
                current += track
            } else {
                result += mutableListOf(track)
            }
        }
        return result
    }

    /** The key of a group of [trackIds]: the ids sorted and joined by commas. */
    fun keyOf(trackIds: Collection<Long>): String = trackIds.sorted().joinToString(",")

    /**
     * The copy that takes over the listens, marks and playlist places of [deletedId] (assistant's decision): the one
     * of the rest of [group] with the most plays; null when none is left.
     */
    fun keeperAfterDeleting(
        group: DuplicateGroup,
        deletedId: Long,
    ): DuplicateTrack? = group.tracks.filter { it.trackId != deletedId }.sortedWith(MOST_PLAYED_FIRST).firstOrNull()

    /** The marks of the copy that stays: a favorite on either side stays, its own rating wins over the other's. */
    fun mergedMarks(
        keep: DuplicateMarks,
        removed: DuplicateMarks,
    ): DuplicateMarks =
        DuplicateMarks(
            ratingTenths = keep.ratingTenths ?: removed.ratingTenths,
            favorite = keep.favorite || removed.favorite,
            favoritedAtMs =
                if (keep.favorite) keep.favoritedAtMs else removed.favoritedAtMs.takeIf { removed.favorite },
        )
}

/** The duplicates of the library (task 2.7.10). Implemented in `core:database`; calls switch to the I/O dispatcher. */
interface DuplicateRepository {
    /** The groups of duplicates, without those the user called "Not duplicates"; follows the library. */
    fun observeGroups(): Flow<List<DuplicateGroup>>

    /** Remembers that [group] holds no duplicates; it stays hidden while it has the same tracks. */
    suspend fun dismiss(group: DuplicateGroup)

    /**
     * Moves what belongs to the track [fromTrackId] to [toTrackId] after its file was deleted from the duplicates
     * screen: listens, places in playlists, the favorite and, when [toTrackId] has none, the rating.
     */
    suspend fun moveData(
        fromTrackId: Long,
        toTrackId: Long,
    )
}
