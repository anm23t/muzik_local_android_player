package org.muzzzlo.player.core.model

/**
 * The values of a track that a file name template can use (task 2.7.9), read from its tags.
 *
 * @property trackTotal sets the width of `{track}`.
 */
data class RenameValues(
    val title: String? = null,
    val artists: List<String> = emptyList(),
    val albumArtists: List<String> = emptyList(),
    val album: String? = null,
    val trackNumber: Int? = null,
    val trackTotal: Int? = null,
    val discNumber: Int? = null,
    val year: Int? = null,
    val genres: List<String> = emptyList(),
) {
    companion object {
        fun of(tags: TrackTags): RenameValues =
            RenameValues(
                title = tags.title,
                artists = tags.artists,
                albumArtists = tags.albumArtists,
                album = tags.album,
                trackNumber = tags.trackNumber,
                trackTotal = tags.trackTotal,
                discNumber = tags.discNumber,
                year = tags.year,
                genres = tags.genres,
            )
    }
}

/**
 * File names from a template (task 2.7.9). The fields are `{artist}`, `{albumartist}`, `{album}`, `{title}`,
 * `{track}`, `{disc}`, `{year}` and `{genre}`; anything else is kept as written. Assistant's decisions:
 * - several artists or genres are joined with `, `;
 * - `{track}` has leading zeros to the width of the track total, at least two digits (`03`, `012` of 120);
 * - an empty field takes a separator next to it along (`{track} - {title}` without a number is just the title);
 * - characters a file name may not hold (`/\:*?"<>|` and control characters) become `_`, the name does not end in
 *   a space or a dot, and with its extension it fits [MAX_NAME_BYTES] bytes of UTF-8;
 * - the extension of the file stays; a template that gives nothing keeps the old name.
 */
object RenameTemplate {
    const val DEFAULT = "{track} - {title}"

    /** The longest file name most file systems of a phone take. */
    const val MAX_NAME_BYTES = 255

    /** The fields, as the hint under the template field lists them. */
    val FIELDS = listOf("artist", "albumartist", "album", "title", "track", "disc", "year", "genre")

    private val FIELD = Regex("""\{([a-z]+)\}""")
    private val FORBIDDEN = Regex("""[/\\:*?"<>|\u0000-\u001F\u007F]""")
    private val SPACES = Regex("""\s+""")
    private const val MIN_TRACK_DIGITS = 2

    /** The new name of a file now called [currentName] with [values]; [currentName] when the template gives nothing. */
    fun fileName(
        template: String,
        values: RenameValues,
        currentName: String,
    ): String {
        val dot = currentName.lastIndexOf('.')
        val extension = if (dot > 0) currentName.substring(dot) else ""
        val base = clean(render(template, values))
        if (base.isEmpty()) return currentName
        return fitted(base, extension)
    }

    /** The template with its fields filled; an empty field takes one neighbouring separator along. */
    internal fun render(
        template: String,
        values: RenameValues,
    ): String {
        val parts = split(template, values).toMutableList()
        var index = 0
        while (index < parts.size) {
            val part = parts[index]
            if (part !is Part.Field || part.value.isNotEmpty()) {
                index++
                continue
            }
            parts.removeAt(index)
            val before = parts.getOrNull(index - 1)
            val hasValueBefore =
                parts.take(
                    (index - 1).coerceAtLeast(0),
                ).any { it is Part.Field && it.value.isNotEmpty() }
            when {
                before is Part.Text && hasValueBefore -> parts.removeAt(--index)
                parts.getOrNull(index) is Part.Text -> parts.removeAt(index)
                before is Part.Text -> parts.removeAt(--index)
            }
        }
        return parts.joinToString("") { it.text }
    }

    private fun split(
        template: String,
        values: RenameValues,
    ): List<Part> {
        val parts = mutableListOf<Part>()
        var last = 0
        FIELD.findAll(template).forEach { match ->
            val value = valueOf(match.groupValues[1], values) ?: return@forEach
            if (match.range.first > last) parts += Part.Text(template.substring(last, match.range.first))
            parts += Part.Field(value)
            last = match.range.last + 1
        }
        if (last < template.length) parts += Part.Text(template.substring(last))
        return parts.mergedText()
    }

    /** The value of the field [name]; null for a name that is no field (it stays as written). */
    private fun valueOf(
        name: String,
        values: RenameValues,
    ): String? =
        when (name) {
            "artist" -> values.artists.joinToString(", ")
            "albumartist" -> values.albumArtists.joinToString(", ")
            "album" -> values.album.orEmpty()
            "title" -> values.title.orEmpty()
            "track" -> values.trackNumber?.let { trackText(it, values.trackTotal) }.orEmpty()
            "disc" -> values.discNumber?.toString().orEmpty()
            "year" -> values.year?.toString().orEmpty()
            "genre" -> values.genres.joinToString(", ")
            else -> null
        }?.trim()

    private fun trackText(
        number: Int,
        total: Int?,
    ): String {
        val width = maxOf(MIN_TRACK_DIGITS, (total ?: 0).toString().length)
        return number.toString().padStart(width, '0')
    }

    /** White space made single, forbidden characters replaced, no space or dot at the ends. */
    private fun clean(name: String): String = FORBIDDEN.replace(name.replace(SPACES, " "), "_").trim().trimEnd('.', ' ')

    /** [base] cut, by whole characters, until it fits [MAX_NAME_BYTES] together with [extension]. */
    private fun fitted(
        base: String,
        extension: String,
    ): String {
        val budget = MAX_NAME_BYTES - extension.toByteArray(Charsets.UTF_8).size
        var cut = base
        while (cut.toByteArray(Charsets.UTF_8).size > budget && cut.isNotEmpty()) {
            val end = cut.offsetByCodePoints(cut.length, -1)
            cut = cut.substring(0, end)
        }
        return cut.trimEnd('.', ' ') + extension
    }

    private fun List<Part>.mergedText(): List<Part> =
        fold(mutableListOf()) { merged, part ->
            val previous = merged.lastOrNull()
            if (part is Part.Text && previous is Part.Text) {
                merged[merged.lastIndex] = Part.Text(previous.text + part.text)
            } else {
                merged += part
            }
            merged
        }

    private sealed interface Part {
        val text: String

        data class Text(override val text: String) : Part

        data class Field(val value: String) : Part {
            override val text: String get() = value
        }
    }
}

/**
 * One file to rename (task 2.7.9).
 *
 * @property folder the MediaStore `RELATIVE_PATH` of its folder; only names in the same folder can clash.
 */
data class RenameSource(
    val trackId: Long,
    val currentName: String,
    val folder: String,
    val values: RenameValues,
)

/** What becomes of one file. */
enum class RenameStatus {
    /** It gets the new name. */
    RENAME,

    /** The new name is the name it already has. */
    SAME,

    /** Another file of the folder has the name already, or gets it in this run; the file is left alone. */
    CONFLICT,
}

/** The old and the new name of a file and what happens to it. */
data class RenamePlan(
    val trackId: Long,
    val from: String,
    val to: String,
    val status: RenameStatus,
)

/** Plans a renaming run (task 2.7.9). */
object RenamePlanner {
    /**
     * The plan for [sources] with [template]. [existing] gives the names already in each folder (from the media
     * store); names compare without case, as the shared storage of Android does. A name taken by a file outside the
     * run, or wanted by two files of the run, is a conflict for every file that wants it.
     */
    fun plan(
        sources: List<RenameSource>,
        template: String,
        existing: Map<String, Set<String>>,
    ): List<RenamePlan> {
        val wanted = sources.map { it to RenameTemplate.fileName(template, it.values, it.currentName) }
        val moving = sources.map { key(it.folder, it.currentName) }.toSet()
        val wantedCount = wanted.groupingBy { (source, name) -> key(source.folder, name) }.eachCount()
        return wanted.map { (source, name) ->
            val target = key(source.folder, name)
            val status =
                when {
                    name == source.currentName -> RenameStatus.SAME
                    wantedCount.getValue(target) > 1 -> RenameStatus.CONFLICT
                    target == key(source.folder, source.currentName) -> RenameStatus.RENAME
                    takenOutside(source.folder, name, existing, moving) -> RenameStatus.CONFLICT
                    else -> RenameStatus.RENAME
                }
            RenamePlan(source.trackId, source.currentName, name, status)
        }
    }

    /**
     * True when a file outside the run is called [name] in [folder]. A file of the run that keeps its place counts
     * as there too: renaming one onto another in the same run is left out (assistant's decision, no swaps).
     */
    private fun takenOutside(
        folder: String,
        name: String,
        existing: Map<String, Set<String>>,
        moving: Set<String>,
    ): Boolean {
        val target = key(folder, name)
        return existing[folder].orEmpty().any { key(folder, it) == target } || target in moving
    }

    private fun key(
        folder: String,
        name: String,
    ): String = folder.lowercase() + "/" + name.lowercase()
}

/**
 * The file of a track as renaming sees it.
 *
 * @property folder the folder that holds it; names clash only inside one folder.
 */
data class TrackFileInfo(
    val uri: String,
    val name: String,
    val folder: String,
)

/** How renaming one file ended. */
enum class RenameOutcome {
    RENAMED,

    /** The user has to allow the change first (the same request as for a tag write). */
    NEEDS_PERMISSION,

    /** The file was not renamed (gone, taken name, refused by the system); it keeps its name. */
    FAILED,
}

/**
 * Renames files of tracks inside their folder (task 2.7.9). Implemented in `core:library`; calls switch to the I/O
 * dispatcher. Statistics, ratings and playlists belong to the track, not to its file name, and stay.
 */
interface TrackFileRenamer {
    /** The file of [trackId]; null when it is gone. */
    suspend fun fileOf(trackId: Long): TrackFileInfo?

    /** The names of the audio files in each of [folders], for [RenamePlanner]. */
    suspend fun namesIn(folders: Set<String>): Map<String, Set<String>>

    /**
     * Gives the file of [trackId] the name [newName], and the `.lrc` and `.ttml` files of the same name next to it
     * their new names too where the app may write them; the library then reads the track again.
     */
    suspend fun rename(
        trackId: Long,
        newName: String,
    ): RenameOutcome
}
