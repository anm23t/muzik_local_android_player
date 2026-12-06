package org.muzzzlo.player.core.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.LyricsFileResult
import org.muzzzlo.player.core.model.LyricsFileStore
import org.muzzzlo.player.core.model.LyricsFileType
import org.muzzzlo.player.core.model.SafeTextReplace
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.core.model.TextFolder
import org.muzzzlo.player.core.model.TrashRules
import java.io.File
import javax.inject.Inject

/**
 * [LyricsFileStore] over the same places [DefaultLyricsRepository] reads from (task 2.7.6): on Android 10 and newer
 * the folder tree the user opened as "Lyrics files", which now has to carry the right to write; on Android 8–9 the
 * folder of the audio file by its path, with the storage permission the tag writer already asks for.
 */
internal class DefaultLyricsFileStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val files: TrackFiles,
        private val folders: LyricsFolders,
        private val settings: SettingsRepository,
        private val dispatchers: DispatcherProvider,
    ) : LyricsFileStore {
        override suspend fun replace(
            trackId: Long,
            type: LyricsFileType,
            text: String,
        ): LyricsFileResult =
            withContext(dispatchers.io) {
                val file = files.find(trackId) ?: return@withContext LyricsFileResult.Failed(restored = true)
                val name =
                    file.displayName?.let { TrashRules.lyricsFileName(it, type.extension) }
                        ?: return@withContext LyricsFileResult.Failed(restored = true)
                val folder = folders.writableFolderOf(file) ?: return@withContext LyricsFileResult.NeedsFolderAccess
                runCatching { SafeTextReplace.replace(folder, name, text) }
                    .getOrElse { LyricsFileResult.Failed(restored = false) }
            }

        override suspend fun grantFolder(treeUri: String) {
            withContext(dispatchers.io) {
                val uri = Uri.parse(treeUri)
                val resolver = context.contentResolver
                val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                val readOnly = Intent.FLAG_GRANT_READ_URI_PERMISSION
                runCatching { resolver.takePersistableUriPermission(uri, readWrite) }
                    .recoverCatching { resolver.takePersistableUriPermission(uri, readOnly) }
            }
            settings.setLyricsFolder(treeUri)
        }
    }

/**
 * The folder of lyrics files next to a track that the app may write (tasks 2.7.6 and 2.7.9): on Android 10 and newer
 * inside the "Lyrics files" tree with a persisted write permission, on 8–9 the folder of the audio file by its path.
 */
internal class LyricsFolders
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val settings: SettingsRepository,
    ) {
        /** The folder, null when the app may not write lyrics files there. */
        suspend fun writableFolderOf(file: ScannedFile): TextFolder? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return pathFolderOf(file.uri)
            val tree = settings.settings.first().lyricsFolder?.let(Uri::parse)
            val relativePath = file.relativePath
            if (tree == null || relativePath == null || !canWrite(tree)) return null
            val treeId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull()
            // The folder of the track must lie inside the tree; the file name only completes the id.
            val inside = treeId != null && lrcDocumentId(treeId, relativePath, "x") != null
            return if (inside) TreeTextFolder(context, tree, checkNotNull(treeId), relativePath) else null
        }

        private fun canWrite(tree: Uri): Boolean =
            context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }

        @Suppress("DEPRECATION")
        private fun pathFolderOf(audioUri: String): TextFolder? {
            val path =
                runCatching {
                    context.contentResolver
                        .query(Uri.parse(audioUri), arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                }.getOrNull() ?: return null
            return File(path).parentFile?.let(::FileTextFolder)
        }
    }

/** A folder of the file system (Android 8–9). */
internal class FileTextFolder(
    private val dir: File,
) : TextFolder {
    override fun read(name: String): String? =
        runCatching { File(dir, name).takeIf { it.isFile }?.readText() }.getOrNull()

    override fun write(
        name: String,
        text: String,
    ): Boolean = runCatching { File(dir, name).writeText(text) }.isSuccess

    override fun delete(name: String): Boolean = File(dir, name).let { !it.exists() || it.delete() }

    override fun rename(
        from: String,
        to: String,
    ): Boolean = runCatching { File(dir, from).renameTo(File(dir, to)) }.getOrDefault(false)
}

/**
 * A folder inside a tree of the system storage provider opened by the user (Android 10+). Documents are found by
 * their ids `volume:path/name` ([lrcDocumentId]); a missing one is created in the folder.
 */
internal class TreeTextFolder(
    private val context: Context,
    private val tree: Uri,
    private val treeId: String,
    private val relativePath: String,
) : TextFolder {
    private val resolver get() = context.contentResolver

    private fun uriOf(name: String): Uri? =
        lrcDocumentId(treeId, relativePath, name)?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it) }

    override fun read(name: String): String? {
        val uri = uriOf(name) ?: return null
        return runCatching {
            resolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        }.getOrNull()
    }

    override fun write(
        name: String,
        text: String,
    ): Boolean {
        val existing = uriOf(name)?.takeIf { exists(it) }
        val target = existing ?: create(name) ?: return false
        return runCatching {
            resolver.openOutputStream(target, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
        }.getOrDefault(false)
    }

    override fun delete(name: String): Boolean {
        val uri = uriOf(name) ?: return true
        if (!exists(uri)) return true
        return runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)
    }

    override fun rename(
        from: String,
        to: String,
    ): Boolean {
        val uri = uriOf(from)?.takeIf { exists(it) } ?: return false
        return runCatching { DocumentsContract.renameDocument(resolver, uri, to) != null }.getOrDefault(false)
    }

    private fun exists(uri: Uri): Boolean =
        runCatching {
            resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
                ?.use { it.moveToFirst() } == true
        }.getOrDefault(false)

    private fun create(name: String): Uri? {
        val folderId = lrcDocumentId(treeId, relativePath, name)?.substringBeforeLast('/') ?: return null
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, folderId)
        return runCatching {
            DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)
        }.getOrNull()
    }
}
