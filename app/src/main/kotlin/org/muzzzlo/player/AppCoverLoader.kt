package org.muzzzlo.player

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.designsystem.component.CoverLoader
import org.muzzzlo.player.core.designsystem.component.CoverSource
import org.muzzzlo.player.core.model.CoverRepository
import org.muzzzlo.player.core.model.DispatcherProvider
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gives the screens decoded covers: the file comes from [CoverRepository], the decoded bitmaps are kept in memory
 * in a small LRU so scrolling a list back does not decode them again. Memory entries are keyed by file path, and
 * the path changes when the cover's file changes, so a stale bitmap is never shown. The big player's covers
 * ([CoverSource.LargeTrack], task 2.7.17) are four times heavier and get an LRU of their own, so they never push the
 * small ones out.
 */
@Singleton
class AppCoverLoader
    @Inject
    constructor(
        private val covers: CoverRepository,
        private val dispatchers: DispatcherProvider,
    ) : CoverLoader {
        // Sized in kilobytes: an eighth of the Java heap limit would be too greedy for 256 px thumbnails.
        private val memory = bitmapCache(MEMORY_KB)
        private val largeMemory = bitmapCache(LARGE_MEMORY_KB)

        /** The last bitmap of each recent source, for [cached]; the bitmaps are shared with [memory]. */
        private val lastBySource = LruCache<CoverSource, ImageBitmap>(RECENT_SOURCES)

        /** The last bitmap of [source]; for a big player cover not loaded yet, the small cover of the same track. */
        override fun cached(source: CoverSource): ImageBitmap? =
            lastBySource.get(source)
                ?: (source as? CoverSource.LargeTrack)?.let { lastBySource.get(CoverSource.Track(it.id)) }

        override suspend fun load(source: CoverSource): ImageBitmap? {
            val path =
                when (source) {
                    is CoverSource.Track -> covers.trackCover(source.id)
                    is CoverSource.LargeTrack -> covers.largeTrackCover(source.id)
                    is CoverSource.Album -> covers.albumCover(source.id)
                    // A picked picture is already a small file; it only goes through the memory cache.
                    is CoverSource.File -> source.path
                    // Drawn by CoverImage itself, there is nothing to load.
                    is CoverSource.Gradient -> null
                } ?: return null
            val cache = if (source is CoverSource.LargeTrack) largeMemory else memory
            val bitmap = cache.get(path) ?: decode(path)?.also { cache.put(path, it) }
            bitmap?.let { lastBySource.put(source, it) }
            return bitmap
        }

        private suspend fun decode(path: String): ImageBitmap? =
            withContext(dispatchers.io) { BitmapFactory.decodeFile(path)?.asImageBitmap() }

        private fun bitmapCache(kilobytes: Int) =
            object : LruCache<String, ImageBitmap>(kilobytes) {
                override fun sizeOf(
                    key: String,
                    value: ImageBitmap,
                ): Int = value.width * value.height * BYTES_PER_PIXEL / BYTES_IN_KB
            }

        private companion object {
            /** 16 MB: about 16 covers of 512 px. */
            const val MEMORY_KB = 16 * 1024

            /** 12 MB: three covers of 1024 px, the current track and its neighbours. */
            const val LARGE_MEMORY_KB = 12 * 1024
            const val BYTES_PER_PIXEL = 4
            const val BYTES_IN_KB = 1024
            const val RECENT_SOURCES = 64
        }
    }
