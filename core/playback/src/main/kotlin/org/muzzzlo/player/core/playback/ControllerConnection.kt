package org.muzzzlo.player.core.playback

/**
 * Keeps one connection to the playback service and runs commands on it (task 2.6.2).
 *
 * The service can end while the app lives on (pause, then swipe from recents, or the system reclaims it). A command
 * then must not go to the dead controller: it waits, a new connection is made, and waiting commands run on it in the
 * order they came. Plain Kotlin, so the rules are tested without Android; [C] is `MediaController` in the app.
 *
 * All calls come from one thread (the main one).
 *
 * @param connector starts a connection and reports the controller or the failure, now or later.
 * @param isAlive whether a controller still talks to the service (`MediaController.isConnected`).
 * @param release frees a controller that is no longer used.
 * @param onConnected sets up a fresh controller; the owner calls [runPending] once it is ready for queued commands.
 * @param onLost undoes [onConnected] for a controller that is gone, before it is released.
 */
internal class ControllerConnection<C : Any>(
    private val connector: (onResult: (Result<C>) -> Unit) -> Unit,
    private val isAlive: (C) -> Boolean,
    private val release: (C) -> Unit,
    private val onConnected: (C) -> Unit,
    private val onLost: (C) -> Unit,
) {
    private sealed interface State<out C> {
        data object Disconnected : State<Nothing>

        data object Connecting : State<Nothing>

        data class Connected<C>(val controller: C) : State<C>
    }

    private var state: State<C> = State.Disconnected
    private val pending = ArrayDeque<(C) -> Unit>()

    /** The connected controller, or null while there is none. It may have died without notice: see [send]. */
    val current: C?
        get() = (state as? State.Connected)?.controller

    /** Runs [command] now on a live controller, otherwise after the next connection, connecting if needed. */
    fun send(command: (C) -> Unit) {
        val connected = current
        if (connected != null && isAlive(connected)) {
            command(connected)
            return
        }
        pending += command
        when {
            connected != null -> {
                drop(connected)
                connect()
            }
            state == State.Disconnected -> connect()
        }
    }

    /** Runs the commands that waited for a connection, oldest first; they keep waiting while there is none. */
    fun runPending() {
        while (pending.isNotEmpty()) {
            val controller = current ?: return
            pending.removeFirst()(controller)
        }
    }

    /** The service let [controller] go; the next command connects again. A controller no longer used is ignored. */
    fun onDisconnected(controller: C) {
        if (current === controller) drop(controller)
    }

    private fun connect() {
        state = State.Connecting
        connector(::onResult)
    }

    private fun onResult(result: Result<C>) {
        if (state != State.Connecting) {
            result.getOrNull()?.let(release)
            return
        }
        result
            .onSuccess { controller ->
                state = State.Connected(controller)
                onConnected(controller)
            }.onFailure {
                // A command that waited could otherwise fire much later, when nobody expects it.
                state = State.Disconnected
                pending.clear()
            }
    }

    /** Forgets [controller] first, so a disconnect it reports while being released finds nothing to do. */
    private fun drop(controller: C) {
        state = State.Disconnected
        onLost(controller)
        release(controller)
    }
}
