package com.eazyverse.testtrack.viewmodel

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.PersistableBundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.eazyverse.testtrack.data.RoundStore
import com.eazyverse.testtrack.data.Telemetry
import com.eazyverse.testtrack.data.overlayContext
import com.eazyverse.testtrack.data.overlayScreen
import com.eazyverse.testtrack.domain.DockScreen
import com.eazyverse.testtrack.domain.dockAnchor
import com.eazyverse.testtrack.domain.dockCorner
import com.eazyverse.testtrack.domain.stickTo
import com.eazyverse.testtrack.ui.DOCK_MORPH_MS
import com.eazyverse.testtrack.ui.DockCardGap
import com.eazyverse.testtrack.ui.DockClock
import com.eazyverse.testtrack.ui.DockPhase
import com.eazyverse.testtrack.ui.DockShadowRoom
import com.eazyverse.testtrack.ui.DockSizes
import com.eazyverse.testtrack.ui.DockUi
import com.eazyverse.testtrack.ui.LocalDockClock
import com.eazyverse.testtrack.ui.VisitDockContent
import com.eazyverse.testtrack.ui.signInParts
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** The most the ring's clock may be off the pushed time before it starts over from it. */
private const val START_KEEP_MS = 300L

/**
 * The window the testing control floats in, over whatever app is being tested.
 *
 * It owns where the control is: dragged anywhere, then stuck to the nearest edge when let go, flat
 * on the top or bottom and upright on a side. The edge and the spot along it are kept, and the
 * corner is worked out again whenever the control changes size (opened, closed, turned), so it
 * never comes loose from its edge. The spot is remembered for the next app and the next night.
 *
 * Not focusable, so the app underneath keeps the keyboard and every touch outside the control.
 */
class VisitDockWindow(
    private val context: Context,
    private val onCancelRun: () -> Unit = {},
    private val onPlayPause: () -> Unit,
) {
    /**
     * One window context for this window, so its manager, its views and the screen numbers all
     * follow the display's size and turn. Made on first use, on the main thread, and again in
     * [languageChanged].
     */
    private var made: Context? = null
    private val host: Context get() = made ?: overlayContext(context).also { made = it }
    private val windows: WindowManager get() = host.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: DockFrame? = null
    private var owner: DockOwner? = null
    private var animator: ValueAnimator? = null
    private var dragging = false

    /**
     * Opening or closing is under way. The window is then held at the larger of the two sizes (an
     * exact size, set together with its place), so it never changes size mid-beat; [settle] puts it
     * back to wrapping the card once the card has finished.
     */
    private var morphing = false
    private var sizes: DockSizes? = null

    private var ui by mutableStateOf<DockUi?>(null)
    private var spot by mutableStateOf(RoundStore.spot(context))
    private var open by mutableStateOf(false)

    /**
     * The time the ring and its seconds are drawn by, and the tick that moves it on each second
     * without a frame. A tick that finds the ring not drawn asks the window to draw, as a move does.
     */
    private val clock = DockClock()
    private val ticker =
        DockTicker(clock) {
            view?.redraw()
            update()
        }

    @SuppressLint("RtlHardcoded")
    private val params =
        WindowManager
            .LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                // Screen coordinates, status bar included, so the edges are the screen's own. No
                // limits: the shadow room around the card may reach past the screen edge. The
                // screen stays on while the control's clock shows. Insets and the cutout are not
                // applied by the system here; [screen] keeps the control clear of them.
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.TRANSLUCENT,
            ).apply {
                // Left, not start: the coordinates are the screen's, whichever way the text runs.
                gravity = Gravity.TOP or Gravity.LEFT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    fitInsetsTypes = 0
                    fitInsetsSides = 0
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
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
                upright = spot.edge.upright,
                open = open,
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

    /** The transparent room round the card for its shadow, in pixels. */
    private val room: Float get() = DockShadowRoom.value * context.resources.displayMetrics.density

    /**
     * Where the card is on screen now, as left, top, right, bottom: for the device test. The card,
     * not the window, so the shadow room is left out.
     */
    internal val bounds: IntArray?
        get() =
            view?.let {
                val r = room.toInt()
                intArrayOf(params.x + r, params.y + r, params.x + it.width - r, params.y + it.height - r)
            }

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (view != null) return
        val lifecycle = DockOwner().also { it.start() }
        owner = lifecycle
        val compose =
            ComposeView(host).apply {
                setContent {
                    CompositionLocalProvider(LocalDockClock provides clock) { TestTrackTheme { Card() } }
                }
            }
        val frame =
            DockFrame(host, ::onScreenChanged, ticker::lit).apply {
                setViewTreeLifecycleOwner(lifecycle)
                setViewTreeSavedStateRegistryOwner(lifecycle)
                addView(compose)
            }
        // A new size (the text changed, turned on a side) is placed back on its edge. Not while
        // opening or closing: the window then holds one size and its place, and [settle] ends it.
        frame.addOnLayoutChangeListener { v, l, t, r, b, ol, ot, or, ob ->
            if (!dragging && !morphing && (r - l != or - ol || b - t != ob - ot)) place(v, animate = false)
        }
        view = frame
        val (x, y) = corner(frame)
        params.x = x
        params.y = y
        // A refused window (permission taken away, no display) must leave nothing behind: no view
        // kept as if it were up, no lifecycle left running.
        runCatching { windows.addView(frame, params) }.onFailure {
            Telemetry.broke("dock_add_view", it)
            view = null
            lifecycle.stop()
            owner = null
        }
        ticker.up(view != null)
    }

    @Composable
    private fun Card() {
        ui?.let { shown ->
            VisitDockContent(
                ui =
                    dockAnchor(spot).let { (ax, ay) ->
                        shown.copy(upright = spot.edge.upright, open = open, anchorX = ax, anchorY = ay)
                    },
                onToggleOpen = ::toggle,
                onPlayPause = onPlayPause,
                onCancelRun = onCancelRun,
                onCopy = ::copy,
                onFill = ::fill,
                onSizes = ::measured,
                onSettled = ::settle,
                onDrag = { delta ->
                    // Not while the card is changing size: it is held still till it is done.
                    if (morphing) return@VisitDockContent
                    dragging = true
                    animator?.cancel()
                    params.x += delta.x.toInt()
                    params.y += delta.y.toInt()
                    update()
                },
                onDragEnd = ::stick,
            )
        }
    }

    fun hide() {
        ticker.up(false)
        animator?.cancel()
        view?.removeCallbacks(settleFallback)
        view?.let { runCatching { windows.removeView(it) } }
        view = null
        owner?.stop()
        owner = null
        open = false
        morphing = false
        sizes = null
        params.width = WindowManager.LayoutParams.WRAP_CONTENT
        params.height = WindowManager.LayoutParams.WRAP_CONTENT
    }

    /** The app speaks another language: a control that is up is made again in it, closed, on its edge. */
    fun languageChanged() {
        val up = view != null
        hide()
        made = null
        if (up) show()
    }

    /**
     * The screen changed under the window: turned, folded or unfolded, or its bars moved. The window
     * keeps its old coordinates through that, so it is put back on its edge of the new screen, with
     * no animation: a turn is not a move the person made.
     */
    private fun onScreenChanged() {
        val v = view ?: return
        ticker.sync()
        animator?.cancel()
        if (dragging) {
            // Under a finger: stay in the drag, but on the new screen. It sticks when let go.
            keepOnScreen(v)
            return
        }
        // Mid-morph: end it now, at the size it was heading for.
        if (morphing) settle()
        place(v, animate = false)
    }

    /** Pull a window that lies outside the screen back in, as it is dragged. */
    private fun keepOnScreen(v: View) {
        val s = overlayScreen(host)
        val r = room.toInt()
        params.x = params.x.coerceIn(-r, max(-r, s.width.toInt() - v.width + r))
        params.y = params.y.coerceIn(-r, max(-r, s.height.toInt() - v.height + r))
        update()
    }

    /** Let go: stick to the edge nearest the control's centre, and remember it. */
    private fun stick() {
        val v = view ?: return
        if (!dragging) return
        dragging = false
        ticker.sync()
        val screen = screen()
        spot = stickTo(params.x + v.width / 2f, params.y + v.height / 2f, screen)
        RoundStore.keepSpot(context, spot)
        // Closed once it is let go, not while it moves: shrinking under the finger would lose the
        // drag. The edge is where it was dropped; the card closes onto it.
        if (open) {
            beginMorph()
            open = false
            return
        }
        place(v, animate = true)
    }

    /** A tap on the control: open it, or close it. */
    private fun toggle() {
        ticker.sync()
        beginMorph()
        open = !open
    }

    /** The card's sizes, closed and open, as last laid out. */
    private fun measured(s: DockSizes) {
        sizes = s
        // The card turned on a side, or its text grew, while the window holds one size: fit again.
        if (morphing && !dragging && (params.width != morphWidth(s) || params.height != morphHeight(s))) {
            view?.post { if (morphing) refit() }
        }
    }

    private fun morphWidth(s: DockSizes) = max(s.closedW, s.openW) + 2 * room.roundToInt()

    private fun morphHeight(s: DockSizes) = max(s.closedH, s.openH) + 2 * room.roundToInt()

    /**
     * Before the card changes size: hold the window at the larger of the two sizes, and put it where
     * a window of that size goes on this edge. Both are set in one update, so the card, which sits
     * on the docked edge inside the window, does not move on screen. Then the card can change size
     * inside it without the window being resized or moved once on the way.
     */
    private fun beginMorph() {
        val s = sizes ?: return
        if (view == null) return
        // Whatever the card does, the oversized window is held only for the beat and a moment more.
        armSettle()
        if (morphing) return
        morphing = true
        animator?.cancel()
        refit(s)
    }

    /**
     * The window is larger than the card (and catches touches the app under it should get) only
     * while it morphs. [settle] normally ends that when the card's animation finishes; this is the
     * backstop if that callback never comes, so the window is back to wrapping the card promptly.
     */
    private val settleFallback = Runnable { if (morphing) settle() }

    private fun armSettle() {
        val v = view ?: return
        v.removeCallbacks(settleFallback)
        v.postDelayed(settleFallback, DOCK_MORPH_MS + 120L)
    }

    private fun refit(s: DockSizes? = sizes) {
        s ?: return
        animator?.cancel()
        params.width = morphWidth(s)
        params.height = morphHeight(s)
        val (x, y) = dockCorner(spot, params.width.toFloat(), params.height.toFloat(), screen(), room)
        params.x = x.toInt()
        params.y = y.toInt()
        update()
    }

    /**
     * The card has finished: the window goes back to wrapping it, and to the place for the size it
     * ended at, in one update.
     */
    private fun settle() {
        val s = sizes ?: return
        if (view == null || !morphing) return
        morphing = false
        view?.removeCallbacks(settleFallback)
        animator?.cancel()
        val w = (if (open) s.openW else s.closedW) + 2 * room.roundToInt()
        val h = (if (open) s.openH else s.closedH) + 2 * room.roundToInt()
        params.width = WindowManager.LayoutParams.WRAP_CONTENT
        params.height = WindowManager.LayoutParams.WRAP_CONTENT
        val (x, y) = dockCorner(spot, w.toFloat(), h.toFloat(), screen(), room)
        params.x = x.toInt()
        params.y = y.toInt()
        update()
    }

    private fun place(
        v: View,
        animate: Boolean,
    ) {
        val (x, y) = corner(v)
        animator?.cancel()
        if (!animate) {
            params.x = x
            params.y = y
            update()
            return
        }
        val fromX = params.x
        val fromY = params.y
        animator =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 200
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    val f = it.animatedValue as Float
                    params.x = (fromX + (x - fromX) * f).toInt()
                    params.y = (fromY + (y - fromY) * f).toInt()
                    update()
                }
                start()
            }
    }

    private fun corner(v: View): Pair<Int, Int> {
        val (x, y) = dockCorner(spot, v.width.toFloat(), v.height.toFloat(), screen(), room)
        return x.toInt() to y.toInt()
    }

    private fun update() {
        view?.let { runCatching { windows.updateViewLayout(it, params) } }
    }

    /** Keeps the screen on while the round runs; off while an app is held, so the phone can sleep. */
    fun keepScreenOn(on: Boolean) {
        val flags =
            if (on) {
                params.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            } else {
                params.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
            }
        if (flags == params.flags) return
        params.flags = flags
        update()
    }

    /** The card's old built-in gap to its window counts toward its gap to the screen edge. */
    private fun screen(): DockScreen {
        val base = overlayScreen(host)
        return base.copy(margin = base.margin + DockCardGap.value * context.resources.displayMetrics.density)
    }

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
