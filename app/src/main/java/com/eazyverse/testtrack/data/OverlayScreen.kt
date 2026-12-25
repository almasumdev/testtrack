package com.eazyverse.testtrack.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.view.Surface
import android.view.WindowInsets
import android.view.WindowManager
import com.eazyverse.testtrack.domain.DockScreen
import kotlin.math.max

/** The size of the status bar's and navigation bar's gaps, in each direction, as the phone says it. */
private class Bars(
    val top: Float,
    val bottom: Float,
    val left: Float,
    val right: Float,
)

/**
 * The context a floating window is added through. From Android 11 a window context follows the
 * display: its metrics, insets and configuration turn with the phone, which a service or the
 * application context does not. Below that the given context is all there is. Either way it speaks
 * the app's language, so the control's words and layout direction match the app.
 */
fun overlayContext(context: Context): Context = AppLanguage.dress(displayContext(context))

private fun displayContext(context: Context): Context {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return context
    return runCatching {
        val displays = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val display = displays.getDisplay(Display.DEFAULT_DISPLAY)
        // createWindowContext(display, type, options) is API 31; this pair works from 30.
        context.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
    }.getOrElse {
        Telemetry.broke("overlay_window_context", it)
        context
    }
}

/**
 * The screen a floating control lives on, in the overlay window's own coordinates: its size, the
 * system bars and display cutout on all four sides it should stay clear of, and the small gap it
 * keeps from the edge. Read fresh every time, so it is right after a turn.
 *
 * Shared by every control that floats over another app (the night's testing control and the
 * review's camera button), so they stick to the same edges in the same way. Pass an
 * [overlayContext] so the numbers follow the display.
 */
fun overlayScreen(context: Context): DockScreen {
    val res = context.resources
    val windows = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    val margin = 4 * res.displayMetrics.density
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val metrics = windows.currentWindowMetrics
        val bounds = metrics.bounds
        val bars = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
        val ins = metrics.windowInsets.getInsetsIgnoringVisibility(bars)
        val none = ins.top == 0 && ins.bottom == 0 && ins.left == 0 && ins.right == 0
        val found =
            if (none) {
                resourceBars(context, rotation = null)
            } else {
                Bars(ins.top.toFloat(), ins.bottom.toFloat(), ins.left.toFloat(), ins.right.toFloat())
            }
        return DockScreen(
            width = bounds.width().toFloat(),
            height = bounds.height().toFloat(),
            top = found.top,
            bottom = found.bottom,
            margin = margin,
            left = found.left,
            right = found.right,
        )
    }

    @Suppress("DEPRECATION")
    val display = windows.defaultDisplay

    @Suppress("DEPRECATION")
    val dm = DisplayMetrics().also { display.getRealMetrics(it) }
    val bars = resourceBars(context, display.rotation)
    return DockScreen(
        width = dm.widthPixels.toFloat(),
        height = dm.heightPixels.toFloat(),
        top = bars.top,
        bottom = bars.bottom,
        margin = margin,
        left = bars.left,
        right = bars.right,
    )
}

/**
 * The bars from the phone's own sizes, for Android 10 and below (and as a last resort above). The
 * status bar is on top. The navigation bar is at the bottom in portrait and on a tablet, and on the
 * right when the phone is turned a quarter one way ([Surface.ROTATION_90]) or the left the other
 * way ([Surface.ROTATION_270]). A cutout adds its own safe inset where the system reports one.
 */
private fun resourceBars(
    context: Context,
    rotation: Int?,
): Bars {
    val res = context.resources

    @SuppressLint("DiscouragedApi", "InternalInsetResource")
    fun dimen(name: String) = res.getIdentifier(name, "dimen", "android").takeIf { it > 0 }?.let { res.getDimension(it) } ?: 0f

    val tablet = res.configuration.smallestScreenWidthDp >= 600
    val landscape = res.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val turned = rotation ?: if (landscape) Surface.ROTATION_90 else Surface.ROTATION_0
    val side = !tablet && (turned == Surface.ROTATION_90 || turned == Surface.ROTATION_270)
    val nav = if (side) dimen("navigation_bar_width") else dimen("navigation_bar_height")
    var top = dimen("status_bar_height")
    var left = if (side && turned == Surface.ROTATION_270) nav else 0f
    var right = if (side && turned == Surface.ROTATION_90) nav else 0f
    val bottom = if (side) 0f else nav
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        @Suppress("DEPRECATION")
        val cutout = (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.cutout
        if (cutout != null) {
            top = max(top, cutout.safeInsetTop.toFloat())
            left = max(left, cutout.safeInsetLeft.toFloat())
            right = max(right, cutout.safeInsetRight.toFloat())
            return Bars(top, max(bottom, cutout.safeInsetBottom.toFloat()), left, right)
        }
    }
    return Bars(top, bottom, left, right)
}
