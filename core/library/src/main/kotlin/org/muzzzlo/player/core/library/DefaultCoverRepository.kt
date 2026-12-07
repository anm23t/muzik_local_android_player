package org.muzzzlo.player.core.library

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.database.dao.LibraryDao
import org.muzzzlo.player.core.database.entity.TrackEntity
import org.muzzzlo.player.core.model.CoverRepository
import org.muzzzlo.player.core.model.DispatcherProvider
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [CoverRepository] over two [CoverDiskCache]s in the app's cache folder: the small covers ([CoverSize.SMALL]),
 * limited to [CACHE_LIMIT_BYTES], and the big player's ([CoverSize.LARGE], task 2.7.17), limited to
 * [LARGE_CACHE_LIMIT_BYTES], so the big pictures never push the small ones out.
 *
 * The cache key comes from the track row alone ([coverKey]), so a hit costs one database lookup and no file access.
 * An album without a cover in its tags may use the picture of its folder instead ([folderCoverOf]).
 * A miss reads the picture from the file and cuts the thumbnail; misses are made one at a time, which keeps memory
 * low while a list of new covers is scrolled and makes two requests for the same cover read the file once.
 */
@Singleton
internal class DefaultCoverRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val dao: LibraryDao,
        private val files: TrackFiles,
        private val thumbnailer: CoverThumbnailer,
        private val dispatchers: DispatcherProvider,
    ) : CoverRepository {
        private val cache = CoverDiskCache(File(context.cacheDir, FOLDER), CACHE_LIMIT_BYTES)
        private val largeCache = CoverDiskCache(File(context.cacheDir, LARGE_FOLDER), LARGE_CACHE_LIMIT_BYTES)
        private val missLock = Mutex()

        override suspend fun trackCover(trackId: Long): String? = trackCoverAt(trackId, CoverSize.SMALL)

        override suspend fun largeTrackCover(trackId: Long): String? = trackCoverAt(trackId, CoverSize.LARGE)

        private suspend fun trackCoverAt(
            trackId: Long,
            size: CoverSize,
        ): String? =
            withContext(dispatchers.io) {
                val track = dao.tracksByIds(listOf(trackId)).singleOrNull() ?: return@withContext null
                // A track without a picture of its own shows the folder cover of its album, if that has one.
                if (track.hasCover) coverOf(track, size) else track.albumId?.let { folderCoverOf(it, size) }
            }

        override suspend fun albumCover(albumId: Long): String? =
            withContext(dispatchers.io) {
                val track = dao.firstCoverTrackOfAlbum(albumId)
                if (track != null) coverOf(track, CoverSize.SMALL) else folderCoverOf(albumId, CoverSize.SMALL)
            }

        /** Drops the thumbnail of the track's own picture (task 2.0.6); the folder cover of the album stays. */
        suspend fun forgetTrack(trackId: Long) =
            withContext(dispatchers.io) {
                val track = dao.tracksByIds(listOf(trackId)).singleOrNull() ?: return@withContext
                for (size in CoverSize.entries) {
                    cacheOf(size).remove(coverKey(track.uri, track.dateModified, track.fileSize, size.side))
                }
            }

        private suspend fun coverOf(
            track: TrackEntity,
            size: CoverSize,
        ): String? {
            if (!track.hasCover) return null
            return cached(size, coverKey(track.uri, track.dateModified, track.fileSize, size.side)) {
                files.find(track.id)?.let { files.readCover(it) }?.data
            }
        }

        /**
         * The picture lying next to the tracks of the album (task 2.0.5), set by [FolderCoverIndexer]. Its key comes
         * from the picture's URI and stamp, so a replaced picture gets a new thumbnail.
         */
        private suspend fun folderCoverOf(
            albumId: Long,
            size: CoverSize,
        ): String? {
            val cover = dao.albumFolderCover(albumId) ?: return null
            val uri = cover.uri ?: return null
            return cached(size, coverKey(uri, cover.modified, null, size.side)) {
                runCatching { context.contentResolver.openInputStream(Uri.parse(uri))?.use { it.readBytes() } }
                    .getOrNull()
            }
        }

        /** The thumbnail of [size] under [key], cut from the bytes of [picture] on a miss. */
        private suspend fun cached(
            size: CoverSize,
            key: String,
            picture: suspend () -> ByteArray?,
        ): String? {
            val cache = cacheOf(size)
            cache.get(key)?.let { return it.absolutePath }
            return missLock.withLock {
                // Another request may have made it while this one waited.
                cache.get(key)?.let { return@withLock it.absolutePath }
                val data = picture() ?: return@withLock null
                val thumbnail =
                    runCatching { thumbnailer.thumbnail(data, size.side) }.getOrNull() ?: return@withLock null
                cache.put(key, thumbnail).absolutePath
            }
        }

        private fun cacheOf(size: CoverSize): CoverDiskCache =
            when (size) {
                CoverSize.SMALL -> cache
                CoverSize.LARGE -> largeCache
            }

        private companion object {
            const val FOLDER = "covers"

            /** 64 MB: about 1500 covers of 512 px. */
            const val CACHE_LIMIT_BYTES = 64L * 1024 * 1024

            const val LARGE_FOLDER = "covers_large"

            /** 32 MB: about 200 covers of 1024 px, the tracks played lately. */
            const val LARGE_CACHE_LIMIT_BYTES = 32L * 1024 * 1024
        }
    }

/** The two sizes covers are cut at (task 2.7.17): [side] is the longer side in pixels. */
internal enum class CoverSize(val side: Int) {
    /** Lists, cards, the mini player; also the source of the accent and the live background. */
    SMALL(CoverThumbnailer.MAX_SIDE),

    /** The cover of the big player. */
    LARGE(CoverThumbnailer.LARGE_SIDE),
}
