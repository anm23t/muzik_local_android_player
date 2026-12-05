package org.muzzzlo.player.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import org.muzzzlo.player.core.database.entity.ListenEventEntity

/** An album with the start of its latest listen. */
data class RecentAlbumRow(
    val albumId: Long,
    val lastListenedAt: Long,
)

/** Counted listens of one track and the latest of them (task 2.5.6). */
data class TrackPlayStatRow(
    @ColumnInfo(name = "track_id") val trackId: Long,
    val plays: Int,
    @ColumnInfo(name = "last_played_at") val lastPlayedAt: Long,
)

/** A counted listen with its artist snapshot and source, for the daily mix (task 2.5.8). */
data class MixListenRow(
    @ColumnInfo(name = "track_id") val trackId: Long?,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "artists_snapshot") val artistsSnapshot: String,
    @ColumnInfo(name = "source_kind") val sourceKind: String?,
)

/** A counted listen of a period summary with the album and the current title of its track (task 2.5.11). */
data class SummaryListenRow(
    @ColumnInfo(name = "track_id") val trackId: Long?,
    val title: String,
    @ColumnInfo(name = "artists_snapshot") val artistsSnapshot: String,
    @ColumnInfo(name = "album_id") val albumId: Long?,
    @ColumnInfo(name = "album_title") val albumTitle: String?,
    @ColumnInfo(name = "played_ms") val playedMs: Long,
    @ColumnInfo(name = "started_at") val startedAt: Long = 0,
    @ColumnInfo(name = "release_year") val releaseYear: Int? = null,
)

/** A library artist of a track, in tag order, for period summaries. */
data class TrackArtistLinkRow(
    @ColumnInfo(name = "track_id") val trackId: Long,
    @ColumnInfo(name = "artist_id") val artistId: Long,
    val name: String,
    @ColumnInfo(name = "photo_uri") val photoPath: String?,
)

/** Listen events of the statistics (DATABASE.md, `listen_event`). */
@Dao
interface ListenEventDao {
    @Insert
    suspend fun insert(event: ListenEventEntity): Long

    /** Counted listens per track that still exists, for the rules of smart playlists. */
    @Query(
        "SELECT track_id, COUNT(*) AS plays, MAX(started_at) AS last_played_at FROM listen_event " +
            "WHERE counted = 1 AND track_id IS NOT NULL GROUP BY track_id",
    )
    fun observeTrackPlayStats(): Flow<List<TrackPlayStatRow>>

    /** Counted listens per track since [fromMs], for "On Repeat" (task 2.5.7). */
    @Query(
        "SELECT track_id, COUNT(*) AS plays, MAX(started_at) AS last_played_at FROM listen_event " +
            "WHERE counted = 1 AND track_id IS NOT NULL AND started_at >= :fromMs GROUP BY track_id",
    )
    suspend fun trackPlayStatsSince(fromMs: Long): List<TrackPlayStatRow>

    /** Counted listens per track in `[fromMs, toMs)`, for the seasonal sets (task 2.5.9). */
    @Query(
        "SELECT track_id, COUNT(*) AS plays, MAX(started_at) AS last_played_at FROM listen_event " +
            "WHERE counted = 1 AND track_id IS NOT NULL AND started_at >= :fromMs AND started_at < :toMs " +
            "GROUP BY track_id",
    )
    suspend fun trackPlayStatsBetween(
        fromMs: Long,
        toMs: Long,
    ): List<TrackPlayStatRow>

    /** Every counted listen, oldest first, for the daily mix. */
    @Query(
        "SELECT track_id, started_at, artists_snapshot, source_kind FROM listen_event WHERE counted = 1 " +
            "ORDER BY started_at, id",
    )
    suspend fun countedListens(): List<MixListenRow>

    /**
     * Counted listens of `[fromMs, toMs)` in the order they started, for period summaries (task 2.5.11), with the
     * release year of a present track (task 2.6.8).
     */
    @Query(
        "SELECT e.track_id, COALESCE(t.title, e.title_snapshot) AS title, e.artists_snapshot, " +
            "t.album_id, a.title AS album_title, e.played_ms, e.started_at, t.year AS release_year " +
            "FROM listen_event e " +
            "LEFT JOIN track t ON t.id = e.track_id LEFT JOIN album a ON a.id = t.album_id " +
            "WHERE e.counted = 1 AND e.started_at >= :fromMs AND e.started_at < :toMs ORDER BY e.started_at, e.id",
    )
    suspend fun summaryListens(
        fromMs: Long,
        toMs: Long,
    ): List<SummaryListenRow>

    /** The library artists of the tracks listened to in `[fromMs, toMs)`, in tag order. */
    @Query(
        "SELECT ta.track_id, ar.id AS artist_id, ar.name, ar.photo_uri FROM track_artist ta " +
            "JOIN artist ar ON ar.id = ta.artist_id WHERE ta.track_id IN (SELECT DISTINCT track_id FROM listen_event " +
            "WHERE counted = 1 AND started_at >= :fromMs AND started_at < :toMs) ORDER BY ta.track_id, ta.position",
    )
    suspend fun summaryTrackArtists(
        fromMs: Long,
        toMs: Long,
    ): List<TrackArtistLinkRow>

    /**
     * The artist snapshots of the counted listens before [beforeMs], each once (new artists of a year, task 2.6.8);
     * empty when nothing was listened to before.
     */
    @Query("SELECT DISTINCT artists_snapshot FROM listen_event WHERE counted = 1 AND started_at < :beforeMs")
    suspend fun artistSnapshotsBefore(beforeMs: Long): List<String>

    /** The current library artists of the tracks with a counted listen before [beforeMs], each once. */
    @Query(
        "SELECT DISTINCT ar.name FROM listen_event e JOIN track_artist ta ON ta.track_id = e.track_id " +
            "JOIN artist ar ON ar.id = ta.artist_id WHERE e.counted = 1 AND e.started_at < :beforeMs",
    )
    suspend fun artistNamesBefore(beforeMs: Long): List<String>

    /** Whether `[fromMs, toMs)` has a counted listen. */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM listen_event WHERE counted = 1 AND started_at >= :fromMs AND started_at < :toMs)",
    )
    fun observeHasListens(
        fromMs: Long,
        toMs: Long,
    ): Flow<Boolean>

    /** Genres of the tracks listened to in `[fromMs, toMs)`, in tag order. */
    @Query(
        "SELECT tg.track_id, g.name FROM track_genre tg JOIN genre g ON g.id = tg.genre_id WHERE tg.track_id IN " +
            "(SELECT DISTINCT track_id FROM listen_event WHERE counted = 1 AND started_at >= :fromMs " +
            "AND started_at < :toMs) ORDER BY tg.track_id, tg.position",
    )
    suspend fun summaryTrackGenres(
        fromMs: Long,
        toMs: Long,
    ): List<TrackGenreName>

    /** Every event, the latest first. */
    @Query("SELECT * FROM listen_event ORDER BY started_at DESC, id DESC")
    suspend fun all(): List<ListenEventEntity>

    /** Counted listens, skips and played time of `[from, to)`. */
    @Query(
        """
        SELECT COALESCE(SUM(counted), 0) AS plays,
               COALESCE(SUM(skipped), 0) AS skips,
               COALESCE(SUM(CASE WHEN counted = 1 THEN played_ms ELSE 0 END), 0) AS playedMs
        FROM listen_event
        WHERE started_at >= :from AND started_at < :to
        """,
    )
    fun observeTotals(
        from: Long,
        to: Long,
    ): Flow<TotalsRow>

    /**
     * Counted listens per track. A track that is gone (`track_id IS NULL`) is grouped by its snapshot, and the
     * title and artists come from the latest listen of the group (SQLite picks the row of `MAX`).
     */
    @Query(
        """
        SELECT e.track_id AS trackId,
               COALESCE(t.title, e.title_snapshot) AS title,
               e.artists_snapshot AS artistsSnapshot,
               COUNT(*) AS plays,
               SUM(e.played_ms) AS playedMs,
               MAX(e.started_at) AS lastAt
        FROM listen_event e LEFT JOIN track t ON t.id = e.track_id
        WHERE e.counted = 1 AND e.started_at >= :from AND e.started_at < :to
        GROUP BY COALESCE(CAST(e.track_id AS TEXT), e.title_snapshot || char(0) || e.artists_snapshot)
        ORDER BY plays DESC, playedMs DESC, title COLLATE NOCASE ASC, e.id ASC
        LIMIT :limit
        """,
    )
    fun observeTopTracks(
        from: Long,
        to: Long,
        limit: Int,
    ): Flow<List<TopTrackRow>>

    /** Counted listens per album of the tracks that are still in the database. */
    @Query(
        """
        SELECT a.id AS albumId, a.title AS title, COUNT(*) AS plays, SUM(e.played_ms) AS playedMs
        FROM listen_event e
        JOIN track t ON t.id = e.track_id
        JOIN album a ON a.id = t.album_id
        WHERE e.counted = 1 AND e.started_at >= :from AND e.started_at < :to
        GROUP BY a.id
        ORDER BY plays DESC, playedMs DESC, a.title COLLATE NOCASE ASC, a.id ASC
        LIMIT :limit
        """,
    )
    fun observeTopAlbums(
        from: Long,
        to: Long,
        limit: Int,
    ): Flow<List<TopAlbumRow>>

    /** Counted listens per artist: a listen goes to every artist of the track (`track_artist`). */
    @Query(
        """
        SELECT ar.id AS artistId, ar.name AS name, COUNT(*) AS plays, SUM(e.played_ms) AS playedMs,
            ar.photo_uri AS photoPath
        FROM listen_event e
        JOIN track_artist ta ON ta.track_id = e.track_id
        JOIN artist ar ON ar.id = ta.artist_id
        WHERE e.counted = 1 AND e.started_at >= :from AND e.started_at < :to
        GROUP BY ar.id
        """,
    )
    fun observeArtistPlays(
        from: Long,
        to: Long,
    ): Flow<List<ArtistPlaysRow>>

    /** Counted listens per track of one artist (`track_artist`), tracks that are gone have no link and do not count. */
    @Query(
        """
        SELECT t.id AS trackId, t.title AS title, e.artists_snapshot AS artistsSnapshot,
               COUNT(*) AS plays, SUM(e.played_ms) AS playedMs, MAX(e.started_at) AS lastAt
        FROM listen_event e
        JOIN track t ON t.id = e.track_id
        JOIN track_artist ta ON ta.track_id = t.id
        WHERE e.counted = 1 AND ta.artist_id = :artistId
        GROUP BY t.id
        ORDER BY plays DESC, playedMs DESC, t.title COLLATE NOCASE ASC, t.id ASC
        LIMIT :limit
        """,
    )
    fun observeArtistTopTracks(
        artistId: Long,
        limit: Int,
    ): Flow<List<TopTrackRow>>

    /** Counted listens of the tracks of one artist, all time. */
    @Query(
        """
        SELECT COUNT(*)
        FROM listen_event e
        JOIN track_artist ta ON ta.track_id = e.track_id
        WHERE e.counted = 1 AND ta.artist_id = :artistId
        """,
    )
    fun observeArtistPlayCount(artistId: Long): Flow<Int>

    /**
     * Albums of the latest listens, counted or skipped, the most recent first. Listens of tracks that are gone,
     * tracks without an album and queues started from a playlist are left out.
     */
    @Query(
        """
        SELECT t.album_id AS albumId, MAX(e.started_at) AS lastListenedAt
        FROM listen_event e
        JOIN track t ON t.id = e.track_id
        WHERE t.album_id IS NOT NULL AND e.playlist_id IS NULL AND e.source_kind IS NULL
        GROUP BY t.album_id
        ORDER BY MAX(e.started_at) DESC, MAX(e.id) DESC
        LIMIT :limit
        """,
    )
    fun observeRecentAlbums(limit: Int): Flow<List<RecentAlbumRow>>

    /** Counted listens of tracks that are gone: only the snapshot of their artists is left. */
    @Query(
        """
        SELECT artists_snapshot AS artistsSnapshot, played_ms AS playedMs
        FROM listen_event
        WHERE counted = 1 AND track_id IS NULL AND started_at >= :from AND started_at < :to
        """,
    )
    fun observeOrphanArtistPlays(
        from: Long,
        to: Long,
    ): Flow<List<OrphanPlayRow>>
}

data class TotalsRow(
    val plays: Int,
    val skips: Int,
    val playedMs: Long,
)

data class TopTrackRow(
    val trackId: Long?,
    val title: String,
    val artistsSnapshot: String,
    val plays: Int,
    val playedMs: Long,
    /** Start of the latest listen of the group: the snapshot columns belong to it. */
    val lastAt: Long,
)

data class TopAlbumRow(
    val albumId: Long,
    val title: String,
    val plays: Int,
    val playedMs: Long,
)

data class ArtistPlaysRow(
    val artistId: Long,
    val name: String,
    val plays: Int,
    val playedMs: Long,
    /** The photo the user gave the artist (`artist.photo_uri`), null without one. */
    val photoPath: String? = null,
)

data class OrphanPlayRow(
    @ColumnInfo(name = "artistsSnapshot") val artistsSnapshot: String,
    @ColumnInfo(name = "playedMs") val playedMs: Long,
)
