package org.muzzzlo.player.feature.tageditor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.RenameOutcome
import org.muzzzlo.player.core.model.RenamePlan
import org.muzzzlo.player.core.model.RenamePlanner
import org.muzzzlo.player.core.model.RenameSource
import org.muzzzlo.player.core.model.RenameStatus
import org.muzzzlo.player.core.model.RenameValues
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.core.model.TagReadResult
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackFileRenamer
import org.muzzzlo.player.core.model.TrackTagRepository
import org.muzzzlo.player.core.tags.WritePermissionRequest
import javax.inject.Inject

/** Navigation argument: ids of the tracks whose files are renamed (task 2.7.9), as [trackIdsArgument] writes them. */
const val RENAME_TRACK_IDS_ARG = "trackIds"

/**
 * How a renaming run ended.
 *
 * @property failed the old names of the files that kept their names.
 * @property refused the user did not allow the change.
 */
data class RenameResult(
    val renamed: Int,
    val failed: List<String>,
    val refused: Boolean = false,
)

/**
 * State of the renaming screen.
 *
 * @property plans each file with its old and new name, in the order the tracks came.
 * @property progress files handled so far while renaming, null otherwise.
 */
data class RenameState(
    val template: String = "",
    val plans: List<RenamePlan> = emptyList(),
    val isLoading: Boolean = true,
    val progress: Int? = null,
    val result: RenameResult? = null,
    val permissionRequest: WritePermissionRequest? = null,
    val done: Boolean = false,
) {
    /** The files that get a new name. */
    val toRename: Int get() = plans.count { it.status == RenameStatus.RENAME }

    val canRename: Boolean get() = toRename > 0 && progress == null && !isLoading
}

/**
 * Renames the files of tracks by a template (task 2.7.9, rules [RenamePlanner]). The template is a setting, kept as
 * the user types it. One permission request covers every file (Android 10 asks per file and pauses the run for it);
 * the files are then renamed one at a time and the screen shows how many got their names.
 */
@HiltViewModel
class RenameViewModel
    @Inject
    constructor(
        private val renamer: TrackFileRenamer,
        private val tags: TrackTagRepository,
        private val library: LibraryRepository,
        private val settings: SettingsRepository,
        private val permissions: WritePermissions,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        private val trackIds: List<Long> =
            savedState.get<String>(RENAME_TRACK_IDS_ARG)?.split(',')?.mapNotNull { it.trim().toLongOrNull() }.orEmpty()
        private val mutableState = MutableStateFlow(RenameState())
        val state: StateFlow<RenameState> = mutableState.asStateFlow()

        private var sources: List<RenameSource> = emptyList()
        private var existing: Map<String, Set<String>> = emptyMap()
        private var uris: Map<Long, String> = emptyMap()

        /** The file a permission request was made for in the middle of the run; a second refusal fails it. */
        private var askedAt = -1
        private var pending: Pending? = null

        init {
            viewModelScope.launch { load() }
        }

        private suspend fun load() {
            val template = settings.settings.first().renameTemplate
            val tracks = library.tracksByIds(trackIds).associateBy(Track::id)
            val loaded =
                trackIds.distinct().mapNotNull { id ->
                    val file = renamer.fileOf(id) ?: return@mapNotNull null
                    val values =
                        (tags.readTags(id) as? TagReadResult.Success)?.let { RenameValues.of(it.fileTags.tags) }
                            ?: tracks[id]?.let(::valuesOf)
                            ?: RenameValues()
                    Triple(RenameSource(id, file.name, file.folder, values), id, file.uri)
                }
            sources = loaded.map { it.first }
            uris = loaded.associate { it.second to it.third }
            existing = renamer.namesIn(sources.map { it.folder }.toSet())
            mutableState.update {
                it.copy(template = template, plans = RenamePlanner.plan(sources, template, existing), isLoading = false)
            }
        }

        fun onTemplateChange(template: String) {
            mutableState.update {
                it.copy(
                    template = template,
                    plans = RenamePlanner.plan(sources, template, existing),
                )
            }
            viewModelScope.launch { settings.setRenameTemplate(template) }
        }

        fun onRename() {
            if (!state.value.canRename) return
            val queue = state.value.plans.filter { it.status == RenameStatus.RENAME }
            viewModelScope.launch { askPermission(Pending(queue, 0, 0, emptyList())) }
        }

        /** The answer to [RenameState.permissionRequest]. */
        fun onPermissionResult(granted: Boolean) {
            mutableState.update { it.copy(permissionRequest = null) }
            val waiting = pending ?: return
            pending = null
            viewModelScope.launch {
                if (granted) {
                    renameFrom(waiting)
                } else {
                    finish(waiting, refused = true)
                }
            }
        }

        fun onBack() {
            if (state.value.progress == null) mutableState.update { it.copy(done = true) }
        }

        /** The result was read: the screen closes. */
        fun onResultDismissed() = mutableState.update { it.copy(result = null, done = true) }

        private suspend fun askPermission(waiting: Pending) {
            pending = waiting
            mutableState.update { it.copy(progress = waiting.index) }
            val left = waiting.queue.drop(waiting.index).mapNotNull { uris[it.trackId] }
            when (val request = permissions.requestFor(left)) {
                WritePermissionRequest.NotNeeded -> onPermissionResult(granted = true)
                else -> mutableState.update { it.copy(permissionRequest = request) }
            }
        }

        private suspend fun renameFrom(start: Pending) {
            var renamed = start.renamed
            val failed = start.failed.toMutableList()
            for (index in start.index until start.queue.size) {
                mutableState.update { it.copy(progress = index) }
                val plan = start.queue[index]
                when (renamer.rename(plan.trackId, plan.to)) {
                    RenameOutcome.RENAMED -> renamed++
                    RenameOutcome.NEEDS_PERMISSION ->
                        if (index != askedAt) {
                            askedAt = index
                            askPermission(Pending(start.queue, index, renamed, failed))
                            return
                        } else {
                            failed += plan.from
                        }
                    RenameOutcome.FAILED -> failed += plan.from
                }
            }
            finish(Pending(start.queue, start.queue.size, renamed, failed), refused = false)
        }

        private fun finish(
            run: Pending,
            refused: Boolean,
        ) {
            val notDone = if (refused) run.queue.drop(run.index).map { it.from } else emptyList()
            mutableState.update {
                it.copy(progress = null, result = RenameResult(run.renamed, run.failed + notDone, refused))
            }
        }

        /** Where a run stands: the files to rename, the next one, and what came of those before. */
        private data class Pending(
            val queue: List<RenamePlan>,
            val index: Int,
            val renamed: Int,
            val failed: List<String>,
        )
    }

/** The values of a track whose tags cannot be read, from the library. */
private fun valuesOf(track: Track): RenameValues =
    RenameValues(
        title = track.title,
        artists = track.artists,
        album = track.albumTitle,
        trackNumber = track.trackNumber,
    )
