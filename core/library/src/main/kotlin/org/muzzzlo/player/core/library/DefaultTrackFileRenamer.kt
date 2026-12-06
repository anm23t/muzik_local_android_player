package org.muzzzlo.player.core.library

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.LyricsFileType
import org.muzzzlo.player.core.model.RenameOutcome
import org.muzzzlo.player.core.model.TrackFileInfo
import org.muzzzlo.player.core.model.TrackFileRenamer
import org.muzzzlo.player.core.model.TrashRules
import java.io.File
import javax.inject.Inject

/**
 * [TrackFileRenamer] over the media store (task 2.7.9). Android 10 and newer rename by changing `DISPLAY_NAME` of
 * the media store row, which the system carries out on the file; the user's consent is the same as for a tag write
 * (`MediaStore.createWriteRequest` on 11+, the recoverable exception on 10). Android 8–9 rename the file by its path
 * and tell the media store the new path. Lyrics files go along through [DefaultLyricsFileStore]'s folders.
 */
internal class DefaultTrackFileRenamer
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val files: TrackFiles,
        private val lyricsFolders: LyricsFolders,
        private val dispatchers: DispatcherProvider,
    ) : TrackFileRenamer {
        override suspend fun fileOf(trackId: Long): TrackFileInfo? =
            withContext(dispatchers.io) {
                val file = files.find(trackId) ?: return@withContext null
                val name = file.displayName ?: return@withContext null
                val folder = file.relativePath ?: pathOf(file.uri)?.let { File(it).parent?.plus('/') }
                folder?.let { TrackFileInfo(file.uri, name, it) }
            }

        override suspend fun namesIn(folders: Set<String>): Map<String, Set<String>> =
            withContext(dispatchers.io) { folders.associateWith(::namesInFolder) }

        override suspend fun rename(
            trackId: Long,
            newName: String,
        ): RenameOutcome =
            withContext(dispatchers.io) {
                val file = files.find(trackId) ?: return@withContext RenameOutcome.FAILED
                val oldName = file.displayName ?: return@withContext RenameOutcome.FAILED
                val outcome =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        renameInMediaStore(Uri.parse(file.uri), newName)
                    } else {
                        renameByPath(Uri.parse(file.uri), newName)
                    }
                if (outcome == RenameOutcome.RENAMED) {
                    renameLyrics(file, oldName, newName)
                    files.find(trackId)?.let { files.reindex(it) }
                }
                outcome
            }

        @Suppress("SwallowedException")
        private fun renameInMediaStore(
            uri: Uri,
            newName: String,
        ): RenameOutcome {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, newName) }
            return try {
                if (context.contentResolver.update(uri, values, null, null) > 0) {
                    RenameOutcome.RENAMED
                } else {
                    RenameOutcome.FAILED
                }
            } catch (e: SecurityException) {
                // Android 10 throws the recoverable kind, 11+ a plain one until the user allowed the write.
                RenameOutcome.NEEDS_PERMISSION
            } catch (e: IllegalStateException) {
                // The provider refuses a name that is taken.
                RenameOutcome.FAILED
            }
        }

        @Suppress("DEPRECATION")
        private fun renameByPath(
            uri: Uri,
            newName: String,
        ): RenameOutcome {
            val source = pathOf(uri.toString())?.let(::File)
            val target = source?.let { File(it.parentFile, newName) }
            val free = target != null && (!target.exists() || target.path.equals(source.path, ignoreCase = true))
            val moved = free && runCatching { checkNotNull(source).renameTo(checkNotNull(target)) }.getOrDefault(false)
            if (!moved) return RenameOutcome.FAILED
            val values =
                ContentValues().apply {
                    put(MediaStore.MediaColumns.DATA, checkNotNull(target).path)
                    put(MediaStore.MediaColumns.DISPLAY_NAME, newName)
                }
            runCatching { context.contentResolver.update(uri, values, null, null) }
            return RenameOutcome.RENAMED
        }

        /** The `.lrc` and `.ttml` of the old name get the new one, where the app may write the folder. */
        private suspend fun renameLyrics(
            file: ScannedFile,
            oldName: String,
            newName: String,
        ) {
            val folder = lyricsFolders.writableFolderOf(file) ?: return
            LyricsFileType.entries.forEach { type ->
                val from = TrashRules.lyricsFileName(oldName, type.extension)
                val to = TrashRules.lyricsFileName(newName, type.extension)
                if (from != to && folder.read(from) != null && folder.read(to) == null) folder.rename(from, to)
            }
        }

        private fun namesInFolder(folder: String): Set<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val names = mutableSetOf<String>()
                runCatching {
                    context.contentResolver.query(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                        "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                        arrayOf(folder),
                        null,
                    )?.use { cursor -> while (cursor.moveToNext()) cursor.getString(0)?.let(names::add) }
                }
                names
            } else {
                File(folder).list()?.toSet().orEmpty()
            }

        @Suppress("DEPRECATION")
        private fun pathOf(uri: String): String? =
            runCatching {
                context.contentResolver
                    .query(Uri.parse(uri), arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull()
    }
