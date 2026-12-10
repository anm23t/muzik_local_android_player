package org.muzzzlo.player.feature.library

import org.muzzzlo.player.core.model.Album
import org.muzzzlo.player.core.model.ArtistDiscography
import org.muzzzlo.player.core.model.NameNormalizer

/** What the album list can be sorted by (DESIGN.md, section 3, "Опции сортировки"). */
enum class AlbumSortField(
    override val ascendingByDefault: Boolean,
) : SortField {
    Title(true),
    Artist(true),
    Year(true),
    TrackCount(false),
    DateAdded(false),
    Rating(false),
}

typealias AlbumSort = ListSort<AlbumSortField>

/** The album list starts sorted by title from A to Z. */
val DefaultAlbumSort = AlbumSort(AlbumSortField.Title)

/**
 * Albums in the given order. Albums without the sorted value (no year, no artist, no date) stay at the end in both
 * directions (also the albums with no rated track). Equal values are ordered by title and then by id.
 */
fun List<Album>.sortedBy(sort: AlbumSort): List<Album> =
    sortedBy(sort, Album::hasValueFor, ::albumComparator, albumTieBreaker)

/** The two sections of the "Albums" page (task 2.8.4), each in the order of the list they came from. */
data class AlbumSections(
    val albums: List<Album>,
    val singles: List<Album>,
)

/**
 * Puts releases of at most [ArtistDiscography.SINGLE_MAX_TRACKS] tracks apart as singles. What counts is the
 * tracks on the device ([Album.trackCount]), not the total the tags promise, unlike on the artist card.
 */
fun List<Album>.sections(): AlbumSections {
    val (singles, albums) = partition { it.trackCount <= ArtistDiscography.SINGLE_MAX_TRACKS }
    return AlbumSections(albums, singles)
}

private val albumTieBreaker: Comparator<Album> = compareBy<Album> { NameNormalizer.key(it.title) }.thenBy { it.id }

private fun Album.hasValueFor(field: AlbumSortField): Boolean =
    when (field) {
        AlbumSortField.Title, AlbumSortField.TrackCount -> true
        AlbumSortField.Artist -> artists.isNotEmpty()
        AlbumSortField.Year -> year != null
        AlbumSortField.DateAdded -> dateAdded != null
        AlbumSortField.Rating -> ratingTenths != null
    }

private fun albumComparator(field: AlbumSortField): Comparator<Album> =
    when (field) {
        AlbumSortField.Title -> compareBy { NameNormalizer.key(it.title) }
        AlbumSortField.Artist -> compareBy { NameNormalizer.key(it.artistsText) }
        AlbumSortField.Year -> compareBy { it.year }
        AlbumSortField.TrackCount -> compareBy { it.trackCount }
        AlbumSortField.DateAdded -> compareBy { it.dateAdded }
        AlbumSortField.Rating -> compareBy { it.ratingTenths }
    }
