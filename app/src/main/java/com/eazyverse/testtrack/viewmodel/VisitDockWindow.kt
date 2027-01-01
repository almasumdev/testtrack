package com.eazyverse.testtrack.viewmodel

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eazyverse.testtrack.data.RoundStore
import com.eazyverse.testtrack.domain.dockAnchor
import com.eazyverse.testtrack.ui.DockClock
import com.eazyverse.testtrack.ui.DockPhase
import com.eazyverse.testtrack.ui.DockUi
import com.eazyverse.testtrack.ui.LocalDockClock
import com.eazyverse.testtrack.ui.VisitDockContent
import com.eazyverse.testtrack.ui.signInParts
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import kotlin.math.abs

/** The most the ring's clock may be off the pushed time before it starts over from it. */
private const val START_KEEP_MS = 300L

/**
 * The testing control in its floating window ([DockFloat]), over whatever app is being tested: what it
 * shows, its clock, and what a tap on it does. Its spot is remembered for the next app and the next night.
 */
class VisitDockWindow(
    private val context: Context,
    private val onCancelRun: () -> Unit = {},
    private val onPlayPause: () -> Unit,
) {
    private var ui by mutableStateOf<DockUi?>(null)

    /**
     * The time the ring and its seconds are drawn by, and the tick that moves it on each second
     * without a frame. A tick that finds the ring not drawn asks the window to draw, as a move does.
     */
    private val clock = DockClock()
    private val ticker = DockTicker(clock) { float.redraw() }

    private val float: DockFloat =
        DockFloat(
            context,
            name = "dock_add_view",
            kept = { RoundStore.spot(context) },
            keep = { RoundStore.keepSpot(context, it) },
            // The screen stays on while the control's clock shows.
            flags = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            onMoved = { ticker.sync() },
            onLit = { ticker.lit(it) },
        ) {
            CompositionLocalProvider(LocalDockClock provides clock) { TestTrackTheme { Card() } }
        }

    /** What the control shows for the app on screen now. */
    fun state(
        stop: RoundStore.Stop,
        index: Int,
        total: Int,
        ranMs: Long,
        paused: Boolean,
        picture: Boolean? = null,
        single: Boolean = false,
        running: Boolean = false,
        phase: DockPhase = DockPhase.RUNNING,
        held: Boolean = false,
        takesPicture: Boolean = false,
    ) {
        // The ring's start point: kept while the clock keeps up with it, so the ring does not jump
        // each time the round pushes the second. A new one when it is a new app or the clock moved.
        val now = SystemClock.elapsedRealtime()
        val kept =
            ui?.takeIf {
                val sameClock = it.clockAt != 0L && it.running == running && it.app == stop.label
                val projected = it.clockMs + if (running) now - it.clockAt else 0L
                sameClock && abs(projected - ranMs) <= START_KEEP_MS
            }
        ui =
            DockUi(
                app = stop.label,
                index = index,
                total = total,
                secondsLeft = ((NightRound.VISIT_MS - ranMs + 999) / 1000).toInt().coerceAtLeast(0),
                paused = paused,
                counted = ranMs >= NightRound.VISIT_MS,
                totalSeconds = (NightRound.VISIT_MS / 1000).toInt(),
                picture = picture,
                signIn = signInParts(stop.notes),
                upright = float.spot.edge.upright,
                open = float.open,
                single = single,
                clockMs = kept?.clockMs ?: ranMs,
                clockAt = kept?.clockAt ?: now,
                running = running,
                phase = phase,
                held = held,
                takesPicture = takesPicture,
            )
        ticker.state(ui)
    }

    /** Where the card is on screen now, as left, top, right, bottom: for the device test. */
    internal val bounds: IntArray? get() = float.bounds

    fun show() {
        if (float.isUp) return
        float.show()
        ticker.up(float.isUp)
    }

    @Composable
    private fun Card() {
        val shown = ui ?: return
        val spot = float.spot
        val (x, y) = dockAnchor(spot)
        VisitDockContent(
            ui = shown.copy(upright = spot.edge.upright, open = float.open, anchorX = x, anchorY = y),
            onToggleOpen = float::toggle,
            onPlayPause = onPlayPause,
            onCancelRun = onCancelRun,
            onCopy = ::copy,
            onFill = ::fill,
            onSizes = float::measured,
            onSettled = float::settle,
            onDrag = float::drag,
            onDragEnd = float::drop,
        )
    }

    fun hide() {
        ticker.up(false)
        float.hide()
    }

    /** The app speaks another language: a control that is up is made again in it, closed, on its edge. */
    fun languageChanged() {
        float.languageChanged()
        ticker.up(float.isUp)
    }

    /** Keeps the screen on while the round runs; off while an app is held, so the phone can sleep. */
    fun keepScreenOn(on: Boolean) = float.setFlag(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, on)

    private fun copy(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Sign-in", text)
        // Marked sensitive, so the keyboard and the clipboard preview do not show a password.
        val key =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ClipDescription.EXTRA_IS_SENSITIVE
            } else {
                "android.content.extra.IS_SENSITIVE"
            }
        clip.description.extras = PersistableBundle().apply { putBoolean(key, true) }
        clipboard.setPrimaryClip(clip)
    }

    /** Put [text] into the field the person is in. Not built yet: always false, so a tap copies. */
    @Suppress("UNUSED_PARAMETER")
    private fun fill(text: String): Boolean = false
}
