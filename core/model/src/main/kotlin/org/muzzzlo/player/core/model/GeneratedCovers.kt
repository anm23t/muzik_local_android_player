package org.muzzzlo.player.core.model

/**
 * The cover of a generated playlist (task 2.7.11): a photo of an artist, a cover of an album or, when the set has
 * neither, the gradient of [CoverGradients].
 */
sealed interface GeneratedCover {
    /** The gradient of the set; also the cover of the seasonal sets. */
    data object Gradient : GeneratedCover

    /** The photo of the artist with the most tracks in the set; [photoPath] is the copy the library keeps. */
    data class Artist(val id: Long, val photoPath: String?) : GeneratedCover

    /** The cover of the album with the most tracks in the set. */
    data class Album(val id: Long) : GeneratedCover
}

/** A track of a generated set as the cover rule sees it: its artists with their photos and its album. */
data class CoverCandidate(
    val artists: List<ArtistRef>,
    val albumId: Long?,
)

/** The rule that picks the cover of a generated playlist (task 2.7.11). Pure: the same set gives the same cover. */
object GeneratedCovers {
    /**
     * The cover of the set of [kind] made of [tracks] in play order, where [albumsWithCover] are the albums that
     * have a cover picture at all.
     *
     * The seasonal sets keep their gradient. Otherwise the artist with a photo who has the most tracks in the set
     * wins (a track counts for each of its artists); if no artist has a photo, the album with a cover that has the
     * most tracks wins; else the gradient. On a tie the one who comes first in the set wins.
     */
    fun choose(
        kind: GeneratedKind,
        tracks: List<CoverCandidate>,
        albumsWithCover: Set<Long>,
    ): GeneratedCover {
        if (kind.isSeasonal) return GeneratedCover.Gradient
        val photos = HashMap<Long, String>()
        val artistIds =
            tracks.map { track ->
                track.artists.distinctBy { it.id }.filter { !it.photoPath.isNullOrBlank() }.onEach {
                    photos[it.id] = it.photoPath.orEmpty()
                }.map { it.id }
            }
        mostFrequent(artistIds)?.let { return GeneratedCover.Artist(it, photos[it]) }
        val albumIds = tracks.map { track -> listOfNotNull(track.albumId?.takeIf { it in albumsWithCover }) }
        return mostFrequent(albumIds)?.let { GeneratedCover.Album(it) } ?: GeneratedCover.Gradient
    }

    /** The id in most [groups] (one list per track); ties go to the one that appears first. Null when none. */
    private fun mostFrequent(groups: List<List<Long>>): Long? {
        val counts = LinkedHashMap<Long, Int>()
        groups.forEach { ids -> ids.forEach { counts.merge(it, 1, Int::plus) } }
        return counts.entries.maxWithOrNull(compareBy<Map.Entry<Long, Int>> { it.value })?.key
    }
}
