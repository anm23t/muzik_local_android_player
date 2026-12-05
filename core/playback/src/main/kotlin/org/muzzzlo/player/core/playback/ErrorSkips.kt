package org.muzzzlo.player.core.playback

/** What the player does after a track failed. */
internal enum class AfterError {
    /** Go on to the next track. */
    SKIP,

    /** Every track of the queue has failed in a row: stop trying. */
    STOP,

    /** There is no next track. */
    STAY,
}

/**
 * Keeps the automatic skip of broken files from circling forever with "repeat all" (task 2.6.5): after as many
 * errors in a row as the queue has tracks, every track has had its chance.
 */
internal class ErrorSkips {
    private var inRow = 0

    /** A track of a queue of [queueSize] failed; [hasNext] when there is a track to go on to. */
    fun onError(
        hasNext: Boolean,
        queueSize: Int,
    ): AfterError {
        inRow++
        val answer =
            when {
                !hasNext -> AfterError.STAY
                inRow >= queueSize -> AfterError.STOP
                else -> AfterError.SKIP
            }
        // The run of errors ends here; whatever the user starts next gets a whole round again.
        if (answer != AfterError.SKIP) reset()
        return answer
    }

    /** A track played, or the user started another one: errors count anew. */
    fun reset() {
        inRow = 0
    }
}
