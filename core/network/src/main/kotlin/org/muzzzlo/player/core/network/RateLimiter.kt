package org.muzzzlo.player.core.network

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the pace each service asks for (task 2.8.7): requests of one service go out one after another, at least
 * [intervals] apart; services do not wait for each other. MusicBrainz allows one request a second.
 *
 * @param intervals the least time between two requests of a service, in ms, by service key.
 * @param clock the time in ms; the test time in tests.
 * @param sleep waits for the given ms; `delay` in the app, the virtual time in tests.
 */
class RateLimiter(
    private val intervals: Map<String, Long>,
    private val clock: () -> Long,
    private val sleep: suspend (Long) -> Unit,
) {
    private val locks = mutableMapOf<String, Mutex>()
    private val lastStart = mutableMapOf<String, Long>()

    /** Returns when a request of [service] may go out, and counts it as sent. */
    suspend fun awaitTurn(service: String) {
        val interval = intervals[service] ?: return
        lockOf(service).withLock {
            val last = lastStart[service]
            if (last != null) {
                val wait = last + interval - clock()
                if (wait > 0) sleep(wait)
            }
            lastStart[service] = clock()
        }
    }

    private fun lockOf(service: String): Mutex = synchronized(locks) { locks.getOrPut(service) { Mutex() } }

    companion object {
        const val MUSICBRAINZ = "musicbrainz"
        const val COVER_ART_ARCHIVE = "coverartarchive"
        const val LRCLIB = "lrclib"

        /** The paces of the services of the app. */
        val SERVICE_INTERVALS =
            mapOf(
                MUSICBRAINZ to 1_000L,
                COVER_ART_ARCHIVE to 1_000L,
                LRCLIB to 500L,
            )
    }
}
