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
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.eazyverse.testtrack.data.FeedbackStore
import com.eazyverse.testtrack.data.Telemetry
import com.eazyverse.testtrack.data.overlayContext
import com.eazyverse.testtrack.data.overlayScreen
import com.eazyverse.testtrack.domain.dockCorner
import com.eazyverse.testtrack.domain.stickTo
import com.eazyverse.testtrack.ui.DockShadowRoom
import com.eazyverse.testtrack.ui.FeedbackDockContent
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import kotlin.math.max

/**
 * The window the feedback run's control floats in, over Google Play: [VisitDockWindow]'s plainer
 * sibling. Dragged anywhere, stuck to the nearest edge when let go, and found there the next time,
 * at a spot of its own. Not focusable, so Play keeps the keyboard, which covers the control.
 */
internal class FeedbackDockWindow(
    private val context: Context,
) {
    private var made: Context? = null
    private val host: Context get() = made ?: overlayContext(context).also { made = it }
    private val windows: WindowManager get() = host.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: DockFrame? = null
    private var owner: DockOwner? = null
    private var animator: ValueAnimator? = null
    private var dragging = false
    private var spot = FeedbackStore.spot(context)

    @SuppressLint("RtlHardcoded")
    private val params =
        WindowManager
            .LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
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

    /** The transparent room round the card for its shadow, in pixels. */
    private val room: Float get() = DockShadowRoom.value * context.resources.displayMetrics.density

    /** Puts the control up. False when the window was refused, and nothing is left behind. */
    fun show(): Boolean {
        if (view != null) return true
        val lifecycle = DockOwner().also { it.start() }
        val compose = ComposeView(host).apply { setContent { TestTrackTheme { Control() } } }
        val frame =
            DockFrame(host, ::onScreenChanged).apply {
                setViewTreeLifecycleOwner(lifecycle)
                setViewTreeSavedStateRegistryOwner(lifecycle)
                addView(compose)
            }
        // A new size (a strip came, the card opened) is placed back on its edge.
        frame.addOnLayoutChangeListener { v, l, t, r, b, ol, ot, or, ob ->
            if (!dragging && (r - l != or - ol || b - t != ob - ot)) place(v, animate = false)
        }
        val (x, y) = corner(frame)
        params.x = x
        params.y = y
        runCatching { windows.addView(frame, params) }.onFailure {
            Telemetry.broke("feedback_dock_add_view", it)
            lifecycle.stop()
            return false
        }
        view = frame
        owner = lifecycle
        return true
    }

    @Composable
    private fun Control() {
        val shown = FeedbackRun.state ?: return
        FeedbackDockContent(
            state = shown,
            onTake = FeedbackRun::take,
            onTakeAgain = FeedbackRun::takeAgain,
            onLeaveAgain = FeedbackRun::leaveAgain,
            onReopen = FeedbackRun::reopen,
            onStop = FeedbackRun::stop,
            onDrag = ::drag,
            onDragEnd = ::stick,
        )
    }

    /** Out of sight for the picture, and back. The window stays, so nothing is drawn again. */
    fun hideForPicture(hidden: Boolean) {
        params.alpha = if (hidden) 0f else 1f
        update()
    }

    fun hide() {
        animator?.cancel()
        view?.let { runCatching { windows.removeView(it) } }
        view = null
        owner?.stop()
        owner = null
        dragging = false
    }

    /** The app speaks another language: a control that is up is made again in it. */
    fun languageChanged() {
        val up = view != null
        hide()
        made = null
        if (up) show()
    }

    private fun drag(
        dx: Float,
        dy: Float,
    ) {
        dragging = true
        animator?.cancel()
        params.x += dx.toInt()
        params.y += dy.toInt()
        update()
    }

    /** Let go: stick to the edge nearest the control's centre, and remember it. */
    private fun stick() {
        val v = view ?: return
        if (!dragging) return
        dragging = false
        spot = stickTo(params.x + v.width / 2f, params.y + v.height / 2f, overlayScreen(host))
        FeedbackStore.keepSpot(context, spot)
        place(v, animate = true)
    }

    /** Turned, folded, or its bars moved: back onto its edge of the new screen, at once. */
    private fun onScreenChanged() {
        val v = view ?: return
        animator?.cancel()
        if (!dragging) return place(v, animate = false)
        // Under a finger: kept on the new screen. It sticks when let go.
        val s = overlayScreen(host)
        val r = room.toInt()
        params.x = params.x.coerceIn(-r, max(-r, s.width.toInt() - v.width + r))
        params.y = params.y.coerceIn(-r, max(-r, s.height.toInt() - v.height + r))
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
        val (x, y) = dockCorner(spot, v.width.toFloat(), v.height.toFloat(), overlayScreen(host), room)
        return x.toInt() to y.toInt()
    }

    private fun update() {
        view?.let { runCatching { windows.updateViewLayout(it, params) } }
    }
}
