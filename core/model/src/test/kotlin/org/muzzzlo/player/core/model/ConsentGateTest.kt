package org.muzzzlo.player.core.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ConsentGateTest {
    private class Switches(initial: Set<OnlineSource>) : OnlineSourceSwitches {
        override val enabled = MutableStateFlow(initial)

        override suspend fun setEnabled(
            source: OnlineSource,
            enabled: Boolean,
        ) {
            this.enabled.value = if (enabled) this.enabled.value + source else this.enabled.value - source
        }
    }

    private var runs = 0

    @Test
    fun `a source that is on runs the action at once`() =
        runBlocking {
            val gate = ConsentGate(Switches(setOf(OnlineSource.MUSICBRAINZ)))
            gate.run(OnlineSource.MUSICBRAINZ) { runs++ }

            assertEquals(1, runs)
            assertNull(gate.asking.value)
        }

    @Test
    fun `a source that is off asks first and runs nothing`() =
        runBlocking {
            val gate = ConsentGate(Switches(emptySet()))
            gate.run(OnlineSource.MUSICBRAINZ) { runs++ }

            assertEquals(0, runs)
            assertEquals(OnlineSource.MUSICBRAINZ, gate.asking.value)
        }

    @Test
    fun `turning on switches the source on and runs the action`() =
        runBlocking {
            val switches = Switches(emptySet())
            val gate = ConsentGate(switches)
            gate.run(OnlineSource.MUSICBRAINZ) { runs++ }
            gate.answer(agreed = true)

            assertEquals(1, runs)
            assertEquals(setOf(OnlineSource.MUSICBRAINZ), switches.enabled.value)
            assertNull(gate.asking.value)
        }

    @Test
    fun `closing the window sends nothing and keeps the source off`() =
        runBlocking {
            val switches = Switches(emptySet())
            val gate = ConsentGate(switches)
            gate.run(OnlineSource.LRCLIB) { runs++ }
            gate.answer(agreed = false)

            assertEquals(0, runs)
            assertEquals(emptySet<OnlineSource>(), switches.enabled.value)
            assertNull(gate.asking.value)
        }

    @Test
    fun `an answer without a question does nothing`() =
        runBlocking {
            val switches = Switches(emptySet())
            ConsentGate(switches).answer(agreed = true)

            assertEquals(emptySet<OnlineSource>(), switches.enabled.value)
        }
}
