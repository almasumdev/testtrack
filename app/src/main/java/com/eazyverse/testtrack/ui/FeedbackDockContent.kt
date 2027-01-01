package com.eazyverse.testtrack.ui

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.X
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.tabular
import com.eazyverse.testtrack.viewmodel.FeedbackDockPhase
import com.eazyverse.testtrack.viewmodel.FeedbackDockState
import com.eazyverse.testtrack.viewmodel.FeedbackSaved
import com.eazyverse.testtrack.viewmodel.FeedbackStop

/*
 * The control over Google Play while private feedback is written, one app after the other: the app,
 * where it stands in the run, and the camera. See docs/design/feedback-run.
 *
 * Plain values in, taps out, as the testing control is ([VisitDockContent]): the window that hosts it
 * owns where it is, and the run owns what comes next. A tap on the name opens the card with Stop.
 */

/** The most it is drawn wide, on a phone on its side or a tablet. */
private val DockMaxWidth = 400.dp

/** A small bar with a strip over it, and the card: the same corners throughout. */
private val BarShape = RoundedCornerShape(28.dp)
private val CardShape = RoundedCornerShape(22.dp)

private val DockAppIcon = 36.dp
private val RoundAction = 44.dp

@Composable
fun FeedbackDockContent(
    state: FeedbackDockState,
    onTake: () -> Unit,
    onTakeAgain: () -> Unit,
    onLeaveAgain: () -> Unit,
    onReopen: () -> Unit,
    onStop: () -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val moved by rememberUpdatedState(onDrag)
    val dropped by rememberUpdatedState(onDragEnd)
    // The next app starts with the small bar again.
    var open by remember(state.stop.seatId, state.again) { mutableStateOf(false) }
    val room = LocalConfiguration.current.screenWidthDp.dp - DockShadowRoom * 2
    val take = {
        open = false
        onTake()
    }
    Column(
        Modifier
            .padding(DockShadowRoom)
            .pointerInput(Unit) {
                detectDragGestures(onDragEnd = { dropped() }, onDragCancel = { dropped() }) { change, amount ->
                    change.consume()
                    moved(amount.x, amount.y)
                }
            }.width(room.coerceAtMost(DockMaxWidth))
            .dockCard(if (open) CardShape else BarShape),
    ) {
        if (open) {
            OpenFeedbackCard(state, onClose = { open = false }, onTake = take, onReopen = onReopen, onStop = onStop)
        } else {
            val saved = state.saved
            if (state.noPicture) {
                DockStrip("none", tr(R.string.frun_no_picture), Tone.WARN)
            } else if (saved != null) {
                DockStrip(
                    saved.label,
                    tr(R.string.frun_saved, saved.label.isolated()),
                    Tone.OK,
                    picture = saved.picture,
                    action = tr(R.string.frun_take_again),
                    onAction = onTakeAgain,
                )
            }
            FeedbackBar(state, onOpen = { open = true }, onTake = take, onLeaveAgain = onLeaveAgain, onReopen = onReopen)
        }
    }
}

/** What the line under the app's name says: where it is in the run, or what this moment is about. */
@Composable
private fun FeedbackDockState.line(): String =
    when {
        phase == FeedbackDockPhase.AWAY -> tr(R.string.frun_away)
        again -> tr(R.string.frun_again)
        single -> tr(R.string.cpage_feedback_title)
        else -> tr(R.string.frun_count, number, total)
    }

@Composable
private fun FeedbackBar(
    state: FeedbackDockState,
    onOpen: () -> Unit,
    onTake: () -> Unit,
    onLeaveAgain: () -> Unit,
    onReopen: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockApp(
            state,
            Modifier
                .weight(1f)
                .clip(BarShape)
                .clickable(onClickLabel = tr(R.string.frun_show_buttons), role = Role.Button, onClick = onOpen)
                .heightIn(min = DockTouch)
                .padding(start = 6.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        )
        if (state.phase == FeedbackDockPhase.AWAY) {
            RoundDockAction(DockIcons.Play, tr(R.string.frun_open_play), glyph = 17.dp, onClick = onReopen)
        } else {
            if (state.again) {
                Box(
                    Modifier.size(DockTouch).clip(CircleShape).clickable(role = Role.Button, onClick = onLeaveAgain),
                    contentAlignment = Alignment.Center,
                ) { Icon(Lucide.X, tr(R.string.frun_keep_first), Modifier.size(20.dp), tint = Tt.colors.text2) }
            }
            RoundDockAction(
                Lucide.Camera,
                tr(R.string.frun_take_of, state.stop.label),
                enabled = state.phase == FeedbackDockPhase.READY,
                onClick = onTake,
            )
        }
    }
}

/** The app in the control: its icon, its name, and one line under it. Only the name may be cut. */
@Composable
private fun DockApp(
    state: FeedbackDockState,
    modifier: Modifier = Modifier,
) {
    val t = Tt.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AppMark(state.stop.packageName, state.stop.label, state.stop.iconUrl.orEmpty(), size = DockAppIcon)
        Column(Modifier.weight(1f)) {
            Text(
                state.stop.label.isolated(),
                style = MaterialTheme.typography.titleSmall,
                color = t.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(state.line(), style = TextStyles.DeveloperStyle.tabular(), color = t.text4)
        }
    }
}

/** The bar's one filled button: 44 to look at, 48 to touch. Faded and deaf while Play is still opening. */
@Composable
private fun RoundDockAction(
    icon: ImageVector,
    label: String,
    glyph: Dp = 21.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(Modifier.size(DockTouch), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .alpha(if (enabled) 1f else APP_DIM)
                .size(RoundAction)
                .clip(CircleShape)
                .background(Tt.colors.accent)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, Modifier.size(glyph), tint = Tt.colors.onAccent) }
    }
}

/**
 * What just happened, over the bar, for as long as the run keeps it: a picture saved, with a way to
 * take it again, or none that came out. At large text the button goes under the words.
 */
@Composable
private fun DockStrip(
    key: String,
    text: String,
    tone: Tone,
    picture: Uri? = null,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val shown = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { shown.animateTo(1f, tween(STRIP_FADE_MS)) }
    val wide = LocalDensity.current.fontScale > 1.3f
    val button = @Composable { action?.let { InlineAction(it, color = tone.ink(), onClick = onAction) } }
    Column(
        Modifier
            .padding(start = 6.dp, end = 6.dp, top = 6.dp)
            .graphicsLayer { alpha = shown.value }
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(tone.soft())
            .padding(start = 12.dp, end = 6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = DockTouch),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            if (picture != null) {
                FeedbackPicture(picture, null, Modifier.size(width = 22.dp, height = 34.dp), corner = 4.dp)
            }
            val words = Modifier.weight(1f).padding(vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }
            val style = TextStyles.PageLine.copy(fontWeight = FontWeight.SemiBold)
            if (tone == Tone.WARN) {
                IconLine(Lucide.TriangleAlert, tone.ink(), AnnotatedString(text), style, tone.ink(), words, iconSize = 15.dp)
            } else {
                Text(text, words, style = style, color = tone.ink())
            }
            if (!wide) button()
        }
        if (wide) Box(Modifier.align(Alignment.End)) { button() }
    }
}

private const val STRIP_FADE_MS = 180

/** The card a tap on the name opens: take the picture, stop, and what to do with no feedback box. */
@Composable
private fun OpenFeedbackCard(
    state: FeedbackDockState,
    onClose: () -> Unit,
    onTake: () -> Unit,
    onReopen: () -> Unit,
    onStop: () -> Unit,
) {
    Column(Modifier.fitScreen().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DockApp(state, Modifier.weight(1f))
            MinimiseButton(onClose)
        }
        if (!state.again) {
            Text(
                tr(if (state.single) R.string.frun_no_box_one else R.string.frun_no_box),
                Modifier.padding(top = 4.dp),
                style = TextStyles.PageLine,
                color = Tt.colors.text2,
            )
        }
        Spacer(Modifier.size(6.dp))
        if (state.phase == FeedbackDockPhase.AWAY) {
            DockFilledButton(tr(R.string.frun_open_play), onReopen, Modifier.fillMaxWidth()) { ink ->
                Icon(DockIcons.Play, null, Modifier.size(15.dp), tint = ink)
            }
        } else {
            DockFilledButton(
                tr(R.string.frun_take),
                onTake,
                Modifier.fillMaxWidth(),
                enabled = state.phase == FeedbackDockPhase.READY,
            ) { ink -> Icon(Lucide.Camera, null, Modifier.size(16.dp), tint = ink) }
        }
        CancelRunButton(onStop, Modifier.fillMaxWidth(), label = tr(R.string.frun_stop))
    }
}

/** A feedback picture small, from its top: in the strip, and on the page after the run. */
@Composable
internal fun FeedbackPicture(
    picture: Uri?,
    description: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 8.dp,
) {
    val t = Tt.colors
    val shape = RoundedCornerShape(corner)
    AsyncImage(
        model = picture,
        contentDescription = description,
        modifier = modifier.clip(shape).background(t.glass2).border(1.dp, t.cardLine, shape),
        alignment = Alignment.TopCenter,
        contentScale = ContentScale.Crop,
    )
}

// ------------------------------------------------------------------ previews

@Composable
private fun FeedbackDockSamples() {
    val stop = FeedbackStop("a", "crew", "Pocket Recipes", "com.example.recipes", null)
    val ready = FeedbackDockState(stop, 3, 15, FeedbackDockPhase.READY, null, noPicture = false, again = false)
    Column {
        listOf(
            ready,
            ready.copy(saved = FeedbackSaved("Steps Daily", null)),
            ready.copy(noPicture = true),
            ready.copy(again = true),
            ready.copy(phase = FeedbackDockPhase.AWAY),
        ).forEach { FeedbackDockContent(it, {}, {}, {}, {}, {}, { _, _ -> }, {}) }
    }
}

@Preview(name = "Feedback control, 360dp", widthDp = 360)
@Preview(name = "Feedback control, font 1.5", widthDp = 360, fontScale = 1.5f)
@Composable
private fun FeedbackDockPreview() = TestTrackTheme(darkTheme = false) { FeedbackDockSamples() }

@Preview(name = "Feedback control, dark", widthDp = 360)
@Composable
private fun FeedbackDockDarkPreview() = TestTrackTheme(darkTheme = true) { FeedbackDockSamples() }
