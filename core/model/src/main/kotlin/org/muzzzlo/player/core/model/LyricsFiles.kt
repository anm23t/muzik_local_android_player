package org.muzzzlo.player.core.model

/** How writing a lyrics file ended (task 2.7.6). */
sealed interface LyricsFileResult {
    /** The file holds the new text, checked by reading it back. */
    data object Success : LyricsFileResult

    /**
     * The app may not write the file: on Android 10 and newer the "Lyrics files" folder has to be opened again in the
     * system picker, now with the right to write (or for the first time, or it does not contain the file).
     */
    data object NeedsFolderAccess : LyricsFileResult

    /** The file could not be replaced; [restored] says the old text is in it again (or was never touched). */
    data class Failed(val restored: Boolean) : LyricsFileResult
}

/**
 * Writes lyrics files next to tracks (task 2.7.6). Implemented in `core:library`; calls switch to the I/O
 * dispatcher.
 */
interface LyricsFileStore {
    /** Replaces the lyrics file of [type] next to the file of [trackId] with [text] ([SafeTextReplace]). */
    suspend fun replace(
        trackId: Long,
        type: LyricsFileType,
        text: String,
    ): LyricsFileResult

    /**
     * Keeps the read and write permission of the folder tree [treeUri] the user opened in the system picker and
     * makes it the "Lyrics files" folder.
     */
    suspend fun grantFolder(treeUri: String)
}

/** The few file operations [SafeTextReplace] needs, by file name within one folder. */
interface TextFolder {
    /** The text of [name], null when it is not there or cannot be read. */
    fun read(name: String): String?

    /** Creates [name] or replaces its content with [text]; false when that failed. */
    fun write(
        name: String,
        text: String,
    ): Boolean

    /** Deletes [name]; false when it could not (a missing file counts as deleted). */
    fun delete(name: String): Boolean

    /** Renames [from] to [to] (task 2.7.9); false when it could not or [from] is not there. */
    fun rename(
        from: String,
        to: String,
    ): Boolean = false
}

/**
 * Replaces a text file without risking its content (task 2.7.6), in the spirit of the safe tag write (decision 2):
 * 1. the new text is written to a temporary file next to it and read back;
 * 2. the file itself is overwritten and read back;
 * 3. when that fails, the old text (read at the start) is written back; when even that fails, it stays in a backup
 *    file [BACKUP_SUFFIX] next to it.
 * The temporary file is removed in every case.
 */
object SafeTextReplace {
    const val TEMP_SUFFIX = ".muzzzlo-new"
    const val BACKUP_SUFFIX = ".muzzzlo-old"

    fun replace(
        folder: TextFolder,
        name: String,
        text: String,
    ): LyricsFileResult {
        val original = folder.read(name) ?: return LyricsFileResult.Failed(restored = true)
        val temp = name + TEMP_SUFFIX
        val result =
            when {
                !folder.writes(temp, text) -> LyricsFileResult.Failed(restored = true)
                folder.writes(name, text) -> LyricsFileResult.Success
                else -> restore(folder, name, original)
            }
        folder.delete(temp)
        return result
    }

    private fun restore(
        folder: TextFolder,
        name: String,
        original: String,
    ): LyricsFileResult.Failed {
        val restored = folder.writes(name, original)
        if (!restored) folder.write(name + BACKUP_SUFFIX, original)
        return LyricsFileResult.Failed(restored)
    }

    /** Writes [text] into [name] and checks it by reading it back. */
    private fun TextFolder.writes(
        name: String,
        text: String,
    ): Boolean = write(name, text) && read(name) == text
}

/** How saving synchronised lyrics ended (task 2.7.6). */
sealed interface LyricsSaveResult {
    data object Saved : LyricsSaveResult

    /** The tag write needs the user's permission first (the same flow as the tag editor). */
    data object NeedsPermission : LyricsSaveResult

    /** The lyrics file needs the "Lyrics files" folder opened again with the right to write. */
    data object NeedsFolderAccess : LyricsSaveResult

    /** Nothing was saved; the tag or the file keeps its old lyrics. [tagResult] says why a tag write failed. */
    data class Failed(val tagResult: TagWriteResult? = null) : LyricsSaveResult
}

/**
 * Saves synchronised lyrics where [LyricsTarget] says (task 2.7.6): into the lyrics tag through the safe tag write
 * of [tags] (decision 2), every other tag kept, or into the lyrics file through [files].
 */
class LyricsSaver(
    private val tags: TrackTagRepository,
    private val files: LyricsFileStore,
) {
    suspend fun save(
        trackId: Long,
        lyrics: Lyrics.Synced,
        target: LyricsTarget,
    ): LyricsSaveResult {
        val text = LyricsWriter.write(lyrics, target.format)
        return when (target) {
            is LyricsTarget.Tag -> saveToTag(trackId, text)
            is LyricsTarget.File ->
                when (val result = files.replace(trackId, target.type, text)) {
                    LyricsFileResult.Success -> LyricsSaveResult.Saved
                    LyricsFileResult.NeedsFolderAccess -> LyricsSaveResult.NeedsFolderAccess
                    is LyricsFileResult.Failed -> LyricsSaveResult.Failed()
                }
        }
    }

    /**
     * Writes [text] as it is into the lyrics tag, every other tag kept: also for text that is not written from
     * [Lyrics], such as lyrics found online (task 2.8.10).
     */
    suspend fun saveToTag(
        trackId: Long,
        text: String,
    ): LyricsSaveResult {
        val current = tags.readTags(trackId) as? TagReadResult.Success ?: return LyricsSaveResult.Failed()
        val edit = TagEdit.from(current.fileTags.tags).copy(lyrics = text)
        return when (val result = tags.writeTags(trackId, edit)) {
            TagWriteResult.Success -> LyricsSaveResult.Saved
            TagWriteResult.NeedsPermission -> LyricsSaveResult.NeedsPermission
            else -> LyricsSaveResult.Failed(result)
        }
    }
}
