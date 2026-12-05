package org.muzzzlo.player.core.playback

/**
 * Keeps one connection to the playback service and runs commands on it (task 2.6.2).
 *
 * The service can end while the app lives on (pause, then swipe from recents, or the system reclaims it). A command
 * then must not go to the dead controller: it waits, a new connection is made, and waiting commands run on it in the
 * order they came. They also wait while the owner sets the new controller up, so restoring the saved queue never
 * replaces what the user has just started (task 2.6.4). Plain Kotlin, so the rules are tested without Android; [C]
 * is `MediaController` in the app.
 *
 * All calls come from one thread (the main one).
 *
 * @param connector starts a connection and reports the controller or the failure, now or later.
 * @param isAlive whether a controller still talks to the service (`MediaController.isConnected`).
 * @param release frees a controller that is no longer used.
 * @param onConnected sets up a fresh controller; the owner calls [onReady] once it is ready for commands.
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

    /** Whether the owner has finished setting the connected controller up; commands wait until then. */
    private var ready = false

    /** The connected controller, or null while there is none. It may have died without notice: see [send]. */
    val current: C?
        get() = (state as? State.Connected)?.controller

    /** Runs [command] now on a live and ready controller, otherwise once there is one, connecting if needed. */
    fun send(command: (C) -> Unit) {
        val connected = current
        if (connected != null && isAlive(connected)) {
            if (ready) command(connected) else pending += command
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

    /**
     * The owner has set the connected controller up: runs the commands that waited, oldest first, and from now on
     * commands run at once. Without a connection the commands keep waiting.
     */
    fun onReady() {
        if (current == null) return
        ready = true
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
                ready = false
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
