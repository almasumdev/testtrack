package com.eazyverse.testtrack.viewmodel

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import com.eazyverse.testtrack.ui.DockClock
import com.eazyverse.testtrack.ui.DockUi
import com.eazyverse.testtrack.ui.secondsAt
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * The testing control's own tick. Nothing here composes or draws, so no frame is ever given: the
 * seconds have to move from the tick alone, and the tick has to rest whenever they cannot change.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DockTickerTest {
    /** Counts what is put on the main thread's queue, so "nothing wakes" can be checked, not assumed. */
    private class Counting : Handler(Looper.getMainLooper()) {
        var posted = 0

        override fun sendMessageAtTime(
            msg: Message,
            uptimeMillis: Long,
        ): Boolean {
            posted++
            return super.sendMessageAtTime(msg, uptimeMillis)
        }
    }

    private val handler = Counting()
    private val clock = DockClock()
    private var pushes = 0
    private val ticker = DockTicker(clock, handler) { pushes++ }

    private fun ui(
        ranMs: Long = 0,
        running: Boolean = true,
        counted: Boolean = false,
        held: Boolean = false,
    ) = DockUi(
        app = "Habit Garden",
        index = 0,
        total = 3,
        // The round's pushed second, as it was when this state was pushed and never again.
        secondsLeft = ((20_000 - ranMs + 999) / 1000).toInt(),
        paused = false,
        counted = counted,
        signIn = emptyList(),
        upright = false,
        open = false,
        clockMs = ranMs,
        clockAt = SystemClock.elapsedRealtime(),
        running = running,
        held = held,
    )

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test
    fun `the second moves on time with no frame at all`() {
        val shown = ui(ranMs = 400)
        ticker.state(shown)
        ticker.up(true)
        assertEquals(20, shown.secondsAt(clock.now))

        // The app's time reaches one whole second 600 ms on: the tick is set for then, not a second on.
        pass(599)
        assertEquals(0, ticker.ticks)
        pass(1)
        assertEquals(1, ticker.ticks)
        assertEquals(19, shown.secondsAt(clock.now))

        pass(3_000)
        assertEquals(4, ticker.ticks)
        assertEquals(16, shown.secondsAt(clock.now))
    }

    @Test
    fun `a ring that is not drawing is pushed and one that draws is left alone`() {
        ticker.state(ui())
        ticker.up(true)
        pass(1_000)
        // The first tick has nothing to compare with.
        assertEquals(0, pushes)

        // Nothing drew the first tick's time.
        pass(1_000)
        assertEquals(1, pushes)

        // The ring drew the last tick's time: all is well again.
        clock.drew(clock.now)
        pass(1_000)
        assertEquals(1, pushes)
    }

    @Test
    fun `nothing ticks and nothing is posted while the clock is not running`() {
        ticker.up(true)
        val before = handler.posted
        // Away, or between two apps: the clock stands.
        ticker.state(ui(ranMs = 7_000, running = false))
        // Recorded and held on screen.
        ticker.state(ui(ranMs = 20_000, running = false, counted = true, held = true))
        pass(10_000)
        assertEquals(0, ticker.ticks)
        assertEquals(before, handler.posted)
    }

    @Test
    fun `it stops when the clock is held hidden or dark and when the time is in`() {
        ticker.state(ui(ranMs = 17_000))
        ticker.up(true)
        pass(1_000)
        assertEquals(1, ticker.ticks)

        // Held: the round pushes a clock that stands.
        ticker.state(ui(ranMs = 18_000, running = false))
        val held = handler.posted
        pass(5_000)
        assertEquals(1, ticker.ticks)
        assertEquals(held, handler.posted)

        // Running again, then the screen goes dark, and comes back.
        ticker.state(ui(ranMs = 18_000))
        ticker.lit(false)
        val dark = handler.posted
        pass(5_000)
        assertEquals(1, ticker.ticks)
        assertEquals(dark, handler.posted)

        // Back on: the time is right at once, before any tick.
        val shown = ui(ranMs = 18_000)
        ticker.state(shown)
        pass(400)
        ticker.lit(true)
        assertEquals(1, ticker.ticks)
        assertEquals(SystemClock.elapsedRealtime(), clock.now)

        // Its time comes in: the last second is ticked, then nothing more.
        pass(600)
        pass(1_000)
        assertEquals(3, ticker.ticks)
        assertEquals(0, shown.secondsAt(clock.now))
        val done = handler.posted
        pass(10_000)
        assertEquals(3, ticker.ticks)
        assertEquals(done, handler.posted)

        // Hidden: a running clock is not ticked for a window that is not up.
        ticker.up(false)
        ticker.state(ui(ranMs = 3_000))
        pass(5_000)
        assertEquals(3, ticker.ticks)
        assertEquals(done, handler.posted)
    }
}
