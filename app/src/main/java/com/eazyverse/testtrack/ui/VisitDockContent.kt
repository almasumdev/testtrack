package com.eazyverse.testtrack.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minimize2
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.tabular
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * The testing control, as drawn over the app being tested.
 *
 * Plain values in, taps out: the window that hosts it (VisitDockWindow) owns the dragging and the
 * sticking to an edge, and the round owns the clock. Flat on the top or bottom of the screen,
 * upright on a side, and it opens the same way it lies.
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

/** Where the app being tested is in its visit: being opened, counting, off screen, or being saved. */
enum class DockPhase { OPENING, RUNNING, AWAY, SAVING }

/** Everything the control shows. */
data class DockUi(
    val app: String,
    /** Its place in tonight's round, from zero, and how many there are. */
    val index: Int,
    val total: Int,
    val secondsLeft: Int,
    val paused: Boolean,
    /** Ten seconds are in: the ring is full and the button goes on to the next app. */
    val counted: Boolean,
    /** Its picture, taken somewhere in the second ten seconds: taken, could not be, or not yet. */
    val picture: Boolean? = null,
    /** How long each app is open for, which the ring fills over. */
    val totalSeconds: Int = 20,
    /** The app's sign-in for testers: labelled parts, or the whole note when it has no labels. */
    val signIn: List<SignInPart>,
    val upright: Boolean,
    val open: Boolean,
    /** One app opened on its own: no next app, so once counted the button goes back to TestTrack. */
    val single: Boolean = false,
    /**
     * Where along the card's own width and height its docked edge holds it, from 0 (left, top) to 1
     * (right, bottom): the point that stays put while the card grows and shrinks.
     */
    val anchorX: Float = 0f,
    val anchorY: Float = 0f,
    /**
     * The app's time on the clock at [clockAt] (SystemClock.elapsedRealtime), so the ring can fill
     * smoothly between the whole-second pushes. A [clockAt] of zero means no start point: the ring
     * then fills by the whole second.
     */
    val clockMs: Long = 0,
    val clockAt: Long = 0,
    /** The clock is running now, so the ring keeps filling from [clockAt]. */
    val running: Boolean = false,
    val phase: DockPhase = DockPhase.RUNNING,
    /** Recorded and held on screen: the button moves on (or goes back) instead of waiting. */
    val held: Boolean = false,
    /** This visit gets a picture (a crew app of a round with the camera on), so it waits for it. */
    val takesPicture: Boolean = false,
)

/** The card's sizes in pixels, closed and open, for the window to size itself by before a morph. */
data class DockSizes(
    val closedW: Int,
    val closedH: Int,
    val openW: Int,
    val openH: Int,
)

/** One calm beat for opening and closing: the card changes size, then the inside fades. */
internal const val DOCK_MORPH_MS = 240

/** The share of the beat the card spends changing size; the rest is the open content's fade. */
private const val SIZE_END = 0.7f

/** The share of the beat, at its closed end, the closed content is on screen for. */
private const val CLOSED_FADE = 0.3f

private val ClosedShape = RoundedCornerShape(24.dp)
private val OpenShape = RoundedCornerShape(22.dp)

private fun sizeProgress(t: Float): Float = FastOutSlowInEasing.transform((t / SIZE_END).coerceIn(0f, 1f))

/**
 * Opening and closing is one animated value, [morph], from 0 (closed) to 1 (open). The card grows
 * from the edge it is docked to over the first part, then the open content fades in; closing is the
 * same run backwards, the content fading out first.
 *
 * Both the closed and the open content are always measured. The stage reports the larger of the two
 * while the value is between, so the window (which wraps this) stays one size for the whole beat,
 * and the card is placed inside it on the docked edge at the point [DockUi.anchorX] and
 * [DockUi.anchorY] give. That is the same place the window's own placement would give a card of the
 * size it has at that moment, so the card never leaves its edge.
 */
@Composable
fun VisitDockContent(
    ui: DockUi,
    onToggleOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onCopy: (String) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onSizes: (DockSizes) -> Unit = {},
    onSettled: () -> Unit = {},
    onCancelRun: () -> Unit = {},
    /** Types a sign-in part into the app on screen; false when it could not, and the tap copies it instead. */
    onFill: (String) -> Boolean = { false },
) {
    val drag =
        Modifier.pointerInput(Unit) {
            detectDragGestures(onDragEnd = onDragEnd, onDragCancel = onDragEnd) { change, amount ->
                change.consume()
                onDrag(amount)
            }
        }
    val morph =
        animateFloatAsState(
            if (ui.open) 1f else 0f,
            tween(DOCK_MORPH_MS, easing = LinearEasing),
            label = "dock morph",
            finishedListener = { onSettled() },
        )
    Box(Modifier.padding(DockShadowRoom).then(drag)) {
        Layout(
            content = {
                DockChrome(morph)
                Box(Modifier.clip(ClosedShape)) { ClosedBody(ui, onToggleOpen, onPlayPause) }
                Box(Modifier.clip(OpenShape)) {
                    OpenCard(
                        ui,
                        if (ui.upright) OPEN_SIDE_WIDTH else OPEN_FLAT_WIDTH,
                        ui.upright,
                        onToggleOpen,
                        onPlayPause,
                        onCancelRun,
                        onCopy,
                        onFill,
                    )
                    MinimiseButton(onToggleOpen, Modifier.align(Alignment.TopEnd).padding(top = MinimiseDrop))
                }
            },
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val closed = measurables[1].measure(loose)
            val open = measurables[2].measure(loose)
            onSizes(DockSizes(closed.width, closed.height, open.width, open.height))
            val t = morph.value
            val s = sizeProgress(t)
            val cardW = lerp(closed.width, open.width, s)
            val cardH = lerp(closed.height, open.height, s)
            // At rest the stage is exactly the card; in between it is the larger of the two sizes.
            val restW =
                if (t <= 0f) {
                    closed.width
                } else if (t >= 1f) {
                    open.width
                } else {
                    max(closed.width, open.width)
                }
            val restH =
                if (t <= 0f) {
                    closed.height
                } else if (t >= 1f) {
                    open.height
                } else {
                    max(closed.height, open.height)
                }
            val w = max(restW, constraints.minWidth).coerceAtMost(constraints.maxWidth)
            val h = max(restH, constraints.minHeight).coerceAtMost(constraints.maxHeight)
            val card = measurables[0].measure(Constraints.fixed(cardW, cardH))
            val closedAlpha = 1f - (t / CLOSED_FADE).coerceIn(0f, 1f)
            val openAlpha = ((t - SIZE_END) / (1f - SIZE_END)).coerceIn(0f, 1f)
            layout(w, h) {
                val cx = (ui.anchorX * (w - cardW)).roundToInt()
                val cy = (ui.anchorY * (h - cardH)).roundToInt()
                card.place(cx, cy)
                // Content that is not showing is not placed, so it takes no touch either.
                if (closedAlpha > 0f) {
                    val x = cx + (ui.anchorX * (cardW - closed.width)).roundToInt()
                    val y = cy + (ui.anchorY * (cardH - closed.height)).roundToInt()
                    if (closedAlpha >= 1f) closed.place(x, y) else closed.placeWithLayer(x, y) { alpha = closedAlpha }
                }
                if (openAlpha > 0f) {
                    val x = cx + (ui.anchorX * (cardW - open.width)).roundToInt()
                    val y = cy + (ui.anchorY * (cardH - open.height)).roundToInt()
                    if (openAlpha >= 1f) open.place(x, y) else open.placeWithLayer(x, y) { alpha = openAlpha }
                }
            }
        }
    }
}

/** The card itself: shadow, glass and border, sized by the stage; its corners ease from pill to card. */
@Composable
private fun DockChrome(morph: State<Float>) {
    val t = Tt.colors
    val shape = RoundedCornerShape(lerp(24.dp, 22.dp, sizeProgress(morph.value)))
    Box(
        Modifier
            .shadow(DockCardShadow, shape)
            .clip(shape)
            .background(t.glass)
            .border(1.dp, t.glassBorder, shape),
    )
}

/**
 * The small control: the ring, the app and the one button, flat on the top or bottom, upright on a
 * side. Its second line is only a count, or what to do when the app is not on screen.
 */
@Composable
private fun ClosedBody(
    ui: DockUi,
    onToggleOpen: () -> Unit,
    onPlayPause: () -> Unit,
) {
    val t = Tt.colors
    val away = ui.phase == DockPhase.AWAY
    if (ui.upright) {
        // One visible gap between every item (and top and bottom). The button's 48 touch slot has
        // a few dp of nothing around its 34 circle, so that part counts toward the gap above and below it.
        Column(
            Modifier.width(DockTouch).clickable(onClick = onToggleOpen).padding(top = DockItemGap, bottom = DockSlotGap),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DockSlotGap),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(DockItemGap)) {
                Ring(ui)
                if (away) {
                    Text(
                        stringResource(R.string.dock_away),
                        Modifier.padding(horizontal = 4.dp),
                        style = TextStyles.DeveloperStyle,
                        color = t.text4,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (!ui.single) {
                    Text(count(ui), style = TextStyles.DeveloperStyle.tabular(), color = t.text4, maxLines = 1)
                }
                if (ui.signIn.isNotEmpty()) SignInKey()
            }
            PlayPause(ui, onPlayPause)
        }
    } else {
        // The start margin is the button slot's own spare room, so the ring has the same margin
        // on the left as above and below it; the button's slot is the margin on the right.
        Row(
            Modifier.clickable(onClick = onToggleOpen).padding(start = DockTouchInset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DockSlotGap),
        ) {
            // The text gives way: the button is measured first and keeps its size, and a long
            // name (or a large font) ends in dots instead of pushing the button out of the pill.
            Row(
                Modifier.weight(1f, fill = false),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DockItemGap),
            ) {
                Ring(ui)
                Column(Modifier.weight(1f, fill = false).widthIn(max = 150.dp)) {
                    Text(
                        ui.app,
                        style = MaterialTheme.typography.titleSmall,
                        color = t.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (away) {
                        Text(
                            stringResource(R.string.dock_come_back),
                            style = TextStyles.DeveloperStyle,
                            color = t.text4,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else if (!ui.single) {
                        Text(count(ui), style = TextStyles.DeveloperStyle.tabular(), color = t.text4, maxLines = 1)
                    }
                }
                if (ui.signIn.isNotEmpty()) SignInKey()
            }
            PlayPause(ui, onPlayPause)
        }
    }
}

/** Where the app is in tonight's round, as the card writes it: 2/5. */
private fun count(ui: DockUi) = "${ui.index + 1}/${ui.total}"

private val OPEN_FLAT_WIDTH = 276.dp
private val OPEN_SIDE_WIDTH = 232.dp

/** The open card's padding on every side. */
private val DockPad = 12.dp

/**
 * The room a long name leaves at its end for the minimise icon: the icon is drawn 32 from the card's
 * edge, so this ends the name one [DockItemGap] short of it.
 */
private val MinimiseRoom = 32.dp - DockPad + DockItemGap

/** Moves the minimise slot down so its icon is level with the ring's centre, not the card's top. */
private val MinimiseDrop = DockPad + 17.dp - 24.dp

/**
 * The open card, one for both edges. [stacked] (on a side) puts the two buttons one under the
 * other; on the top or bottom they sit side by side. Text only where the tester has to act: the
 * ring, the count and the button say the rest.
 */
@Composable
private fun OpenCard(
    ui: DockUi,
    width: Dp,
    stacked: Boolean,
    onToggleOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onCancelRun: () -> Unit,
    onCopy: (String) -> Unit,
    onFill: (String) -> Boolean,
) {
    val t = Tt.colors
    Column(Modifier.width(width).fitScreen().padding(DockPad), verticalArrangement = Arrangement.spacedBy(DockItemGap)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggleOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DockItemGap),
        ) {
            Ring(ui)
            // End room so a long name stops before the minimise icon in the corner.
            Column(Modifier.weight(1f).padding(end = MinimiseRoom)) {
                Row(horizontalArrangement = Arrangement.spacedBy(DockItemGap)) {
                    Text(
                        ui.app.isolated(),
                        Modifier.weight(1f).alignByBaseline(),
                        style = MaterialTheme.typography.titleSmall,
                        color = t.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!ui.single) {
                        Text(
                            count(ui),
                            Modifier.alignByBaseline(),
                            style = TextStyles.DeveloperStyle.tabular(),
                            color = t.text4,
                            maxLines = 1,
                        )
                    }
                }
                if (ui.phase == DockPhase.AWAY) {
                    Text(
                        stringResource(R.string.dock_come_back_to, ui.app),
                        style = TextStyles.DeveloperStyle,
                        color = t.text4,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (ui.signIn.isNotEmpty()) {
            // Each row has a 48 touch slot around a shorter drawing; the slot's spare room is taken
            // off the gaps so the rows are DockItemGap apart as drawn, and off the ends of the block.
            val spare = signInSpare(stacked)
            Column(Modifier.tighten(spare), verticalArrangement = Arrangement.spacedBy(DockItemGap - spare * 2)) {
                ui.signIn.forEach { SignInLine(it, upright = stacked, onCopy = onCopy, onFill = onFill) }
            }
        }
        val cancel = ui.kind() != DockKind.BACK
        // The same for the buttons: 40 drawn in a 48 slot.
        Column(Modifier.tighten(MainButtonSpare)) {
            if (stacked) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DockItemGap - MainButtonSpare * 2)) {
                    MainButton(ui, onPlayPause, Modifier.fillMaxWidth())
                    if (cancel) CancelRunButton(onCancelRun, Modifier.fillMaxWidth())
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DockItemGap)) {
                    if (cancel) CancelRunButton(onCancelRun, Modifier.weight(1f))
                    MainButton(ui, onPlayPause, Modifier.weight(1f))
                }
            }
        }
    }
}

/** Draws a column [by] shorter at the top and at the bottom than it measures. */
private fun Modifier.tighten(by: Dp): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val cut = by.roundToPx()
        layout(placeable.width, (placeable.height - 2 * cut).coerceAtLeast(0)) { placeable.place(0, -cut) }
    }

/**
 * Keeps an open card inside a short screen (a phone on its side): never taller than the screen less
 * 48dp, and it scrolls when its content is taller than that. The scroll is only on when there is
 * something to scroll, so it does not take the drag that moves the control.
 */
@Composable
private fun Modifier.fitScreen(): Modifier {
    val scroll = rememberScrollState()
    val max = (LocalConfiguration.current.screenHeightDp - 48).coerceAtLeast(120)
    return heightIn(max = max.dp).verticalScroll(scroll, enabled = scroll.maxValue > 0)
}

/** Quiet corner icon that closes the open card: 16 to look at, 48 to touch, no fill. */
@Composable
private fun MinimiseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.size(DockTouch).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Lucide.Minimize2, stringResource(R.string.dock_make_smaller), Modifier.size(16.dp), tint = Tt.colors.text4)
    }
}

/** The labelled parts of an app's sign-in note, or the whole note when it has none. */
fun signInParts(notes: String): List<SignInPart> {
    if (notes.isBlank()) return emptyList()
    val read = readSignIn(notes) ?: return listOf(SignInPart(tr(R.string.sys_dock_sign_in), notes.trim()))
    return listOfNotNull(
        read.username.takeIf { it.isNotBlank() }?.let { SignInPart(tr(R.string.sys_dock_username), it) },
        read.password.takeIf { it.isNotBlank() }?.let { SignInPart(tr(R.string.sys_dock_password), it, secret = true) },
        read.also.takeIf { it.isNotBlank() }?.let { SignInPart(tr(R.string.sys_dock_also), it) },
    )
}
