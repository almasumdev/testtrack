package com.eazyverse.testtrack.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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
 * The control over Google Play while private feedback is written, one app after the other: the
 * testing control's sibling, with the app's icon where the ring is and the camera where pause is. See
 * docs/design/feedback-run/compact.html.
 *
 * Plain values in, taps out, as the testing control is ([VisitDockContent]): the window that hosts it
 * owns where it is, and the run owns what comes next. On top of it stands the last picture, for as
 * long as it can be taken again. When the last try gave no picture, that is said there instead: it is
 * what has to be acted on, and there is no room for both lying flat. The card has both.
 */

/** What a tap does, and a drag. */
internal class FeedbackDockActions(
    val onToggle: () -> Unit = {},
    val onTake: () -> Unit = {},
    val onTakeAgain: () -> Unit = {},
    val onLeaveAgain: () -> Unit = {},
    val onReopen: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onDrag: (Offset) -> Unit = {},
    val onDragEnd: () -> Unit = {},
)

/** Where the app is in the run, as both controls write it: 3/15. None for an app on its own. */
internal fun FeedbackDockState.count(): String? = if (single) null else "$number/$total"

@Composable
internal fun FeedbackDockContent(
    state: FeedbackDockState,
    upright: Boolean,
    open: Boolean,
    actions: FeedbackDockActions,
    onSizes: (DockSizes) -> Unit = {},
    onSettled: () -> Unit = {},
    /** Given by a window that sets its own size, see [DockStage]. */
    places: ((DockSizes, Int, Int) -> DockPlaces)? = null,
) {
    DockStage(
        open = open,
        openCorner = feedbackCardCorner(),
        places = places ?: { sizes, w, h -> sizes.heldAt(1f, 1f, w, h) },
        onDrag = actions.onDrag,
        onDragEnd = actions.onDragEnd,
        onSizes = onSizes,
        onSettled = onSettled,
        upright = upright,
        part =
            when {
                state.noPicture -> NoPicturePart
                state.saved != null -> SavedPart
                else -> 0.dp
            },
        steady = places != null,
        closed = { ClosedFeedback(state, upright, actions) },
    ) { OpenFeedbackCard(state, upright, actions) }
}

/**
 * The small control. Its button has the 48 at its end, the green part the other end; everything
 * between them opens the card.
 */
@Composable
private fun ClosedFeedback(
    state: FeedbackDockState,
    upright: Boolean,
    actions: FeedbackDockActions,
) {
    val opens = Modifier.clickable(onClickLabel = tr(R.string.frun_show_buttons), role = Role.Button, onClick = actions.onToggle)
    val saved = state.saved.takeIf { !state.noPicture }
    val first = if (saved == null) DockTouchInset else DockTouchInset / 2
    val part =
        @Composable {
            if (saved != null) {
                SavedPart(saved, state.again, upright, if (state.again) actions.onLeaveAgain else actions.onTakeAgain)
            }
        }
    if (upright) {
        Column(opens.width(DockTouch), horizontalAlignment = Alignment.CenterHorizontally) {
            part()
            Column(
                Modifier.padding(top = first),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DockTouchInset),
            ) {
                if (state.noPicture) NoPicturePart()
                AppIcon(state, named = true)
                if (state.phase == FeedbackDockPhase.AWAY) {
                    DockLine(stringResource(R.string.dock_away))
                } else {
                    state.count()?.let { DockLine(it, figures = true) }
                }
            }
            MainRound(state, actions)
        }
    } else {
        Row(opens, verticalAlignment = Alignment.CenterVertically) {
            part()
            // The name gives way: the button is measured first and keeps its size.
            Row(
                Modifier.weight(1f, fill = false).padding(start = first, end = DockSlotGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.noPicture) NoPicturePart(Modifier.padding(end = DockTouchInset))
                AppIcon(state, named = false)
                NameOverCount(state, Modifier.weight(1f, fill = false).padding(start = DockItemGap).widthIn(max = 150.dp))
            }
            MainRound(state, actions)
        }
    }
}

@Composable
private fun AppIcon(
    state: FeedbackDockState,
    /** Said here where its name is not written beside it. */
    named: Boolean,
) {
    val stop = state.stop
    Box(if (named) Modifier.semantics { contentDescription = stop.label } else Modifier) {
        AppMark(stop.packageName, stop.label, stop.iconUrl.orEmpty(), size = DockRound, outline = CircleShape)
    }
}

@Composable
private fun NameOverCount(
    state: FeedbackDockState,
    modifier: Modifier,
) {
    // The room keeps its two lines clear of the pill's edge at the largest text.
    Column(modifier.padding(vertical = 4.dp)) {
        Text(
            state.stop.label.isolated(),
            style = MaterialTheme.typography.titleSmall,
            color = Tt.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val style = TextStyles.DeveloperStyle
        if (state.phase == FeedbackDockPhase.AWAY) {
            Text(stringResource(R.string.dock_come_back), style = style, color = Tt.colors.text4, maxLines = 1)
        } else {
            state.count()?.let { Text(it, style = style.tabular(), color = Tt.colors.text4, maxLines = 1) }
        }
    }
}

/** The one button: the camera, a spinner while the page opens, or the way back to Play. */
@Composable
private fun MainRound(
    state: FeedbackDockState,
    actions: FeedbackDockActions,
) = when (state.phase) {
    FeedbackDockPhase.OPENING -> DockRoundWait(stringResource(R.string.dock_wait))
    FeedbackDockPhase.AWAY ->
        DockRoundButton(tr(R.string.frun_open_play), actions.onReopen) { ink ->
            Icon(DockIcons.Play, null, Modifier.absoluteOffset(x = 1.dp).size(DockSign), tint = ink)
        }
    // While the picture is taken it looks as it did: it is out of sight a moment later.
    FeedbackDockPhase.READY, FeedbackDockPhase.TAKING ->
        DockRoundButton(
            tr(R.string.frun_take_of, state.stop.label.isolated()),
            actions.onTake,
            enabled = state.phase == FeedbackDockPhase.READY,
        ) { ink -> Icon(DockIcons.Camera, null, Modifier.size(DockSign), tint = ink) }
}

// ------------------------------------------------------------------ previews

@Composable
private fun FeedbackDockSamples() {
    val stop = FeedbackStop("a", "crew", "Pocket Recipes", "com.example.recipes", null)
    val ready = FeedbackDockState(stop, 3, 15, FeedbackDockPhase.READY)
    val saved = ready.copy(saved = FeedbackSaved("Steps Daily", null))
    Column {
        Row { listOf(ready, saved, ready.missed(), ready.away()).forEach { FeedbackDockContent(it, true, false, FeedbackDockActions()) } }
        FeedbackDockContent(saved, upright = false, open = false, actions = FeedbackDockActions())
        FeedbackDockContent(saved, upright = true, open = true, actions = FeedbackDockActions())
    }
}

@Preview(name = "Feedback control, 360dp", widthDp = 360)
@Preview(name = "Feedback control, font 1.5", widthDp = 360, fontScale = 1.5f)
@Composable
private fun FeedbackDockPreview() = TestTrackTheme(darkTheme = false) { FeedbackDockSamples() }

@Preview(name = "Feedback control, dark", widthDp = 360)
@Composable
private fun FeedbackDockDarkPreview() = TestTrackTheme(darkTheme = true) { FeedbackDockSamples() }
