package com.eazyverse.testtrack.viewmodel

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.eazyverse.testtrack.data.Telemetry
import com.eazyverse.testtrack.ui.DockClock
import com.eazyverse.testtrack.ui.DockUi
import com.eazyverse.testtrack.ui.nextSecondIn
import com.eazyverse.testtrack.ui.ticking

/** Ticks in a row the ring did not draw before it is told about, once. */
private const val TOLD_AFTER = 2

/**
 * The testing control's own tick: moves its [DockClock] on at every whole second of the app's time,
 * from a plain main-thread message, so the seconds move whether or not the window is given frames.
 *
 * The ring's smoothness comes from a frame loop, and the number used to come from it too. But the
 * window floats over somebody else's app with TestTrack in the background, and there its frames can
 * stop coming for a while: the number then stood still until the control was touched or moved.
 *
 * It only runs while there is a second to change: the window is up and showing, the screen is on
 * and the app's clock is running. Held, away, its time in or hidden, nothing is posted and nothing wakes.
 *
 * It also checks its own work. The ring notes the time it was last drawn with; when a tick finds the
 * ring never drew the tick before, the window is not drawing, and [push] asks for a draw the way
 * moving the control does.
 */
internal class DockTicker(
    private val clock: DockClock,
    private val handler: Handler = Handler(Looper.getMainLooper()),
    private val time: () -> Long = SystemClock::elapsedRealtime,
    private val push: () -> Unit,
) {
    private var ui: DockUi? = null
    private var up = false
    private var lit = true

    /** The time the last tick gave the clock; zero when the next tick is the first of a run. */
    private var tickedAt = 0L
    private var missed = 0

    /** How many times it has ticked, and how many of those found the ring not drawn: for the tests. */
    internal var ticks = 0
        private set
    internal var pushes = 0
        private set

    private val tick = Runnable { beat() }

    /** What the control shows now. */
    fun state(shown: DockUi?) {
        ui = shown
        plan()
    }

    /** The window went up, or came down. */
    fun up(on: Boolean) {
        up = on
        restart()
    }

    /** The control can be seen, or cannot (screen off, window hidden): unseen, nothing ticks. */
    fun lit(on: Boolean) {
        if (lit == on) return
        lit = on
        restart()
    }

    /** Something changed under the window (a turn, a move, opened or closed): the time, now. */
    fun sync() {
        if (up && lit) clock.set(time())
    }

    private fun restart() {
        tickedAt = 0L
        missed = 0
        sync()
        plan()
    }

    /** Waits for the next whole second of the app's time, or for nothing when the clock is not moving. */
    private fun plan() {
        handler.removeCallbacks(tick)
        val wait = if (up && lit) ui?.nextSecondIn(time()) else null
        if (wait == null) {
            tickedAt = 0L
            missed = 0
            return
        }
        handler.postDelayed(tick, wait)
    }

    private fun beat() {
        val shown = ui
        if (!up || !lit || shown == null || !shown.ticking) return plan()
        val now = time()
        // The ring never drew the time the last tick gave it: the window's frames are not coming.
        val stalled = tickedAt != 0L && clock.drawnAt < tickedAt
        missed = if (stalled) missed + 1 else 0
        clock.set(now)
        tickedAt = now
        ticks++
        if (stalled) {
            pushes++
            push()
            if (missed == TOLD_AFTER) tell(now)
        }
        val wait = shown.nextSecondIn(now)
        if (wait != null) handler.postDelayed(tick, wait) else tickedAt = 0L
    }

    /** Once for each time TestTrack runs: which of the two stopped, the frames or only the drawing. */
    private fun tell(now: Long) {
        if (told) return
        told = true
        val frames = if (clock.framedAt == 0L) "never" else "${now - clock.framedAt} ms ago"
        Telemetry.broke("dock_not_drawing", IllegalStateException("control not drawn for $TOLD_AFTER ticks, last frame $frames"))
    }

    private companion object {
        var told = false
    }
}
