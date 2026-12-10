package org.muzzzlo.player.core.designsystem.component

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The way from the tracks picked in a list to the screen "Find lyrics" (task 2.8.10). The app module provides one for
 * every screen through [LocalLyricsBatch], like [LocalLyricsSync].
 */
fun interface LyricsBatchEntry {
    fun open(trackIds: List<Long>)
}

/** The [LyricsBatchEntry] of the app; without one the picked tracks have no "Find lyrics". */
val LocalLyricsBatch = staticCompositionLocalOf<LyricsBatchEntry?> { null }
