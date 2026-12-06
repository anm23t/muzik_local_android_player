package org.muzzzlo.player.core.model

/**
 * One line while the user synchronises lyrics by hand (task 2.7.6); [timeMs] is null until the line is marked.
 * The word times, the end and the backing vocals of the source move along with the line.
 */
data class SyncLine(
    val text: String,
    val timeMs: Long? = null,
    val endMs: Long? = null,
    val voice: Int? = null,
    val words: List<LyricWord> = emptyList(),
    val background: LyricBackground? = null,
) {
    /** The same line starting at [newTimeMs]; its end and word times move by the same amount. */
    fun movedTo(newTimeMs: Long): SyncLine {
        val target = newTimeMs.coerceAtLeast(0)
        val old = timeMs ?: return copy(timeMs = target)
        val delta = target - old
        return copy(
            timeMs = target,
            endMs = endMs?.let { (it + delta).coerceAtLeast(target) },
            words = words.map { it.shifted(delta) },
            background = background?.let { it.copy(words = it.words.map { word -> word.shifted(delta) }) },
        )
    }

    private fun LyricWord.shifted(delta: Long) =
        copy(startMs = (startMs + delta).coerceAtLeast(0), endMs = (endMs + delta).coerceAtLeast(0))
}

/**
 * The state of a manual synchronisation (task 2.7.6, assistant's decisions): the lines, the line the next tap marks
 * ([selected]) and the earlier states for [undo]. Words are not marked one by one; their times, when the source has
 * them, move with their line.
 */
data class SyncDraft(
    val lines: List<SyncLine>,
    val selected: Int = 0,
    private val history: List<Pair<List<SyncLine>, Int>> = emptyList(),
) {
    /** True when an earlier state can be brought back. */
    val canUndo: Boolean get() = history.isNotEmpty()

    /** Lines whose time is earlier than that of a line before them; they have to be fixed before saving. */
    val outOfOrder: Set<Int>
        get() {
            var latest = Long.MIN_VALUE
            val wrong = mutableSetOf<Int>()
            lines.forEachIndexed { index, line ->
                val time = line.timeMs ?: return@forEachIndexed
                if (time < latest) wrong += index else latest = time
            }
            return wrong
        }

    /** Every line has a time. */
    val isComplete: Boolean get() = lines.all { it.timeMs != null }

    /** The lyrics can be written: every line has a time and they come in order. */
    val canSave: Boolean get() = lines.isNotEmpty() && isComplete && outOfOrder.isEmpty()

    /** Marks the selected line at [positionMs] and selects the next one (the last line stays selected). */
    fun mark(positionMs: Long): SyncDraft {
        if (selected !in lines.indices) return this
        val changed = lines.toMutableList().also { it[selected] = it[selected].movedTo(positionMs) }
        return remember(changed, (selected + 1).coerceAtMost(lines.lastIndex))
    }

    /** Selects line [index] for marking it again or moving it. */
    fun select(index: Int): SyncDraft = if (index in lines.indices) copy(selected = index) else this

    /** Moves the selected line by [deltaMs]; a line without a time stays as it is. */
    fun shiftSelected(deltaMs: Long): SyncDraft {
        val line = lines.getOrNull(selected) ?: return this
        val time = line.timeMs ?: return this
        val changed = lines.toMutableList().also { it[selected] = line.movedTo(time + deltaMs) }
        return remember(changed, selected)
    }

    /** Moves every line with a time by [deltaMs]. */
    fun shiftAll(deltaMs: Long): SyncDraft {
        if (lines.none { it.timeMs != null }) return this
        return remember(lines.map { line -> line.timeMs?.let { line.movedTo(it + deltaMs) } ?: line }, selected)
    }

    /** Brings back the state before the last change. */
    fun undo(): SyncDraft {
        val (previousLines, previousSelected) = history.lastOrNull() ?: return this
        return SyncDraft(previousLines, previousSelected, history.dropLast(1))
    }

    /** The lines as synchronised lyrics in the form of [source]: its format and what is kept of its text. */
    fun toLyrics(source: Lyrics?): Lyrics.Synced {
        val synced = source as? Lyrics.Synced
        return Lyrics.Synced(
            lines =
                lines.map { line ->
                    LyricLine(
                        timeMs = line.timeMs ?: 0,
                        text = line.text,
                        endMs = line.endMs,
                        voice = line.voice,
                        words = line.words,
                        background = line.background,
                    )
                },
            format = synced?.format ?: LyricsFormat.LRC,
            origin = synced?.origin,
        )
    }

    private fun remember(
        changed: List<SyncLine>,
        newSelected: Int,
    ): SyncDraft {
        if (changed == lines && newSelected == selected) return this
        return SyncDraft(changed, newSelected, (history + (lines to selected)).takeLast(MAX_UNDO))
    }

    companion object {
        /** How many changes back [undo] can go. */
        const val MAX_UNDO = 200

        /** The step of the buttons that move a line or the whole text. */
        const val NUDGE_MS = 100L

        /**
         * The draft of [lyrics]: synchronised lines keep their times; plain text becomes lines without times, one
         * per non-empty line.
         */
        fun of(lyrics: Lyrics): SyncDraft =
            when (lyrics) {
                is Lyrics.Synced ->
                    SyncDraft(
                        lyrics.lines.map {
                            SyncLine(it.text, it.timeMs, it.endMs, it.voice, it.words, it.background)
                        },
                    )
                is Lyrics.Plain ->
                    SyncDraft(lyrics.text.lines().map(String::trim).filter(String::isNotEmpty).map(::SyncLine))
            }
    }
}

/**
 * Where synchronised lyrics are written (task 2.7.6, assistant's decision): in the place and format of their source.
 * Lyrics of the tag go back into the tag (plain text there becomes LRC), lyrics of a file into that file.
 */
sealed interface LyricsTarget {
    /** The format the lyrics are written in. */
    val format: LyricsFormat

    data class Tag(override val format: LyricsFormat) : LyricsTarget

    data class File(val type: LyricsFileType) : LyricsTarget {
        override val format: LyricsFormat
            get() = if (type == LyricsFileType.TTML) LyricsFormat.TTML else LyricsFormat.LRC
    }

    companion object {
        /** The target for lyrics read as [source]. */
        fun of(source: TrackLyrics): LyricsTarget =
            when (source.source) {
                LyricsSource.TAG -> Tag((source.lyrics as? Lyrics.Synced)?.format ?: LyricsFormat.LRC)
                LyricsSource.FILE -> File(source.file ?: LyricsFileType.LRC)
            }
    }
}
