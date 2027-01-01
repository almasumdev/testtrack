package com.eazyverse.testtrack.ui

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.math.min

/**
 * The time the testing control draws its ring and its seconds by (SystemClock.elapsedRealtime).
 *
 * Two things move it on. The ring's frame loop, every frame, which is what makes the ring smooth.
 * And the window's own once-a-second tick (DockTicker), which needs no frame at all: frames for a
 * window floating over another app are not promised, and a control whose seconds only moved with
 * them looked stuck whenever they stopped coming.
 */
@Stable
class DockClock(
    at: Long = SystemClock.elapsedRealtime(),
) {
    private val time = mutableLongStateOf(at)

    /** Snapshot state: read it in a draw lambda or a derived state, not straight in composition. */
    val now: Long get() = time.longValue

    /** The last time a frame moved the clock, and the last [now] the ring was drawn with. Not state. */
    var framedAt = 0L
        private set
    var drawnAt = 0L
        private set

    fun set(at: Long) {
        time.longValue = at
    }

    fun frame(at: Long) {
        framedAt = at
        time.longValue = at
    }

    /** Called from the ring's draw, with the [now] it has just drawn. */
    fun drew(at: Long) {
        if (at > drawnAt) drawnAt = at
    }
}

/** The clock of the window the control is in. Without one (a preview, a test) the ring keeps its own. */
val LocalDockClock = staticCompositionLocalOf<DockClock?> { null }

private val DockUi.totalMs: Long get() = totalSeconds.coerceAtLeast(1) * 1000L

/** The ring follows a start point, and it is moving. */
internal val DockUi.ticking: Boolean get() = clockAt != 0L && running && !counted

/** The app's time on the clock at [now]: it moves on from the start point only while it runs. */
internal fun DockUi.clockMsAt(now: Long): Long = clockMs + if (running) (now - clockAt).coerceAtLeast(0L) else 0L

/**
 * The whole seconds left to show at [now]. Never more than the round last pushed: the pushed second
 * is the round's own word, so a clock that stood still cannot hold the number up.
 */
internal fun DockUi.secondsAt(now: Long): Int {
    if (clockAt == 0L || !running) return secondsLeft
    val total = totalSeconds.coerceAtLeast(1)
    val byClock = ((totalMs - clockMsAt(now) + 999) / 1000).toInt().coerceIn(0, total)
    return min(byClock, secondsLeft)
}

/**
 * How long from [now] until the shown second changes next, or null when it will not by itself:
 * the clock is not running, or its time is in. What the window's tick waits for.
 */
internal fun DockUi.nextSecondIn(now: Long): Long? {
    if (!ticking) return null
    val at = clockMsAt(now)
    if (at >= totalMs) return null
    return 1000L - at % 1000L
}
