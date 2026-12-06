package org.muzzzlo.player.core.playback

import androidx.media3.common.PlaybackParameters
import org.muzzzlo.player.core.model.SoundSettings

/**
 * The speed and pitch ExoPlayer plays [this] tuning and speed at (task 2.7.1); [PlaybackParameters.DEFAULT] at 1× and
 * 440 Hz.
 */
internal fun SoundSettings.toPlaybackParameters(): PlaybackParameters = PlaybackParameters(speed, pitch)
