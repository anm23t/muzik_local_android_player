package org.muzzzlo.player.core.designsystem.component

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The way from the track menu to the screen of manual lyrics sync (task 2.7.7). The app module provides one for every
 * screen through [LocalLyricsSync], like [LocalTrackDeleter].
 */
interface LyricsSyncEntry {
    /** True when the track has lyrics to synchronise; the menu shows "Sync lyrics" only then. */
    suspend fun canSync(trackId: Long): Boolean

    /** Opens the sync screen of the track. */
    fun open(trackId: Long)
}

/** The [LyricsSyncEntry] of the app; without one the track menu has no "Sync lyrics". */
val LocalLyricsSync = staticCompositionLocalOf<LyricsSyncEntry?> { null }
