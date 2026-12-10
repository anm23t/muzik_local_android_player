package org.muzzzlo.player.core.model

/**
 * What the home screen widget shows (task 2.8.6). The playback service builds it from the player and hands it to
 * [NowPlayingWidget]; the widget itself is drawn in `app` with `RemoteViews`.
 *
 * @property track the playing track; null shows "Nothing playing", and a tap opens the app.
 * @property accentArgb the accent of the cover of the track as ARGB; null means the default red (no cover accent or
 *   the dynamic accent is off, decision 9).
 */
data class WidgetState(
    val track: WidgetTrack? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val accentArgb: Int? = null,
) {
    /** How far the track has played, 0 to [PROGRESS_MAX]; 0 when the length is unknown. */
    val progress: Int
        get() =
            if (durationMs <= 0) {
                0
            } else {
                (positionMs.coerceIn(0, durationMs) * PROGRESS_MAX / durationMs).toInt()
            }

    companion object {
        /** Steps of the progress bar of the large layout. */
        const val PROGRESS_MAX = 1000

        /** No track: the widget says "Nothing playing". */
        val NothingPlaying = WidgetState()
    }
}

/**
 * The track part of [WidgetState].
 *
 * @property coverPath the cached cover picture, null when the track has none.
 */
data class WidgetTrack(
    val id: Long,
    val title: String,
    val artists: String,
    val coverPath: String?,
)

/**
 * What the player says about the current track, read in the playback service (task 2.8.6).
 *
 * @property trackId null when the queue is empty.
 */
data class PlayerSnapshot(
    val trackId: Long? = null,
    val title: String = "",
    val artists: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
)

/** Turns the player and the looked up cover and accent into what the widget shows (task 2.8.6). */
object WidgetStates {
    /**
     * @param dynamicAccent the setting "Dynamic accent"; off always gives the default red.
     * @param coverAccent the accent of the cover of the track, null when the cover gives none.
     * @param coverPath the cached cover of the track.
     */
    fun of(
        player: PlayerSnapshot,
        dynamicAccent: Boolean,
        coverAccent: Int?,
        coverPath: String?,
    ): WidgetState {
        val id = player.trackId ?: return WidgetState.NothingPlaying
        return WidgetState(
            track = WidgetTrack(id, player.title, player.artists, coverPath),
            isPlaying = player.isPlaying,
            positionMs = player.positionMs,
            durationMs = player.durationMs,
            accentArgb = coverAccent.takeIf { dynamicAccent },
        )
    }

    /** The state to keep once the service is gone: the same track, paused. */
    fun stopped(last: WidgetState): WidgetState = last.copy(isPlaying = false)
}

/** The layouts of the widget (task 2.8.6). */
enum class WidgetLayout {
    /** 4×1: small cover, title, artists, previous / play / next. */
    COMPACT,

    /** 4×2: large cover beside the texts and a progress bar without seeking. */
    LARGE,

    /** Three cells and taller: the cover above the texts takes the height left by them. */
    TALL,
}

/** Which layout fits a widget of a size. */
object WidgetLayouts {
    /**
     * From this height in dp the large layout is used: two cells of a launcher are about 110 dp, one cell about
     * 40 to 80 dp.
     */
    const val LARGE_MIN_HEIGHT_DP = 100

    /** From this height the cover above the texts is bigger than the one beside them: three cells, about 250 dp. */
    const val TALL_MIN_HEIGHT_DP = 220

    fun forHeight(heightDp: Int): WidgetLayout =
        when {
            heightDp >= TALL_MIN_HEIGHT_DP -> WidgetLayout.TALL
            heightDp >= LARGE_MIN_HEIGHT_DP -> WidgetLayout.LARGE
            else -> WidgetLayout.COMPACT
        }
}

/**
 * The home screen widget (task 2.8.6), drawn in `app`. The playback service calls [show] when the track, the pause
 * state or the accent changes; there are no timers.
 */
interface NowPlayingWidget {
    /** Draws [state] on every placed widget; does nothing when none is placed. Runs off the main thread. */
    suspend fun show(state: WidgetState)
}
