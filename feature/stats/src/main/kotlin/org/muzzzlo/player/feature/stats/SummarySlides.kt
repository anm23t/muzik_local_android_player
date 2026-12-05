package org.muzzzlo.player.feature.stats

import org.muzzzlo.player.core.model.CalendarPeriod
import org.muzzzlo.player.core.model.PeriodSummary
import kotlin.math.roundToInt

/** One slide of a period summary (tasks 2.5.12, 2.6.8), in the order they are shown. */
enum class SummarySlide(val key: String) {
    /** The name of the period, the different tracks and the minutes. */
    COVER("cover"),
    TRACKS("tracks"),

    /** A year only: the track played most times in one day. */
    DAY_RECORD("day"),
    ALBUMS("albums"),

    /** A year only: the release year listened to most. */
    RELEASE_YEAR("release-year"),
    ARTISTS("artists"),

    /** A year only: artists heard for the first time. */
    NEW_ARTISTS("new-artists"),

    /** A year only: the month with the most time and the time of every month. */
    MONTHS("months"),

    /** A year only: listens by the part of the day. */
    DAY_PARTS("day-parts"),

    /** A year only: the longest run of days with music. */
    STREAK("streak"),

    /** The top track, album and artist, the minutes and the favorite genre. */
    FINAL("final"),
}

/**
 * The slides of [summary] in the order of [SummarySlide]: a top without entries and a slide of a year without enough
 * data are left out, the cover and the final slide are always there.
 */
fun slidesOf(summary: PeriodSummary): List<SummarySlide> {
    val highlights = summary.highlights
    return SummarySlide.entries.filter { slide ->
        when (slide) {
            SummarySlide.COVER, SummarySlide.FINAL -> true
            SummarySlide.TRACKS -> summary.tracks.isNotEmpty()
            SummarySlide.ALBUMS -> summary.albums.isNotEmpty()
            SummarySlide.ARTISTS -> summary.artists.isNotEmpty()
            SummarySlide.DAY_RECORD -> highlights?.dayRecord != null
            SummarySlide.RELEASE_YEAR -> highlights?.releaseYear != null
            SummarySlide.NEW_ARTISTS -> highlights?.newArtists != null
            SummarySlide.MONTHS -> highlights?.months != null
            SummarySlide.DAY_PARTS -> highlights != null
            SummarySlide.STREAK -> highlights?.streak != null
        }
    }
}

/**
 * The picture "Share" makes of one slide (task 2.6.6): the screen as it is, the live background with the effect and
 * the slide in its place, without the progress segments and the buttons; [WIDTH] wide and as tall as the
 * proportions of the screen ask.
 */
object ShareImage {
    const val WIDTH = 1080

    /** The folder in the cache that the file provider serves (`res/xml/summary_share_paths.xml`). */
    const val FOLDER = "summary"

    /** "wuzzzik-month-2026-11-tracks.png": the period and the slide, letters, digits and dashes only. */
    fun fileName(
        period: CalendarPeriod,
        slide: SummarySlide,
    ): String {
        val periodPart = period.key.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        return "wuzzzik-$periodPart-${slide.key}.png"
    }

    /** The height of the picture of a screen of [screenWidth] x [screenHeight] pixels. */
    fun heightFor(
        screenWidth: Int,
        screenHeight: Int,
    ): Int = (WIDTH.toFloat() * screenHeight / screenWidth).roundToInt()

    /** Where the slide captured at [slide] (in pixels of a screen [screenWidth] wide) goes in the picture. */
    fun place(
        slide: FitRect,
        screenWidth: Int,
    ): FitRect {
        val scale = WIDTH.toFloat() / screenWidth
        return FitRect(slide.left * scale, slide.top * scale, slide.width * scale, slide.height * scale)
    }
}

/** A rectangle in pixels. */
data class FitRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)
