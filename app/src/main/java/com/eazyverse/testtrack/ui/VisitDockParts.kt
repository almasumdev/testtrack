package com.eazyverse.testtrack.ui

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.tabular
import kotlinx.coroutines.delay

/*
 * The pieces of the testing control the card is made of: the ring, the sign-in lines, the key
 * chip and the main and cancel buttons. Beside [VisitDockContent], which lays them out and morphs
 * the card.
 */

/** The one visible gap between the dock's items, and the open card's section gap. */
internal val DockItemGap = 8.dp

/** The size a touch target has: the small button, the open card's buttons and the sign-in rows sit in it. */
internal val DockTouch = 48.dp

/** The small round button as drawn. */
private val DockRound = 34.dp

/** The room around the small button inside its touch slot, which nothing is drawn in. */
internal val DockTouchInset = (DockTouch - DockRound) / 2

/** [DockItemGap] less that room: the gap to put in front of the small button so the drawn gap is [DockItemGap]. */
internal val DockSlotGap = DockItemGap - DockTouchInset

private val MainButtonHeight = 40.dp

/** The room above and below an open-card button inside its touch slot. */
internal val MainButtonSpare = (DockTouch - MainButtonHeight) / 2

private val SignInMinHeight = 40.dp

/** The room above and below a sign-in row inside its touch slot: none when the two lines already fill it. */
internal fun signInSpare(upright: Boolean): Dp = if (upright) 0.dp else (DockTouch - SignInMinHeight) / 2

/**
 * The app's twenty seconds as a ring: filling while it is open, full and green once it counts.
 *
 * With a start point ([DockUi.clockAt]) the fill follows a frame clock while the timer runs, so it
 * moves smoothly between the control's once-a-second pushes. The clock is read only in the draw
 * lambda, so a frame redraws the arc and nothing else. Without a start point it fills by the whole
 * second, as it always did.
 *
 * The frames only make it smooth. The time itself is the window's [DockClock], which its own tick
 * also moves on each second, and the number is never more than the pushed second: with no frames
 * at all the ring and the number still step on time.
 */
@Composable
internal fun Ring(
    ui: DockUi,
    size: Dp = DockRound,
) {
    val accent = Tt.colors.accent
    val done = Status.posted
    val track = Tt.colors.glass2
    val total = ui.totalSeconds.coerceAtLeast(1)
    val totalMs = total * 1000L
    val smooth = ui.clockAt != 0L
    val clock = LocalDockClock.current ?: remember { DockClock() }
    LaunchedEffect(clock, ui.running, ui.clockAt, ui.clockMs) {
        if (!smooth) return@LaunchedEffect
        clock.set(SystemClock.elapsedRealtime())
        if (!ui.running) return@LaunchedEffect
        while (ui.clockMsAt(clock.now) < totalMs) {
            withFrameMillis { clock.frame(SystemClock.elapsedRealtime()) }
        }
    }
    // Recomposes the text only when the whole second changes.
    val seconds by remember(clock, ui.running, ui.clockAt, ui.clockMs, ui.secondsLeft, totalMs) {
        derivedStateOf { ui.secondsAt(clock.now) }
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val fraction =
                when {
                    ui.counted -> 1f
                    smooth -> {
                        val at = clock.now
                        clock.drew(at)
                        (ui.clockMsAt(at) / totalMs.toFloat()).coerceIn(0f, 1f)
                    }
                    else -> (total - ui.secondsLeft).coerceIn(0, total) / total.toFloat()
                }
            val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            // The stroke is drawn inside the box, so the ring is exactly its size and no wider.
            val edge = stroke.width / 2
            val corner = Offset(edge, edge)
            val inner = Size(this.size.width - stroke.width, this.size.height - stroke.width)
            drawArc(track, 0f, 360f, useCenter = false, topLeft = corner, size = inner, style = stroke)
            drawArc(
                if (ui.counted) done else accent,
                -90f,
                360f * fraction,
                useCenter = false,
                topLeft = corner,
                size = inner,
                style = stroke,
            )
        }
        // Never a zero: the check is there from the last second on.
        if (ui.counted || seconds == 0) {
            Icon(Lucide.Check, stringResource(R.string.dock_counted), Modifier.size(15.dp), tint = done)
        } else {
            Text(
                "$seconds",
                style = MaterialTheme.typography.labelMedium.tabular(),
                fontWeight = FontWeight.Bold,
                color = Tt.colors.text,
            )
        }
    }
}

/** One part of an app's sign-in as the card shows it; a [secret] one is hidden on screen. */
data class SignInPart(
    val label: String,
    val value: String,
    val secret: Boolean = false,
)

private const val PASSWORD_DOTS = 10

/**
 * One part of the sign-in. A tap fills it into the app on screen when that can be done, otherwise
 * copies it, and the line turns green for a moment and says which.
 */
@Composable
internal fun SignInLine(
    part: SignInPart,
    upright: Boolean,
    onCopy: (String) -> Unit,
    onFill: (String) -> Boolean = { false },
) {
    val label = part.label
    val value = part.value
    var done by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(done) {
        if (done != null) {
            delay(1_200)
            done = null
        }
    }
    val copied = done != null
    val shown = done ?: label
    // A password is not shown on top of the app; a tap still takes the real one.
    val masked = if (part.secret) "•".repeat(value.length.coerceAtMost(PASSWORD_DOTS)) else value.isolated()
    val bg by animateColorAsState(if (copied) Status.postedSoft else Tt.colors.glass2, label = "copied")
    val ink = if (copied) Status.posted else Tt.colors.text
    val tap =
        Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = SignInMinHeight)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .semantics { contentDescription = tr(R.string.sys_dock_copy_part, label) }
            .clickable {
                if (onFill(value)) {
                    done = tr(R.string.sys_dock_filled)
                } else {
                    onCopy(value)
                    done = tr(R.string.sys_dock_copied)
                }
            }.padding(horizontal = 9.dp, vertical = 7.dp)
    if (upright) {
        Row(tap, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(shown, style = TextStyles.DialogNote, color = if (copied) Status.posted else Tt.colors.text4)
                Text(
                    masked,
                    style = TextStyles.PageLine,
                    fontWeight = FontWeight.SemiBold,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Lucide.Copy, null, Modifier.size(13.dp), tint = if (copied) Status.posted else Tt.colors.accent)
        }
    } else {
        Row(tap, verticalAlignment = Alignment.CenterVertically) {
            FitText(shown, TextStyles.DialogNote, if (copied) Status.posted else Tt.colors.text4, Modifier.width(60.dp))
            Text(
                masked,
                Modifier.weight(1f),
                style = TextStyles.PageLine,
                fontWeight = FontWeight.SemiBold,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Lucide.Copy, null, Modifier.size(13.dp), tint = if (copied) Status.posted else Tt.colors.accent)
        }
    }
}

/** What the one main button is for now. */
internal enum class DockKind { WAIT, OPEN, NEXT, FINISH, BACK, PLAY, PAUSE }

/**
 * The main button, from where the app is in its visit: nothing to press while it opens, saves or
 * waits for its picture, then Open it when away, Next, Finish or Back once held, else play or pause.
 */
internal fun DockUi.kind(): DockKind =
    when {
        phase == DockPhase.OPENING || phase == DockPhase.SAVING -> DockKind.WAIT
        phase == DockPhase.AWAY -> DockKind.OPEN
        counted && !held -> DockKind.WAIT
        held && single -> DockKind.BACK
        held -> if (index + 1 < total) DockKind.NEXT else DockKind.FINISH
        paused -> DockKind.PLAY
        else -> DockKind.PAUSE
    }

@Composable
private fun DockKind.label(): String =
    when (this) {
        DockKind.WAIT -> stringResource(R.string.dock_wait)
        DockKind.OPEN -> stringResource(R.string.dock_open_it)
        DockKind.NEXT -> stringResource(R.string.dock_next)
        DockKind.FINISH -> stringResource(R.string.dock_finish)
        DockKind.BACK -> stringResource(R.string.dock_back)
        DockKind.PLAY -> stringResource(R.string.dock_play)
        DockKind.PAUSE -> stringResource(R.string.dock_pause)
    }

/** The fill behind the main button: done green when it moves on or goes back, else the accent. */
@Composable
private fun DockKind.fill(): Color =
    when (this) {
        DockKind.NEXT, DockKind.FINISH, DockKind.BACK -> Status.posted
        else -> Tt.colors.accent
    }

@Composable
private fun DockGlyph(
    kind: DockKind,
    size: Dp,
    tint: Color,
    description: String?,
) {
    val modifier = Modifier.size(size)
    when (kind) {
        DockKind.BACK -> Icon(painterResource(R.drawable.ic_arrow_back_ios_new), description, modifier, tint = tint)
        DockKind.PAUSE -> Icon(DockIcons.Pause, description, modifier, tint = tint)
        DockKind.FINISH -> Icon(Lucide.Check, description, modifier, tint = tint)
        else -> Icon(DockIcons.Play, description, modifier, tint = tint)
    }
}

/** The spinner that stands in for the main button while there is nothing to press. */
@Composable
private fun WaitSpinner() {
    CircularProgressIndicator(Modifier.size(16.dp), color = Tt.colors.accent, strokeWidth = 2.dp)
}

/** The small control's one button: 34 to look at, 48 to touch; a spinner and no tap while waiting. */
@Composable
internal fun PlayPause(
    ui: DockUi,
    onClick: () -> Unit,
) {
    val kind = ui.kind()
    val label = kind.label()
    if (kind == DockKind.WAIT) {
        Box(
            Modifier
                .minimumInteractiveComponentSize()
                .size(DockRound)
                .clip(CircleShape)
                .background(Tt.colors.glass2)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { WaitSpinner() }
        return
    }
    val fill = kind.fill()
    Box(
        Modifier
            .minimumInteractiveComponentSize()
            .size(DockRound)
            .clip(CircleShape)
            .background(fill)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        DockGlyph(kind, 15.dp, Tt.colors.inkOn(fill), label)
    }
}

/** The small control's sign-in mark: the key on a quiet round chip, so it reads as something to tap. */
@Composable
internal fun SignInKey() {
    Box(
        Modifier.size(24.dp).clip(CircleShape).background(Tt.colors.glass2),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Lucide.KeyRound, stringResource(R.string.dock_has_sign_in), Modifier.size(14.dp), tint = Tt.colors.accentInk)
    }
}

/** The open card's main button: the same kind as the small one, with its words. */
@Composable
internal fun MainButton(
    ui: DockUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kind = ui.kind()
    val label = kind.label()
    if (kind == DockKind.WAIT) {
        Box(
            modifier
                .minimumInteractiveComponentSize()
                .height(MainButtonHeight)
                .clip(DockPill)
                .background(Tt.colors.glass2)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { WaitSpinner() }
        return
    }
    val fill = kind.fill()
    DockFilledButton(label, onClick, modifier, fill) { ink -> DockGlyph(kind, 16.dp, ink, null) }
}

/** A filled button on an open card: 40 to look at, 48 to touch, a [glyph] in its ink before the words. */
@Composable
internal fun DockFilledButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fill: Color = Tt.colors.accent,
    /** False while it cannot be tapped yet: faded, and no taps. */
    enabled: Boolean = true,
    glyph: @Composable (Color) -> Unit,
) {
    val ink = Tt.colors.inkOn(fill)
    Row(
        modifier
            .minimumInteractiveComponentSize()
            .alpha(if (enabled) 1f else APP_DIM)
            .heightIn(min = MainButtonHeight)
            .clip(DockPill)
            .background(fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        glyph(ink)
        Spacer(Modifier.width(6.dp))
        FitText(label, MaterialTheme.typography.labelLarge, ink, fontWeight = FontWeight.Bold)
    }
}

/** The shape of an open card's buttons. */
private val DockPill = RoundedCornerShape(percent = 50)

/** The open card's quiet second button: ends tonight's round, or the run of feedback, as [label] says. */
@Composable
internal fun CancelRunButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.dock_cancel_run),
) {
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = MainButtonHeight)
            .clip(DockPill)
            .border(1.dp, Tt.colors.glassBorderStrong, DockPill)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        FitText(
            label,
            MaterialTheme.typography.labelLarge,
            Tt.colors.text2,
            fontWeight = FontWeight.SemiBold,
            inset = 8.dp,
        )
    }
}

/** The ground of everything that floats over another app: the soft lift, the glass and its edge. */
@Composable
internal fun Modifier.dockCard(shape: Shape): Modifier =
    shadow(DockCardShadow, shape)
        .clip(shape)
        .background(Tt.colors.glass)
        .border(1.dp, Tt.colors.glassBorder, shape)
