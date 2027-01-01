package com.eazyverse.testtrack.viewmodel

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.eazyverse.testtrack.data.Telemetry
import com.eazyverse.testtrack.data.overlayContext
import com.eazyverse.testtrack.data.overlayScreen
import com.eazyverse.testtrack.domain.DockBox
import com.eazyverse.testtrack.domain.DockScreen
import com.eazyverse.testtrack.domain.DockSpot
import com.eazyverse.testtrack.domain.dockAlong
import com.eazyverse.testtrack.domain.dockBox
import com.eazyverse.testtrack.domain.dockCorner
import com.eazyverse.testtrack.domain.dockEnd
import com.eazyverse.testtrack.domain.dockGrown
import com.eazyverse.testtrack.domain.dockOpened
import com.eazyverse.testtrack.domain.stickTo
import com.eazyverse.testtrack.ui.DOCK_MORPH_MS
import com.eazyverse.testtrack.ui.DockCardGap
import com.eazyverse.testtrack.ui.DockPlaces
import com.eazyverse.testtrack.ui.DockShadowRoom
import com.eazyverse.testtrack.ui.DockSizes
import com.eazyverse.testtrack.ui.heldAt
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The window a control floats in over another app: the testing control's ([VisitDockWindow]) and the
 * feedback run's ([FeedbackDockWindow]).
 *
 * It owns where the control is: dragged anywhere, then stuck to the nearest edge when let go, flat
 * on the top or bottom and upright on a side. The edge and the spot along it are kept, and the
 * corner is worked out again whenever the control changes size (opened, closed, turned), so it
 * never comes loose from its edge.
 *
 * Not focusable, so the app underneath keeps the keyboard and every touch outside the control.
 */
internal class DockFloat(
    private val context: Context,
    /** What a refused window is reported as. */
    private val name: String,
    /** Where it was left, for lines that run right to left or not. Read each time it goes up. */
    private val kept: (rightToLeft: Boolean) -> DockSpot,
    private val keep: (DockSpot) -> Unit,
    /**
     * For a control a part of which comes and goes. The window then sets its own size and its place in
     * one update, so the end with the button does not move, not even for a frame. Otherwise it wraps
     * the card and is placed once it has changed size.
     */
    private val steady: Boolean = false,
    /** Window flags beyond the ones every control has. */
    flags: Int = 0,
    /** It was moved, or the screen was turned. */
    private val onMoved: () -> Unit = {},
    /** Whether it can be seen at all, see [DockFrame]. */
    private val onLit: (Boolean) -> Unit = {},
    private val content: @Composable () -> Unit,
) {
    /**
     * One window context for this window, so its manager, its views and the screen numbers all
     * follow the display's size and turn. Made on first use, on the main thread, and again in
     * [languageChanged].
     */
    private var made: Context? = null
    private val host: Context get() = made ?: overlayContext(context).also { made = it }
    private val windows: WindowManager get() = host.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val rightToLeft: Boolean get() = host.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    private var view: DockFrame? = null
    private var owner: DockOwner? = null
    private var animator: ValueAnimator? = null
    private var dragging = false
    private var hidden = false

    /**
     * Opening or closing is under way. The window is then held at the larger of the two sizes (an
     * exact size, set together with its place), so it never changes size mid-beat; [settle] puts it
     * back to the card's own once the card has finished.
     */
    private var morphing = false
    private var sizes: DockSizes? = null

    /** A [steady] window's box as last asked for, where the end it is held by is, and the two cards' boxes. */
    private var frame: DockBox? = null
    private var end: Float? = null
    private var worked: Triple<DockSizes, DockBox, DockBox>? = null

    var spot by mutableStateOf(kept(false))
        private set
    var open by mutableStateOf(false)
        private set

    @SuppressLint("RtlHardcoded")
    private val params =
        WindowManager
            .LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                // Screen coordinates, status bar included, so the edges are the screen's own. No
                // limits: the shadow room around the card may reach past the screen edge. Insets and
                // the cutout are not applied by the system here; [screen] keeps the control clear of them.
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    flags,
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

    val isUp: Boolean get() = view != null

    /** The transparent room round the card for its shadow, in pixels. */
    private val room: Float get() = DockShadowRoom.value * context.resources.displayMetrics.density

    /**
     * Where the card is on screen now, as left, top, right, bottom: for the device test. The card,
     * not the window, so the shadow room is left out.
     */
    val bounds: IntArray?
        get() =
            view?.let {
                val r = room.toInt()
                intArrayOf(params.x + r, params.y + r, params.x + it.width - r, params.y + it.height - r)
            }

    /** Puts the control up. False when the window was refused, and nothing is left behind. */
    fun show(): Boolean {
        if (view != null) return true
        spot = kept(rightToLeft)
        forget()
        val lifecycle = DockOwner().also { it.start() }
        val compose = ComposeView(host).apply { setContent(this@DockFloat.content) }
        val frame =
            DockFrame(host, ::onScreenChanged, onLit).apply {
                setViewTreeLifecycleOwner(lifecycle)
                setViewTreeSavedStateRegistryOwner(lifecycle)
                addView(compose)
            }
        // A new size (the text changed, turned on a side) is placed back on its edge. Not while
        // opening or closing: the window then holds one size and its place, and [settle] ends it.
        frame.addOnLayoutChangeListener { v, l, t, r, b, ol, ot, or, ob ->
            if (!steady && !dragging && !morphing && (r - l != or - ol || b - t != ob - ot)) place(v, animate = false)
        }
        val (x, y) = corner(frame)
        params.x = x
        params.y = y
        params.alpha = seen()
        // A refused window (permission taken away, no display) must leave nothing behind: no view
        // kept as if it were up, no lifecycle left running.
        runCatching { windows.addView(frame, params) }.onFailure {
            Telemetry.broke(name, it)
            lifecycle.stop()
            return false
        }
        view = frame
        owner = lifecycle
        return true
    }

    fun hide() {
        animator?.cancel()
        view?.removeCallbacks(settleFallback)
        view?.let { runCatching { windows.removeView(it) } }
        view = null
        owner?.stop()
        owner = null
        open = false
        dragging = false
        morphing = false
        hidden = false
        sizes = null
        frame = null
        params.width = WindowManager.LayoutParams.WRAP_CONTENT
        params.height = WindowManager.LayoutParams.WRAP_CONTENT
    }

    /** The app speaks another language: a control that is up is made again in it, closed, on its edge. */
    fun languageChanged() {
        val up = view != null
        val unseen = hidden
        hide()
        made = null
        // A picture being taken right now must not get the new window in it.
        hidden = unseen && up
        if (up) show()
    }

    /** Out of sight, as for a picture of the screen, and back. The window stays, so nothing is drawn again. */
    fun outOfSight(on: Boolean) {
        hidden = on
        params.alpha = seen()
        update()
    }

    /** A [steady] window is not seen before its first size is known: until then it is in the wrong place. */
    private fun seen() = if (hidden || (steady && frame == null)) 0f else 1f

    fun setFlag(
        flag: Int,
        on: Boolean,
    ) {
        val flags = if (on) params.flags or flag else params.flags and flag.inv()
        if (flags == params.flags) return
        params.flags = flags
        update()
    }

    /** Asks the window to draw again. */
    fun redraw() {
        view?.redraw()
        update()
    }

    fun drag(by: Offset) {
        // Not while the card is changing size: it is held still till it is done.
        if (morphing) return
        dragging = true
        animator?.cancel()
        params.x += by.x.toInt()
        params.y += by.y.toInt()
        update()
    }

    /** Let go: stick to the edge nearest the control's centre, and remember it. */
    fun drop() {
        val v = view ?: return
        if (!dragging) return
        dragging = false
        onMoved()
        val screen = screen()
        val to = stickTo(params.x + v.width / 2f, params.y + v.height / 2f, screen)
        val s = sizes
        spot =
            if (steady && !open && s != null && s.upright == to.edge.upright) {
                val box = DockBox(params.x + room, params.y + room, s.closedW, s.closedH)
                to.copy(along = dockAlong(to, box, s.part, screen, rightToLeft))
            } else {
                to
            }
        forget()
        keep(spot)
        // Closed once it is let go, not while it moves: shrinking under the finger would lose the
        // drag. The edge is where it was dropped; the card closes onto it.
        if (open) {
            beginMorph()
            open = false
            return
        }
        if (steady) fit(animate = true) else place(v, animate = true)
    }

    /** A tap on the control: open it, or close it. */
    fun toggle() {
        onMoved()
        beginMorph()
        open = !open
    }

    fun close() {
        if (open) toggle()
    }

    /**
     * The screen changed under the window: turned, folded or unfolded, or its bars moved. The window
     * keeps its old coordinates through that, so it is put back on its edge of the new screen, with
     * no animation: a turn is not a move the person made.
     */
    private fun onScreenChanged() {
        val v = view ?: return
        onMoved()
        animator?.cancel()
        forget()
        if (dragging) {
            // Under a finger: stay in the drag, but on the new screen. It sticks when let go.
            keepOnScreen(v)
            return
        }
        // Mid-morph: end it now, at the size it was heading for.
        if (morphing) settle()
        if (steady) fit() else place(v, animate = false)
    }

    /** Pull a window that lies outside the screen back in, as it is dragged. */
    private fun keepOnScreen(v: View) {
        val s = overlayScreen(host)
        val r = room.toInt()
        params.x = params.x.coerceIn(-r, max(-r, s.width.toInt() - v.width + r))
        params.y = params.y.coerceIn(-r, max(-r, s.height.toInt() - v.height + r))
        update()
    }

    // ------------------------------------------------------------------ sizes and places

    /** The screen or the spot is another one: what was worked out for the old one goes. */
    private fun forget() {
        end = null
        worked = null
    }

    /** Where the closed and the open card go for these sizes. */
    private fun boxes(s: DockSizes): Pair<DockBox, DockBox> {
        // Read first, so the card is laid out again when it changes.
        val at = spot
        worked?.let { (of, closed, opened) -> if (of == s) return closed to opened }
        val screen = screen()
        val closed: DockBox
        val opened: DockBox
        if (steady) {
            val held = end ?: dockEnd(at, s.closedW, s.closedH, s.part, screen, rightToLeft)
            // Not from a card that still stands the way the last edge had it.
            if (s.upright == at.edge.upright) end = held
            closed = dockGrown(at, s.closedW, s.closedH, held, screen, rightToLeft)
            opened = dockOpened(at, closed, s.openW, s.openH, screen)
        } else {
            closed = dockBox(at, s.closedW, s.closedH, screen)
            opened = dockBox(at, s.openW, s.openH, screen)
        }
        worked = Triple(s, closed, opened)
        return closed to opened
    }

    /** The box the window should have now: the card's, or the one round both while it changes. */
    private fun wanted(s: DockSizes): DockBox {
        val (closed, opened) = boxes(s)
        return when {
            morphing -> closed.with(opened)
            open -> opened
            else -> closed
        }
    }

    /**
     * The two cards inside a [steady] window [w] by [h]. By where they are on the screen, so a card that
     * has outgrown its window for the moment already stands where it will.
     */
    fun places(
        s: DockSizes,
        w: Int,
        h: Int,
    ): DockPlaces {
        val (closed, opened) = boxes(s)
        val now = frame ?: return s.heldAt(0f, 0f, w, h)
        return DockPlaces(closed.x - now.x, closed.y - now.y, opened.x - now.x, opened.y - now.y)
    }

    /** The card's sizes, closed and open, as last laid out. */
    fun measured(s: DockSizes) {
        sizes = s
        // The card turned on a side, its text grew or a part of it came, while the window holds a size: fit again.
        if (dragging || !(steady || morphing)) return
        val box = wanted(s)
        if (params.width != around(box.width) || params.height != around(box.height)) {
            view?.post { if (!dragging && (steady || morphing)) fit() }
        }
    }

    private fun around(size: Int) = size + 2 * room.roundToInt()

    /** Size and place in one update, so what is held does not move on screen. */
    private fun fit(animate: Boolean = false) {
        val s = sizes ?: return
        if (view == null) return
        val box = wanted(s)
        frame = box
        val exact = steady || morphing
        params.width = if (exact) around(box.width) else WindowManager.LayoutParams.WRAP_CONTENT
        params.height = if (exact) around(box.height) else WindowManager.LayoutParams.WRAP_CONTENT
        params.alpha = seen()
        go(floor(box.x - room).toInt(), floor(box.y - room).toInt(), animate)
    }

    /**
     * Before the card changes size: hold the window at the larger of the two sizes, and put it where
     * a window of that size goes on this edge. Both are set in one update, so the card, which sits
     * on the docked edge inside the window, does not move on screen. Then the card can change size
     * inside it without the window being resized or moved once on the way.
     */
    private fun beginMorph() {
        if (sizes == null || view == null) return
        // Whatever the card does, the oversized window is held only for the beat and a moment more.
        armSettle()
        if (morphing) return
        morphing = true
        fit()
    }

    /**
     * The window is larger than the card (and catches touches the app under it should get) only
     * while it morphs. [settle] normally ends that when the card's animation finishes; this is the
     * backstop if that callback never comes, so the window is back to the card's size promptly.
     */
    private val settleFallback = Runnable { if (morphing) settle() }

    private fun armSettle() {
        val v = view ?: return
        v.removeCallbacks(settleFallback)
        v.postDelayed(settleFallback, DOCK_MORPH_MS + 120L)
    }

    /**
     * The card has finished: the window goes back to the card's own size, and to the place for it, in
     * one update.
     */
    fun settle() {
        if (sizes == null || view == null || !morphing) return
        morphing = false
        view?.removeCallbacks(settleFallback)
        fit()
    }

    private fun place(
        v: View,
        animate: Boolean,
    ) {
        val (x, y) = corner(v)
        go(x, y, animate)
    }

    private fun go(
        x: Int,
        y: Int,
        animate: Boolean,
    ) {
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

    /** The card's old built-in gap to its window counts toward its gap to the screen edge. */
    private fun screen(): DockScreen {
        val base = overlayScreen(host)
        return base.copy(margin = base.margin + DockCardGap.value * context.resources.displayMetrics.density)
    }
}
