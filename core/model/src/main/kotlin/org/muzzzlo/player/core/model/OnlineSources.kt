package org.muzzzlo.player.core.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/**
 * The online services the user can turn on in "Network" (task 2.8.7, `docs/decisions/019-network-sources.md`). All
 * are off after installation; a request goes out only when the user presses a network button. The check for updates
 * has its own switch ([UpdateCheckStore]).
 */
enum class OnlineSource {
    /** Tags of a track or an album from MusicBrainz, covers from the Cover Art Archive (tasks 2.8.8, 2.8.9). */
    MUSICBRAINZ,

    /** Lyrics from lrclib.net (task 2.8.10). */
    LRCLIB,
}

/**
 * Which [OnlineSource]s the user turned on. Kept on this device only, not in the backup, as the consent to the
 * check for updates: a consent belongs to the device it was given on.
 */
interface OnlineSourceSwitches {
    val enabled: Flow<Set<OnlineSource>>

    suspend fun setEnabled(
        source: OnlineSource,
        enabled: Boolean,
    )
}

/**
 * A network button of a screen (task 2.8.7): with the source on, the action runs at once; with it off, [asking]
 * names the source and the screen shows the window "Turn on?" with what is sent. "Turn on" switches the source on
 * and runs the action; closing the window means "no" and nothing is sent.
 */
class ConsentGate(
    private val switches: OnlineSourceSwitches,
) {
    private val askingNow = MutableStateFlow<OnlineSource?>(null)
    private var waiting: (suspend () -> Unit)? = null

    /** The source the window asks about, null while no window is shown. */
    val asking: StateFlow<OnlineSource?> = askingNow.asStateFlow()

    /** Runs [action] if [source] is on, otherwise asks first. */
    suspend fun run(
        source: OnlineSource,
        action: suspend () -> Unit,
    ) {
        if (source in switches.enabled.first()) {
            action()
        } else {
            waiting = action
            askingNow.value = source
        }
    }

    /** The answer of the window; closing it counts as `false`. */
    suspend fun answer(agreed: Boolean) {
        val source = askingNow.value ?: return
        val action = waiting
        askingNow.value = null
        waiting = null
        if (agreed) {
            switches.setEnabled(source, true)
            action?.invoke()
        }
    }
}
