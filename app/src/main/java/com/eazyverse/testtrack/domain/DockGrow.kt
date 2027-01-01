package com.eazyverse.testtrack.domain

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/*
 * Where a floating control goes when a part of it comes and goes, such as the feedback control's
 * green part with the last picture. Its button is at one end and must not move under the finger, so
 * that end is what is held: the lower end of an upright control, the end the lines run to of a flat
 * one. Whatever is added grows away from it. Beside [dockCorner], and as plain as it.
 */

/** A control's place on the screen, in whole pixels. */
data class DockBox(
    val x: Float,
    val y: Float,
    val width: Int,
    val height: Int,
) {
    val right: Float get() = x + width
    val bottom: Float get() = y + height

    /** The smallest box round this one and [other]. */
    fun with(other: DockBox): DockBox {
        val left = min(x, other.x)
        val top = min(y, other.y)
        return DockBox(left, top, (max(right, other.right) - left).toInt(), (max(bottom, other.bottom) - top).toInt())
    }
}

/** Where [dockCorner] puts a control of this size, as a box. */
fun dockBox(
    spot: DockSpot,
    width: Int,
    height: Int,
    screen: DockScreen,
): DockBox {
    val (x, y) = dockCorner(spot, width.toFloat(), height.toFloat(), screen)
    return DockBox(floor(x), floor(y), width, height)
}

/**
 * The end a control is held by at [spot]: its bottom when upright, else its right, or its left where
 * the lines run [rightToLeft]. [part] of its length is what comes and goes, and does not count.
 */
fun dockEnd(
    spot: DockSpot,
    width: Int,
    height: Int,
    part: Int,
    screen: DockScreen,
    rightToLeft: Boolean,
): Float {
    if (spot.edge.upright) return dockBox(spot, width, height - part, screen).bottom
    val box = dockBox(spot, width - part, height, screen)
    return if (rightToLeft) box.x else box.right
}

/** A control of this size held by its [end]. Only where it has no room to grow is it pushed back on screen. */
fun dockGrown(
    spot: DockSpot,
    width: Int,
    height: Int,
    end: Float,
    screen: DockScreen,
    rightToLeft: Boolean,
): DockBox {
    val box = dockBox(spot, width, height, screen)
    val m = screen.margin
    if (spot.edge.upright) return box.copy(y = floor(max(end - height, screen.top + m)))
    val least = screen.left + m
    val most = screen.width - screen.right - m - width
    return box.copy(x = floor(if (rightToLeft) max(min(end, most), least) else max(end - width, least)))
}

/**
 * The open card that [closed] becomes: where [dockCorner] puts it, moved no further than it takes for
 * the one to lie inside the other, so the card only grows or only shrinks on each side.
 */
fun dockOpened(
    spot: DockSpot,
    closed: DockBox,
    width: Int,
    height: Int,
    screen: DockScreen,
): DockBox {
    val box = dockBox(spot, width, height, screen)

    fun nest(
        at: Float,
        start: Float,
        end: Float,
    ) = at.coerceIn(min(start, end), max(start, end))
    return box.copy(
        x = nest(box.x, closed.x, closed.right - width),
        y = nest(box.y, closed.y, closed.bottom - height),
    )
}

/**
 * How far along [spot]'s edge a control dropped at [box] is, so that it is put back just there.
 * [part] of its length is the part that comes and goes.
 */
fun dockAlong(
    spot: DockSpot,
    box: DockBox,
    part: Int,
    screen: DockScreen,
    rightToLeft: Boolean,
): Float {
    val m = screen.margin
    val (from, free) =
        if (spot.edge.upright) {
            box.y + part - screen.top - m to screen.height - screen.top - screen.bottom - 2 * m - (box.height - part)
        } else {
            val start = if (rightToLeft) box.x else box.x + part
            start - screen.left - m to screen.width - screen.left - screen.right - 2 * m - (box.width - part)
        }
    return if (free <= 0f) 0f else (from / free).coerceIn(0f, 1f)
}
