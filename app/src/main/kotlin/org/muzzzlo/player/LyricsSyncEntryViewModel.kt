package org.muzzzlo.player

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import org.muzzzlo.player.core.model.LyricsRepository
import javax.inject.Inject

/** Tells the track menu whether a track has lyrics to synchronise (task 2.7.7). */
@HiltViewModel
class LyricsSyncEntryViewModel
    @Inject
    constructor(
        private val lyrics: LyricsRepository,
    ) : ViewModel() {
        /** True when [trackId] has lyrics in its tag or in a lyrics file next to it. */
        suspend fun hasLyrics(trackId: Long): Boolean = lyrics.lyricsOf(trackId) != null
    }
