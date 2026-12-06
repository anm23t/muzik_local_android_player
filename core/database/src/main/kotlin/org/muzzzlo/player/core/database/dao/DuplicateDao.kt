package org.muzzzlo.player.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import org.muzzzlo.player.core.database.entity.DismissedDuplicateEntity

/** A present track whose title another present track shares: a candidate of the duplicate rule. */
data class DuplicateCandidateRow(
    val id: Long,
    val title: String,
    @ColumnInfo(name = "title_key") val titleKey: String,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    val format: String?,
    val bitrate: Int?,
    @ColumnInfo(name = "file_size") val fileSize: Long?,
    @ColumnInfo(name = "relative_path") val relativePath: String?,
    val uri: String,
    @ColumnInfo(name = "album_title") val albumTitle: String?,
    val plays: Int,
)

/** An artist of a candidate, in the order of the track. */
data class DuplicateArtistRow(
    @ColumnInfo(name = "track_id") val trackId: Long,
    @ColumnInfo(name = "artist_id") val artistId: Long,
    val name: String,
)

/** The marks of a track, moved with its other data. */
data class DuplicateMarksRow(
    @ColumnInfo(name = "rating_tenths") val ratingTenths: Int?,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
    @ColumnInfo(name = "favorited_at") val favoritedAt: Long?,
)

/** Queries of the duplicate search (task 2.7.10). */
@Dao
interface DuplicateDao {
    @Query(
        """
        SELECT t.id, t.title, t.title_key, t.duration_ms, t.format, t.bitrate, t.file_size, t.relative_path, t.uri,
            a.title AS album_title,
            (SELECT COUNT(*) FROM listen_event e WHERE e.track_id = t.id AND e.counted = 1) AS plays
        FROM track t LEFT JOIN album a ON a.id = t.album_id
        WHERE t.is_missing = 0 AND t.deleted_at IS NULL AND t.title_key IN ($SHARED_TITLES)
        """,
    )
    fun observeCandidates(): Flow<List<DuplicateCandidateRow>>

    @Query(
        """
        SELECT ta.track_id, ta.artist_id, ar.name FROM track_artist ta JOIN artist ar ON ar.id = ta.artist_id
        WHERE ta.track_id IN (
            SELECT id FROM track WHERE is_missing = 0 AND deleted_at IS NULL AND title_key IN ($SHARED_TITLES)
        )
        ORDER BY ta.track_id, ta.position
        """,
    )
    fun observeCandidateArtists(): Flow<List<DuplicateArtistRow>>

    @Query("SELECT group_key FROM dismissed_duplicate")
    fun observeDismissed(): Flow<List<String>>

    @Query("SELECT * FROM dismissed_duplicate ORDER BY group_key")
    suspend fun dismissed(): List<DismissedDuplicateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun dismiss(entity: DismissedDuplicateEntity)

    @Query("SELECT rating_tenths, is_favorite, favorited_at FROM track WHERE id = :trackId")
    suspend fun marks(trackId: Long): DuplicateMarksRow?

    @Query("UPDATE listen_event SET track_id = :to WHERE track_id = :from")
    suspend fun moveListens(
        from: Long,
        to: Long,
    )

    @Query("UPDATE playlist_track SET track_id = :to WHERE track_id = :from")
    suspend fun movePlaylistEntries(
        from: Long,
        to: Long,
    )

    @Query(
        "UPDATE track SET rating_tenths = :rating, is_favorite = :favorite, favorited_at = :favoritedAt WHERE id = :id",
    )
    suspend fun setMarks(
        id: Long,
        rating: Int?,
        favorite: Boolean,
        favoritedAt: Long?,
    )

    /** Moves listens and playlist places of [from] to [to] and gives [to] the [marks]; all or nothing. */
    @Transaction
    suspend fun moveData(
        from: Long,
        to: Long,
        marks: DuplicateMarksRow,
    ) {
        moveListens(from, to)
        movePlaylistEntries(from, to)
        setMarks(to, marks.ratingTenths, marks.isFavorite, marks.favoritedAt)
    }
}

/** Titles that two present tracks share. */
private const val SHARED_TITLES =
    "SELECT title_key FROM track WHERE is_missing = 0 AND deleted_at IS NULL GROUP BY title_key HAVING COUNT(*) > 1"
