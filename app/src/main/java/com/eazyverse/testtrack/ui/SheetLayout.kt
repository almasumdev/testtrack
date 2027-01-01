package com.eazyverse.testtrack.ui

import androidx.compose.animation.core.FloatSpringSpec
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import mkit.ui.Kit
import mkit.ui.KitMotion
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The three parts of a sheet, [head] over [body] over [foot]. Together they are as tall as what is in
 * them, up to the room under the status bar; as a page they grow from there to the whole window, and
 * [body] takes what the other two leave.
 *
 * When something in an open sheet changes its height, the sheet moves to the new one once: [foot] stays
 * on its bottom edge and [body] is cut at it until the room is there. Read as it is measured, so a frame
 * of either motion composes nothing.
 */
@Composable
internal fun SheetLayout(
    sheet: SheetState,
    statusBars: WindowInsets,
    modifier: Modifier,
    head: @Composable () -> Unit,
    foot: @Composable () -> Unit,
    body: @Composable () -> Unit,
) {
    val motion = Kit.motion
    Layout(listOf(head, foot, body), modifier) { (heads, foots, bodies), constraints ->
        val window = constraints.maxHeight
        val cap = (window - statusBars.getTop(this)).coerceAtLeast(0)
        val grown = sheet.full.value
        val short = !sheet.page && grown == 0f
        val from = if (sheet.natural > 0) min(sheet.natural, window) else cap
        val high = if (short) cap else (from + (window - from) * grown).roundToInt().coerceIn(0, window)

        val free = constraints.copy(minWidth = 0, minHeight = 0)
        val top = heads.map { it.measure(free.copy(maxHeight = high)) }
        val topHigh = top.sumOf { it.height }
        val end = foots.map { it.measure(free.copy(maxHeight = (high - topHigh).coerceAtLeast(0))) }
        val endHigh = end.sumOf { it.height }
        val room = (high - topHigh - endHigh).coerceAtLeast(0)
        val inside = bodies.map { it.measure(free.copy(minHeight = if (short) 0 else room, maxHeight = room)) }

        val shown =
            if (short) {
                val natural = topHigh + inside.sumOf { it.height } + endHigh
                sheet.ease
                    .to(natural, eases = sheet.settled, motion)
                    .coerceIn(0, cap)
                    .also { sheet.natural = it }
            } else {
                sheet.ease.stop()
                high
            }
        sheet.height = shown.toFloat()
        layout(constraints.maxWidth, shown) {
            var y = 0
            top.forEach {
                it.placeRelative(0, y)
                y += it.height
            }
            val open = (shown - topHigh - endHigh).coerceAtLeast(0)
            inside.forEach {
                if (it.height > open) {
                    it.placeRelativeWithLayer(0, topHigh) {
                        clip = true
                        shape = FirstRows(open)
                    }
                } else {
                    it.placeRelative(0, topHigh)
                }
            }
            y = shown - endHigh
            end.forEach {
                it.placeRelative(0, y)
                y += it.height
            }
        }
    }
}

/** The top [high] px of a part, and nothing under them. */
private data class FirstRows(
    private val high: Int,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline = Outline.Rectangle(Rect(0f, 0f, size.width, high.toFloat()))
}

/**
 * Takes a height to where it has to be, on the kit's spring for sizes. Its own frame loop, so a height
 * that moves by itself (a button row that swaps) only moves the end of the one motion under way.
 */
internal class HeightEase(
    private val scope: CoroutineScope,
) {
    /** Where it goes, and how far what shows is from there. */
    private var goal = -1
    private var off = 0f
    private var speed = 0f
    private var job: Job? = null

    /** Told to the measuring that [off] moved. [off] itself is changed while measuring, so it is no state. */
    private var frame by mutableIntStateOf(0)

    /** What to show on the way to [next]. Call it while measuring. */
    fun to(
        next: Int,
        eases: Boolean,
        motion: KitMotion,
    ): Int {
        frame
        if (goal >= 0 && next != goal) {
            if (eases) {
                off += goal - next
                if (job?.isActive != true) job = scope.launch { run(FloatSpringSpec(motion.sizeDamping, motion.sizeStiffness)) }
            } else {
                stop()
            }
        }
        goal = next
        return next + off.roundToInt()
    }

    fun stop() {
        job?.cancel()
        off = 0f
        speed = 0f
    }

    private suspend fun run(spring: FloatSpringSpec) {
        val scale = scope.coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        var last = withFrameNanos { it }
        while (abs(off) >= 0.5f || abs(speed) >= STILL) {
            // With the phone's animations off it is there at once.
            if (scale == 0f) break
            val now = withFrameNanos { it }
            val passed = ((now - last) / scale).toLong()
            last = now
            val was = off
            off = spring.getValueFromNanos(passed, was, 0f, speed)
            speed = spring.getVelocityFromNanos(passed, was, 0f, speed)
            frame++
        }
        off = 0f
        speed = 0f
        frame++
    }
}

/** Slower than this, in px a second, it has arrived. */
private const val STILL = 20f
