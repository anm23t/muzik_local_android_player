package org.muzzzlo.player.core.network

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RateLimiterTest {
    private fun TestScope.limiter() =
        RateLimiter(mapOf("mb" to 1_000L, "lrc" to 500L), clock = { currentTime }, sleep = { delay(it) })

    @Test
    fun `the first request goes at once`() =
        runTest {
            limiter().awaitTurn("mb")

            assertEquals(0, currentTime)
        }

    @Test
    fun `requests of one service go a second apart`() =
        runTest {
            val limiter = limiter()
            val starts = mutableListOf<Long>()
            repeat(3) { launch { limiter.awaitTurn("mb").also { starts += currentTime } } }
            testScheduler.advanceUntilIdle()

            assertEquals(listOf(0L, 1_000L, 2_000L), starts)
        }

    @Test
    fun `a request after a pause longer than the interval does not wait`() =
        runTest {
            val limiter = limiter()
            limiter.awaitTurn("mb")
            delay(1_500)
            limiter.awaitTurn("mb")

            assertEquals(1_500, currentTime)
        }

    @Test
    fun `a request soon after waits only for the rest of the interval`() =
        runTest {
            val limiter = limiter()
            limiter.awaitTurn("mb")
            delay(300)
            limiter.awaitTurn("mb")

            assertEquals(1_000, currentTime)
        }

    @Test
    fun `services do not wait for each other`() =
        runTest {
            val limiter = limiter()
            limiter.awaitTurn("mb")
            limiter.awaitTurn("lrc")
            limiter.awaitTurn("lrc")

            assertEquals(500, currentTime)
        }

    @Test
    fun `a service without a pace never waits`() =
        runTest {
            val limiter = limiter()
            repeat(5) { limiter.awaitTurn("other") }

            assertEquals(0, currentTime)
        }

    @Test
    fun `musicbrainz is asked at most once a second`() {
        assertEquals(1_000L, RateLimiter.SERVICE_INTERVALS[RateLimiter.MUSICBRAINZ])
    }
}
