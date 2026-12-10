package org.muzzzlo.player.feature.tageditor

import org.muzzzlo.player.core.model.CoverEdit
import org.muzzzlo.player.core.model.EmbeddedPicture
import org.muzzzlo.player.core.model.TagEdit
import org.muzzzlo.player.core.model.TagWriteResult
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackTagRepository
import org.muzzzlo.player.core.model.TrackTags
import org.muzzzlo.player.core.tags.WritePermissionRequest

/** One file of a write of many: the track, the tags read from its file, the edit to write. */
data class AlbumWriteItem(
    val track: Track,
    val tags: TrackTags,
    val edit: TagEdit,
)

/**
 * Writes edits into many files, one file at a time (the album editor, tracks picked in a list, the tags of an album
 * from MusicBrainz, task 2.8.9). Each file goes through the safe operation of [TrackTagRepository]. One permission
 * request covers all files; a file that asks again (Android 10 asks per file) pauses the write for a new request.
 * The first failure stops the write and gives the files already written their old tags back, the cover too, so an
 * album is never left half changed. A file whose edit changes nothing is skipped.
 */
class AlbumWriter(
    private val tags: TrackTagRepository,
    private val permissions: WritePermissions,
    private val listener: Listener,
) {
    /** What the screen shows while the write runs. */
    interface Listener {
        /** Files written so far, null once the write ended. */
        fun onProgress(index: Int?)

        /** The screen shows [request] and reports the answer to [onPermissionResult]. */
        fun onPermissionNeeded(request: WritePermissionRequest)

        fun onDone()

        fun onFailed(failure: AlbumWriteFailure)
    }

    private var items: List<AlbumWriteItem> = emptyList()

    /** Where the write continues once the user answers the permission request. */
    private var pending: Pending? = null

    /** The file a permission request was already made for in the middle of a write; a second refusal fails. */
    private var askedAt = -1

    suspend fun start(items: List<AlbumWriteItem>) {
        this.items = items
        askedAt = -1
        askPermission(Pending(0, emptyList()))
    }

    /** The answer to the request of [Listener.onPermissionNeeded]. */
    suspend fun onPermissionResult(granted: Boolean) {
        val waiting = pending ?: return
        pending = null
        if (granted) writeFrom(waiting.index, waiting.written) else fail(null, null, waiting.written)
    }

    private suspend fun askPermission(waiting: Pending) {
        pending = waiting
        listener.onProgress(waiting.index)
        when (val request = permissions.requestFor(items.drop(waiting.index).map { it.track.uri })) {
            WritePermissionRequest.NotNeeded -> onPermissionResult(granted = true)
            else -> listener.onPermissionNeeded(request)
        }
    }

    private suspend fun writeFrom(
        start: Int,
        written: List<Written>,
    ) {
        val done = written.toMutableList()
        for (index in start until items.size) {
            listener.onProgress(index)
            val item = items[index]
            if (changesOf(item.tags, item.edit).isEmpty()) continue
            val previousCover = if (item.edit.cover is CoverEdit.Replace) coverOf(item) else null
            val result = tags.writeTags(item.track.id, item.edit)
            when {
                result == TagWriteResult.Success -> done += Written(item, previousCover)
                result == TagWriteResult.NeedsPermission && index != askedAt -> {
                    askedAt = index
                    askPermission(Pending(index, done))
                    return
                }
                else -> {
                    fail(item.track.title, result, done)
                    return
                }
            }
        }
        listener.onProgress(null)
        listener.onDone()
    }

    private suspend fun coverOf(item: AlbumWriteItem): EmbeddedPicture? =
        if (item.tags.hasCover) tags.readCover(item.track.id) else null

    /** Gives the [written] files their old tags back, newest first, and reports what happened. */
    private suspend fun fail(
        title: String?,
        result: TagWriteResult?,
        written: List<Written>,
    ) {
        val notRestored = written.asReversed().filterNot { restore(it) }.map { it.item.track.title }
        listener.onProgress(null)
        listener.onFailed(AlbumWriteFailure(title, result, restored = notRestored.isEmpty(), notRestored = notRestored))
    }

    private suspend fun restore(written: Written): Boolean {
        val replaced = written.item.edit.cover is CoverEdit.Replace
        val previous = written.previousCover
        val cover =
            when {
                !replaced -> CoverEdit.Keep
                previous != null -> CoverEdit.Replace(previous)
                written.item.tags.hasCover -> CoverEdit.Keep
                else -> CoverEdit.Remove
            }
        val edit = TagEdit.from(written.item.tags).copy(cover = cover)
        return tags.writeTags(written.item.track.id, edit) == TagWriteResult.Success
    }

    /** A file written in this run and the front cover it had before, to put back on failure. */
    private data class Written(val item: AlbumWriteItem, val previousCover: EmbeddedPicture?)

    private data class Pending(val index: Int, val written: List<Written>)
}
