package org.muzzzlo.player.core.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.AccentRepository
import org.muzzzlo.player.core.model.CoverRepository
import org.muzzzlo.player.core.model.NowPlayingWidget
import org.muzzzlo.player.core.model.PlayerSnapshot
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.core.model.WidgetState
import org.muzzzlo.player.core.model.WidgetStates

/**
 * Keeps the home screen widget in step with the player (task 2.8.6): a new track, play and pause, a seek and a change
 * of the dynamic accent setting redraw it. There is no timer, so the progress bar of the large layout moves only on
 * such events. The cover and the accent are looked up once per track.
 */
internal class WidgetDriver(
    private val player: Player,
    private val settings: SettingsRepository,
    private val accents: AccentRepository,
    private val covers: CoverRepository,
    private val widget: NowPlayingWidget,
    private val scope: CoroutineScope,
) : Player.Listener {
    private val snapshots = MutableStateFlow(PlayerSnapshot())
    private var job: Job? = null
    private var last: WidgetState = WidgetState.NothingPlaying
    private var looked: Looked? = null

    fun start() {
        player.addListener(this)
        publish()
        job =
            scope.launch {
                val dynamicAccent = settings.settings.map { it.dynamicAccent }.distinctUntilChanged()
                combine(snapshots, dynamicAccent, ::Pair).collectLatest { (snapshot, dynamic) ->
                    val lookup = lookupFor(snapshot.trackId)
                    val state = WidgetStates.of(snapshot, dynamic, lookup?.accent, lookup?.cover)
                    last = state
                    widget.show(state)
                }
            }
    }

    /**
     * Stops following the player and leaves the last track on the widget, paused: the play button then resumes
     * the saved queue ([resumedQueue]). The redraw runs in its own scope, the service scope is about to be cancelled.
     */
    fun stop() {
        player.removeListener(this)
        job?.cancel()
        job = null
        val stopped = WidgetStates.stopped(last)
        CoroutineScope(Dispatchers.IO).launch { widget.show(stopped) }
    }

    override fun onEvents(
        player: Player,
        events: Player.Events,
    ) {
        if (REDRAW_EVENTS.any(events::contains)) publish()
    }

    private fun publish() {
        snapshots.value = snapshotOf(player)
    }

    private suspend fun lookupFor(trackId: Long?): Looked? {
        if (trackId == null) return null
        looked?.takeIf { it.trackId == trackId }?.let { return it }
        val fresh = Looked(trackId, accents.accentOf(trackId), covers.largeTrackCover(trackId))
        looked = fresh
        return fresh
    }

    /** The cover and accent of one track, so a pause does not read them again. */
    private data class Looked(val trackId: Long, val accent: Int?, val cover: String?)

    private companion object {
        val REDRAW_EVENTS =
            intArrayOf(
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_POSITION_DISCONTINUITY,
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_TIMELINE_CHANGED,
            )
    }
}

/** What the widget needs to know about the current track of [player]. */
internal fun snapshotOf(player: Player): PlayerSnapshot {
    val track = player.currentMediaItem?.toTrack() ?: return PlayerSnapshot()
    val playerDuration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
    return PlayerSnapshot(
        trackId = track.id,
        title = track.title,
        artists = track.artistsText,
        isPlaying = player.isPlaying,
        positionMs = player.currentPosition,
        durationMs = playerDuration ?: track.durationMs,
    )
}
