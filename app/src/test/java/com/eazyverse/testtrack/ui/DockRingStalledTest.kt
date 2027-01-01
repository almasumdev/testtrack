package com.eazyverse.testtrack.ui

import android.app.Application
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.viewinterop.AndroidView
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.viewmodel.DockTicker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * The ring with its frame clock stalled: composition still runs, but nobody waiting for a frame is
 * ever given one, which is what the floating control gets when its window's frames stop coming.
 * The number must still step, from the window's tick alone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-port-mdpi", application = Application::class)
class DockRingStalledTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createComposeRule()

    /** The frames of the recomposer the ring is composed by: given by hand, one at a time. */
    private val frames = BroadcastFrameClock()

    /**
     * Its frame clock is paused, as a stopped window's is: composition still runs when [frames]
     * gives it a frame, but the ring's frame loop, waiting on it, is never given one.
     */
    private val recomposer = Recomposer(Dispatchers.Main.immediate + frames).also { it.pauseCompositionFrameClock() }
    private val running = CoroutineScope(Dispatchers.Main.immediate + frames).launch { recomposer.runRecomposeAndApplyChanges() }

    @After
    fun stop() {
        recomposer.cancel()
        running.cancel()
    }

    private fun pass(ms: Long) {
        val looper = shadowOf(Looper.getMainLooper())
        looper.idleFor(Duration.ofMillis(ms))
        Snapshot.sendApplyNotifications()
        // A frame for composition only.
        frames.sendFrame(System.nanoTime())
        looper.idle()
        compose.waitForIdle()
    }

    @Test
    fun `with no frames the number stands still without the tick and steps with it`() {
        val clock = DockClock()
        val ticker = DockTicker(clock) {}
        val ui =
            DockUi(
                app = "Habit Garden",
                index = 0,
                total = 3,
                // Pushed once and never again: nothing but the tick can move the number.
                secondsLeft = 20,
                paused = false,
                counted = false,
                signIn = emptyList(),
                upright = false,
                open = false,
                clockMs = 0,
                clockAt = SystemClock.elapsedRealtime(),
                running = true,
            )
        compose.setContent {
            AndroidView(
                factory = { context ->
                    ComposeView(context).apply {
                        setParentCompositionContext(recomposer)
                        setContent {
                            CompositionLocalProvider(LocalDockClock provides clock) { TestTrackTheme { Ring(ui) } }
                        }
                    }
                },
            )
        }
        pass(0)
        compose.onNodeWithText("20").assertExists()

        // What the tester saw: the app's clock runs, the frames do not come, the number stands still.
        pass(1_500)
        assertEquals(0L, clock.framedAt)
        compose.onNodeWithText("20").assertExists()

        // The window's tick: right at once, then a step at each whole second, still with no frame.
        ticker.state(ui)
        ticker.up(true)
        pass(0)
        compose.onNodeWithText("19").assertExists()
        pass(500)
        compose.onNodeWithText("18").assertExists()
        pass(1_000)
        compose.onNodeWithText("17").assertExists()
        assertEquals(2, ticker.ticks)
        assertEquals(0L, clock.framedAt)
    }
}
