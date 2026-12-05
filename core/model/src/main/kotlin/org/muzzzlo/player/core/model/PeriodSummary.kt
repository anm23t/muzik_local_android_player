package org.muzzzlo.player.core.model

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth

/**
 * A track of a period summary (task 2.5.11). [trackId] is null for a track that is gone; it is known by the snapshot
 * of its title and artists (decision 5).
 */
data class SummaryTrack(
    val trackId: Long?,
    val title: String,
    val artists: List<String>,
    val albumId: Long?,
    val plays: Int,
    val playedMs: Long,
)

/** An album of a summary: the counted listens of its tracks that are still in the library. */
data class SummaryAlbum(
    val albumId: Long,
    val title: String,
    val plays: Int,
    val playedMs: Long,
)

/** The picture of an artist in a summary: the photo the user added (decision 10) or a cover of their album. */
sealed interface ArtistImage {
    data class Photo(val path: String) : ArtistImage

    /** The album of the artist listened to most in the period. */
    data class AlbumCover(val albumId: Long) : ArtistImage
}

/**
 * An artist of a summary; every artist of a track gets the listen. [artistId] is null for an artist known only from
 * snapshots of deleted tracks; [image] is null when there is neither a photo nor an album.
 */
data class SummaryArtist(
    val artistId: Long?,
    val name: String,
    val plays: Int,
    val playedMs: Long,
    val image: ArtistImage?,
)

/**
 * What was listened to in one calendar period (task 2.5.11): up to [PeriodSummary.TOP] tracks, albums and artists,
 * the time played and the favorite genre. Computed from `listen_event` whenever it is asked for, so every past
 * period is there.
 *
 * @property isFinished false for the period that is still running ("so far").
 * @property plays the counted listens, repeats included.
 * @property trackCount the different tracks among the listens, all of them and not only the places of the top.
 * @property favoriteGenre the genre with the most listens; null when no listened track has a genre.
 * @property highlights the extra slides of a year (task 2.6.8); null for other periods.
 */
data class PeriodSummary(
    val period: CalendarPeriod,
    val isFinished: Boolean,
    val plays: Int,
    val trackCount: Int,
    val playedMs: Long,
    val tracks: List<SummaryTrack>,
    val albums: List<SummaryAlbum>,
    val artists: List<SummaryArtist>,
    val favoriteGenre: String?,
    val highlights: YearHighlights? = null,
) {
    val topTrack: SummaryTrack? get() = tracks.firstOrNull()
    val topAlbum: SummaryAlbum? get() = albums.firstOrNull()
    val topArtist: SummaryArtist? get() = artists.firstOrNull()

    companion object {
        /** Places in each top. */
        const val TOP = 5
    }
}

/**
 * Parts of the day by the clock of the phone (task 2.6.8), in the order the slide shows them; each runs from
 * [fromHour] to the start of the next one.
 */
@Suppress("MagicNumber") // The hours are the definition of the parts.
enum class DayPart(val fromHour: Int) {
    MORNING(6),
    AFTERNOON(12),
    EVENING(18),
    NIGHT(0),
    ;

    companion object {
        /** The part of the day of [hour] (0-23): night 0-6, morning 6-12, afternoon 12-18, evening 18-24. */
        fun of(hour: Int): DayPart = entries.filter { hour >= it.fromHour }.maxBy { it.fromHour }
    }
}

/** The release year (tag `year`) listened to most, its listens and up to [YearHighlights.FEW] of its tracks. */
data class ReleaseYearHighlight(
    val year: Int,
    val plays: Int,
    val tracks: List<SummaryTrack>,
)

/** Listens in each part of the day (every part is there, maybe with 0) and the part with the most of them. */
data class DayPartsHighlight(
    val top: DayPart,
    val plays: Map<DayPart, Int>,
)

/** The longest run of days in a row with a counted listen, from [first] to [last] inclusive. */
data class StreakHighlight(
    val days: Int,
    val first: LocalDate,
    val last: LocalDate,
)

/** The track played most times in one day; [track] holds the listens of that day. */
data class DayRecordHighlight(
    val track: SummaryTrack,
    val date: LocalDate,
)

/** Artists first listened to in the period: how many and up to [YearHighlights.FEW] of them by listens. */
data class NewArtistsHighlight(
    val count: Int,
    val top: List<SummaryArtist>,
)

/** Time played in each month of the period, in calendar order, and the month with the most of it. */
data class MonthsHighlight(
    val top: YearMonth,
    val playedMs: List<Pair<YearMonth, Long>>,
)

/**
 * The extra slides of a year summary (task 2.6.8), from the data the app already keeps. A slide without enough data
 * is null: [releaseYear] without a listened track with a year, [streak] under 2 days, [dayRecord] under 2 listens
 * of a track in a day, [newArtists] without any listen before the period, [months] with listens in one month only.
 */
data class YearHighlights(
    val releaseYear: ReleaseYearHighlight?,
    val dayParts: DayPartsHighlight,
    val streak: StreakHighlight?,
    val dayRecord: DayRecordHighlight?,
    val newArtists: NewArtistsHighlight?,
    val months: MonthsHighlight?,
) {
    companion object {
        /** Entries on a slide that names a few of them. */
        const val FEW = 3
    }
}

/** Period summaries over the listen history. Implemented in `core:stats`. */
interface SummaryRepository {
    /** The summary of [period]; null when nothing was listened to in it. */
    suspend fun summary(period: CalendarPeriod): PeriodSummary?

    /** Whether [period] has any counted listen; follows new listens. */
    fun hasListens(period: CalendarPeriod): Flow<Boolean>
}
