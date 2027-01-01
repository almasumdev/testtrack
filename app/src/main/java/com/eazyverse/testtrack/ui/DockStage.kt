package com.eazyverse.testtrack.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * What every control that floats over another app stands on: its card, the drag, and the one beat in
 * which it opens and closes. The testing control and the feedback control are both drawn on it, and
 * both windows are a [com.eazyverse.testtrack.viewmodel.DockFloat].
 */

/**
 * Transparent room the window keeps around the card so its shadow is not cut off by the window's
 * edge. Kept small on purpose: the room is part of the window, and a touch in it is caught by the
 * control instead of reaching the app underneath. It is enough for [DockCardShadow].
 */
val DockShadowRoom = 12.dp

/** The card's shadow depth: a soft lift whose reach (about this far down, less to the sides) fits in [DockShadowRoom]. */
val DockCardShadow = 6.dp

/**
 * The gap between the card and the window's edge before the shadow room was added. The window
 * placement still counts it as part of the gap to the screen edge, so the card has not moved.
 */
val DockCardGap = 8.dp

/** The card's sizes in pixels, closed and open, for the window to size itself by before a morph. */
data class DockSizes(
    val closedW: Int,
    val closedH: Int,
    val openW: Int,
    val openH: Int,
    /** How much of the closed card's length is a part that comes and goes, and which way it stands. */
    val part: Int = 0,
    val upright: Boolean = true,
)

/** The closed and the open card's corners inside the window, less its shadow room, in pixels. */
data class DockPlaces(
    val closedX: Float,
    val closedY: Float,
    val openX: Float,
    val openY: Float,
)

/** The places that hold both at the same point of a stage [w] by [h], as shares of their own size. */
internal fun DockSizes.heldAt(
    x: Float,
    y: Float,
    w: Int,
    h: Int,
) = DockPlaces(x * (w - closedW), y * (h - closedH), x * (w - openW), y * (h - openH))

/** One calm beat for opening and closing: the card changes size, then the inside fades. */
internal const val DOCK_MORPH_MS = 240

/** The share of the beat the card spends changing size; the rest is the open content's fade. */
private const val SIZE_END = 0.7f

/** The share of the beat, at its closed end, the closed content is on screen for. */
private const val CLOSED_FADE = 0.3f

private val ClosedCorner = 24.dp

private fun sizeProgress(t: Float): Float = FastOutSlowInEasing.transform((t / SIZE_END).coerceIn(0f, 1f))

/**
 * Opening and closing is one animated value, from 0 (closed) to 1
 * (open). The card grows from the edge it is docked to over the first part, then the open content
 * fades in; closing is the same run backwards, the content fading out first.
 *
 * Both the closed and the open content are always measured. The stage reports the larger of the two
 * while the value is between, so the window (which wraps this, or holds the size itself) stays one
 * size for the whole beat, and the card runs inside it from the one place to the other ([places]).
 * Those are the places the window's own placement gives the two, so the card never leaves its edge.
 */
@Composable
internal fun DockStage(
    open: Boolean,
    openCorner: Dp,
    places: (DockSizes, Int, Int) -> DockPlaces,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onSizes: (DockSizes) -> Unit,
    onSettled: () -> Unit,
    upright: Boolean,
    /** How much of the closed card's length comes and goes, see [DockSizes.part]. */
    part: Dp = 0.dp,
    /**
     * The window sets its own size from [onSizes] and does not wrap the card, so the card is measured
     * against the screen and not against the window it has outgrown.
     */
    steady: Boolean = false,
    closed: @Composable () -> Unit,
    opened: @Composable BoxScope.() -> Unit,
) {
    val moved by rememberUpdatedState(onDrag)
    val dropped by rememberUpdatedState(onDragEnd)
    val drag =
        Modifier.pointerInput(Unit) {
            detectDragGestures(onDragEnd = { dropped() }, onDragCancel = { dropped() }) { change, amount ->
                change.consume()
                moved(amount)
            }
        }
    val morph =
        animateFloatAsState(
            if (open) 1f else 0f,
            tween(DOCK_MORPH_MS, easing = LinearEasing),
            label = "dock morph",
            finishedListener = { onSettled() },
        )
    val screen = LocalConfiguration.current
    Box(Modifier.padding(DockShadowRoom).then(drag)) {
        Layout(
            content = {
                DockChrome(morph, openCorner)
                Box(Modifier.clip(RoundedCornerShape(ClosedCorner))) { closed() }
                Box(Modifier.clip(RoundedCornerShape(openCorner)), content = opened)
            },
        ) { measurables, constraints ->
            val loose =
                if (steady) {
                    val around = DockShadowRoom.roundToPx() * 2
                    Constraints(
                        maxWidth = screen.screenWidthDp.dp.roundToPx() - around,
                        maxHeight = screen.screenHeightDp.dp.roundToPx() - around,
                    )
                } else {
                    constraints.copy(minWidth = 0, minHeight = 0)
                }
            val small = measurables[1].measure(loose)
            val large = measurables[2].measure(loose)
            val sizes = DockSizes(small.width, small.height, large.width, large.height, part.roundToPx(), upright)
            onSizes(sizes)
            val t = morph.value
            val s = sizeProgress(t)

            // At rest the stage is exactly the card; in between it is the larger of the two sizes.
            fun rest(
                closed: Int,
                open: Int,
            ) = when {
                t <= 0f -> closed
                t >= 1f -> open
                else -> max(closed, open)
            }
            val w = max(rest(small.width, large.width), constraints.minWidth).coerceAtMost(constraints.maxWidth)
            val h = max(rest(small.height, large.height), constraints.minHeight).coerceAtMost(constraints.maxHeight)
            val at = places(sizes, w, h)
            // By its edges, so an edge both cards share stands still.
            val left = lerp(at.closedX, at.openX, s).roundToInt()
            val top = lerp(at.closedY, at.openY, s).roundToInt()
            val right = lerp(at.closedX + small.width, at.openX + large.width, s).roundToInt()
            val bottom = lerp(at.closedY + small.height, at.openY + large.height, s).roundToInt()
            val card = measurables[0].measure(Constraints.fixed(max(0, right - left), max(0, bottom - top)))
            val closedAlpha = 1f - (t / CLOSED_FADE).coerceIn(0f, 1f)
            val openAlpha = ((t - SIZE_END) / (1f - SIZE_END)).coerceIn(0f, 1f)
            layout(w, h) {
                card.place(left, top)
                // Content that is not showing is not placed, so it takes no touch either.
                if (closedAlpha > 0f) {
                    val x = at.closedX.roundToInt()
                    val y = at.closedY.roundToInt()
                    if (closedAlpha >= 1f) small.place(x, y) else small.placeWithLayer(x, y) { alpha = closedAlpha }
                }
                if (openAlpha > 0f) {
                    val x = at.openX.roundToInt()
                    val y = at.openY.roundToInt()
                    if (openAlpha >= 1f) large.place(x, y) else large.placeWithLayer(x, y) { alpha = openAlpha }
                }
            }
        }
    }
}

/** The card itself: shadow, glass and border, sized by the stage; its corners ease from pill to card. */
@Composable
private fun DockChrome(
    morph: State<Float>,
    openCorner: Dp,
) {
    Box(Modifier.dockCard(RoundedCornerShape(lerp(ClosedCorner, openCorner, sizeProgress(morph.value)))))
}
