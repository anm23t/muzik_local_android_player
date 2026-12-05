package org.muzzzlo.player.core.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import org.muzzzlo.player.core.model.TransientFocusAction

/** What the player does when another app takes or gives back the audio focus. */
internal enum class FocusChange {
    /** The focus is back: full volume, resume after a pause for [PAUSE]. */
    GAIN,

    /** Another app took the focus for good: pause. */
    LOSS,

    /** Another app took the focus for a while (a call, navigation): pause and resume on [GAIN]. */
    PAUSE,

    /** Another app plays a short sound over ours: lower the volume until [GAIN]. */
    DUCK,
}

/** Maps an `AudioManager.AUDIOFOCUS_*` change to what the player does; null for values it ignores. */
internal fun focusChangeOf(change: Int): FocusChange? =
    when (change) {
        AudioManager.AUDIOFOCUS_GAIN -> FocusChange.GAIN
        AudioManager.AUDIOFOCUS_LOSS -> FocusChange.LOSS
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> FocusChange.PAUSE
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> FocusChange.DUCK
        else -> null
    }

/** What the player does for this change under the user's choice for short sounds: a duck may become a pause. */
internal fun FocusChange.under(action: TransientFocusAction): FocusChange =
    if (this == FocusChange.DUCK && action == TransientFocusAction.PAUSE) FocusChange.PAUSE else this

/** What a Play press gets from the audio focus. */
internal enum class FocusAnswer {
    /** The player may play; a pause that waited for the focus is over. */
    GRANTED,

    /** Refused: the player stays paused. */
    REFUSED,

    /** Refused while a pause waits for the focus: nothing changes, `AUDIOFOCUS_GAIN` may still end it. */
    KEEP_WAITING,
}

/**
 * Whether the player holds the focus, over the system calls [ask] (true when granted) and [giveBack].
 *
 * A held focus is not asked for twice, except while a pause waits for it: the promised `AUDIOFOCUS_GAIN` may never
 * come, so a Play press must be able to take the focus back (task 2.6.3).
 */
internal class FocusHold(
    private val ask: () -> Boolean,
    private val giveBack: () -> Unit,
) {
    private var held = false

    /** A Play press; [waiting] while the playback waits out a short loss of the focus. */
    fun play(waiting: Boolean): FocusAnswer {
        if (held && !waiting) return FocusAnswer.GRANTED
        if (ask()) {
            held = true
            return FocusAnswer.GRANTED
        }
        return if (waiting) FocusAnswer.KEEP_WAITING else FocusAnswer.REFUSED
    }

    /** Gives the focus back, if held. */
    fun abandon() {
        if (!held) return
        giveBack()
        held = false
    }
}

/**
 * Audio focus of the whole player. The two decks of [CrossfadePlayer] run without their own focus handling,
 * otherwise each request of one deck would take the focus from the other (docs/decisions/011-crossfade.md).
 * Changes arrive on [handler].
 */
internal class AudioFocus(
    context: Context,
    handler: Handler,
    private val onChange: (FocusChange) -> Unit,
) {
    private val audioManager = checkNotNull(context.getSystemService(AudioManager::class.java))
    private val request =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener({ change -> focusChangeOf(change)?.let(onChange) }, handler)
            .build()
    private val hold =
        FocusHold(
            ask = { audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED },
            giveBack = { audioManager.abandonAudioFocusRequest(request) },
        )

    /** Asks for the focus on a Play press, see [FocusHold.play]. */
    fun play(waiting: Boolean): FocusAnswer = hold.play(waiting)

    /** Gives the focus back, if held. */
    fun abandon() = hold.abandon()
}
