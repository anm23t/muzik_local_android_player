package org.muzzzlo.player.core.playback

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class ControllerConnectionTest {
    private class FakeController(val name: String) {
        var alive = true
        var released = false
    }

    /** Commands as "controller:command", in the order they ran. */
    private val ran = mutableListOf<String>()
    private val requests = mutableListOf<(Result<FakeController>) -> Unit>()
    private val events = mutableListOf<String>()

    /** Like the app, the owner runs queued commands right after setting up; tests can turn that off. */
    private var readyOnConnect = true

    private lateinit var connection: ControllerConnection<FakeController>

    init {
        connection =
            ControllerConnection(
                connector = { requests += it },
                isAlive = { it.alive },
                release = { controller ->
                    controller.released = true
                    events += "release ${controller.name}"
                    // MediaController reports a disconnect after release() as well.
                    connection.onDisconnected(controller)
                },
                onConnected = {
                    events += "connected ${it.name}"
                    if (readyOnConnect) connection.onReady()
                },
                onLost = { events += "lost ${it.name}" },
            )
    }

    private fun command(name: String): (FakeController) -> Unit = { ran += "${it.name}:$name" }

    private fun succeed(
        request: Int,
        controller: FakeController,
    ) = requests[request](Result.success(controller))

    private fun fail(request: Int) = requests[request](Result.failure(IllegalStateException("no service")))

    @Test
    fun `the first command connects and runs once connected`() {
        connection.send(command("play"))

        assertEquals(1, requests.size)
        assertTrue(ran.isEmpty())

        succeed(0, FakeController("A"))

        assertEquals(listOf("A:play"), ran)
    }

    @Test
    fun `commands sent while connecting run in order with a single connection`() {
        connection.send(command("play"))
        connection.send(command("next"))
        connection.send(command("seek"))

        succeed(0, FakeController("A"))

        assertEquals(1, requests.size)
        assertEquals(listOf("A:play", "A:next", "A:seek"), ran)
    }

    @Test
    fun `a command on a live controller runs at once`() {
        connection.send(command("connect"))
        succeed(0, FakeController("A"))

        connection.send(command("pause"))

        assertEquals(listOf("A:connect", "A:pause"), ran)
        assertEquals(1, requests.size)
    }

    @Test
    fun `a controller that died without notice is released and replaced`() {
        val first = FakeController("A")
        connection.send(command("connect"))
        succeed(0, first)
        first.alive = false

        connection.send(command("play"))

        assertTrue(first.released)
        assertEquals(listOf("lost A", "release A"), events.drop(1))
        assertEquals(2, requests.size)

        succeed(1, FakeController("B"))

        assertEquals(listOf("A:connect", "B:play"), ran)
    }

    @Test
    fun `after a disconnect the next command connects again and queued commands keep their order`() {
        val first = FakeController("A")
        connection.send(command("connect"))
        succeed(0, first)

        connection.onDisconnected(first)
        connection.send(command("play"))
        connection.send(command("next"))

        assertNull(connection.current)
        assertEquals(2, requests.size)

        succeed(1, FakeController("B"))

        assertEquals(listOf("A:connect", "B:play", "B:next"), ran)
        assertEquals(listOf("connected A", "lost A", "release A", "connected B"), events)
    }

    @Test
    fun `a disconnect does not reconnect by itself`() {
        val first = FakeController("A")
        connection.send(command("connect"))
        succeed(0, first)

        connection.onDisconnected(first)

        assertEquals(1, requests.size)
    }

    @Test
    fun `a disconnect from a controller no longer used changes nothing`() {
        val first = FakeController("A")
        val second = FakeController("B")
        connection.send(command("connect"))
        succeed(0, first)
        connection.onDisconnected(first)
        connection.send(command("play"))
        succeed(1, second)

        connection.onDisconnected(first)
        connection.send(command("pause"))

        assertSame(second, connection.current)
        assertEquals(listOf("A:connect", "B:play", "B:pause"), ran)
        assertEquals(1, events.count { it == "lost A" })
    }

    @Test
    fun `a failed connection drops the waiting commands and the next command tries again`() {
        connection.send(command("play"))
        connection.send(command("next"))

        fail(0)

        assertNull(connection.current)
        assertTrue(ran.isEmpty())

        connection.send(command("pause"))
        succeed(1, FakeController("B"))

        assertEquals(listOf("B:pause"), ran)
    }

    @Test
    fun `queued commands wait until the owner is ready`() {
        readyOnConnect = false
        connection.send(command("play"))
        succeed(0, FakeController("A"))

        assertTrue(ran.isEmpty())

        connection.onReady()

        assertEquals(listOf("A:play"), ran)
    }

    @Test
    fun `queued commands keep waiting when the connection is lost before the owner is ready`() {
        readyOnConnect = false
        val first = FakeController("A")
        connection.send(command("play"))
        succeed(0, first)
        connection.onDisconnected(first)

        connection.onReady()

        assertTrue(ran.isEmpty())

        readyOnConnect = true
        connection.send(command("next"))
        succeed(1, FakeController("B"))

        assertEquals(listOf("B:play", "B:next"), ran)
    }

    @Test
    fun `commands sent before the owner is ready run after the earlier ones, in order`() {
        readyOnConnect = false
        connection.send(command("play"))
        succeed(0, FakeController("A"))

        // The controller is there, but the owner is still restoring the saved queue.
        connection.send(command("next"))
        connection.send(command("seek"))

        assertTrue(ran.isEmpty())

        connection.onReady()

        assertEquals(listOf("A:play", "A:next", "A:seek"), ran)
        assertEquals(1, requests.size)
    }

    @Test
    fun `a command sent by a waiting command runs as a part of it`() {
        readyOnConnect = false
        connection.send { controller ->
            ran += "${controller.name}:playNext"
            connection.send(command("play"))
        }
        connection.send(command("seek"))
        succeed(0, FakeController("A"))

        connection.onReady()

        assertEquals(listOf("A:playNext", "A:play", "A:seek"), ran)
    }

    @Test
    fun `a new connection waits for the owner again`() {
        val first = FakeController("A")
        connection.send(command("connect"))
        succeed(0, first)
        connection.onDisconnected(first)
        readyOnConnect = false

        connection.send(command("play"))
        succeed(1, FakeController("B"))
        connection.send(command("next"))

        assertEquals(listOf("A:connect"), ran)

        connection.onReady()

        assertEquals(listOf("A:connect", "B:play", "B:next"), ran)
    }

    @Test
    fun `a result that comes when nobody waits for it is released`() {
        val first = FakeController("A")
        val late = FakeController("late")
        connection.send(command("connect"))
        succeed(0, first)

        succeed(0, late)

        assertTrue(late.released)
        assertSame(first, connection.current)
    }
}
