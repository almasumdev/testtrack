package com.eazyverse.testtrack.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minimize2
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.tabular
import kotlin.math.max

/*
 * The testing control, as drawn over the app being tested.
 *
 * Plain values in, taps out: the window that hosts it (VisitDockWindow) owns the dragging and the
 * sticking to an edge, and the round owns the clock. Flat on the top or bottom of the screen,
 * upright on a side, and it opens the same way it lies.
 */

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

/** The testing control on its stage ([DockStage]), closed or open. */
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
    DockStage(
        open = ui.open,
        openCorner = OpenCorner,
        places = { sizes, w, h -> sizes.heldAt(ui.anchorX, ui.anchorY, w, h) },
        onDrag = onDrag,
        onDragEnd = onDragEnd,
        onSizes = onSizes,
        onSettled = onSettled,
        upright = ui.upright,
        closed = { ClosedBody(ui, onToggleOpen, onPlayPause) },
    ) {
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
        // One gap, [DockTouchInset], round every item: the button's slot has it on all its sides.
        Column(
            Modifier.width(DockTouch).clickable(onClick = onToggleOpen).padding(top = DockTouchInset),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(DockTouchInset)) {
                Ring(ui)
                if (away) {
                    DockLine(stringResource(R.string.dock_away))
                } else if (!ui.single) {
                    DockLine(count(ui), figures = true)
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

/** How wide an open card is, lying along the top or bottom and standing on a side. */
internal val OPEN_FLAT_WIDTH = 276.dp
internal val OPEN_SIDE_WIDTH = 232.dp

private val OpenCorner = 22.dp

/** The open card's padding on every side. */
private val DockPad = 12.dp

/**
 * The room a long name leaves at its end for the minimise icon: the icon is drawn 32 from the card's
 * edge, so this ends the name one [DockItemGap] short of it.
 */
private val MinimiseRoom = 32.dp - DockPad + DockItemGap

/** Moves the minimise slot down so its icon is level with the ring's centre, not the card's top. */
private val MinimiseDrop = DockPad + DockRound / 2 - DockTouch / 2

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
                        tr(R.string.dock_come_back_to, ui.app),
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
internal fun Modifier.tighten(by: Dp): Modifier =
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
internal fun Modifier.fitScreen(): Modifier {
    val scroll = rememberScrollState()
    val max = (LocalConfiguration.current.screenHeightDp - 48).coerceAtLeast(120)
    return heightIn(max = max.dp).verticalScroll(scroll, enabled = scroll.maxValue > 0)
}

/** Quiet corner icon that closes the open card: 16 to look at, 48 to touch, no fill. */
@Composable
internal fun MinimiseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.size(DockTouch).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Lucide.Minimize2, stringResource(R.string.dock_make_smaller), Modifier.size(16.dp), tint = Tt.colors.text4)
    }
}

/** The labelled parts of an app's sign-in note, or the whole note when it has none. */
fun signInParts(notes: String): List<SignInPart> {
    if (notes.isBlank()) return emptyList()
    val read = readSignIn(notes) ?: return listOf(SignInPart(tr(R.string.sys_dock_sign_in), plainNote(notes)))
    return listOfNotNull(
        read.username.takeIf { it.isNotBlank() }?.let { SignInPart(tr(R.string.sys_dock_username), it) },
        read.password.takeIf { it.isNotBlank() }?.let { SignInPart(tr(R.string.sys_dock_password), it, secret = true) },
        read.also.takeIf { it.isNotBlank() }?.let { SignInPart(tr(R.string.sys_dock_also), it) },
    )
}
