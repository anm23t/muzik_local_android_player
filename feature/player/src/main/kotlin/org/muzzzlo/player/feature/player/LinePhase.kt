package org.muzzzlo.player.feature.player

/**
 * Where a line of synchronised lyrics stands against the playback (task 2.7.14): its color says it. Sung lines are
 * light grey, the current one white, the lines to come dark grey; the accent is not used, so the lyrics read on any
 * cover.
 */
internal enum class LinePhase {
    SUNG,
    CURRENT,
    COMING,
    ;

    companion object {
        /**
         * The phase of the line at [index] while the line at [current] plays. [current] below 0 (before the first
         * line) makes every line one to come.
         */
        fun of(
            index: Int,
            current: Int,
        ): LinePhase =
            when {
                current < 0 || index > current -> COMING
                index == current -> CURRENT
                else -> SUNG
            }
    }
}
