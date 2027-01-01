package com.eazyverse.testtrack.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.tabular
import com.eazyverse.testtrack.viewmodel.FeedbackDockPhase
import com.eazyverse.testtrack.viewmodel.FeedbackDockState

/*
 * The feedback control opened by a tap on it: the app, a line on what to do where there is one, the
 * last picture with Take again, the picture button and Stop.
 */

private val CardPad = 10.dp

/** The app's icon here is as big as a button is high, so one corner goes round both. */
private val CardIcon = MainButtonHeight

/** Where the minimise sign's middle is, from the card's top and from its end: the corner's own centre. */
private val MinimiseAt = CardPad + CardIcon / 2

/** The words shrink this far before a button's label is cut: to their usual size at the largest text. */
private const val LABEL_LEAST = 0.5f

/** The card's corner: half a button and the padding, for text of any size. */
@Composable
internal fun feedbackCardCorner(): Dp {
    val style = MaterialTheme.typography.labelLarge
    val line = with(LocalDensity.current) { style.lineOf("").toDp() }
    return max(MainButtonHeight, line) / 2 + CardPad
}

/** What the line under the app's name says: where it is in the run, or what this moment is about. */
@Composable
private fun FeedbackDockState.line(): String? =
    when {
        phase == FeedbackDockPhase.AWAY -> tr(R.string.frun_away)
        again -> tr(R.string.frun_again)
        else -> count()
    }

@Composable
internal fun BoxScope.OpenFeedbackCard(
    state: FeedbackDockState,
    upright: Boolean,
    actions: FeedbackDockActions,
) {
    val width = if (upright) OPEN_SIDE_WIDTH else OPEN_FLAT_WIDTH
    Column(Modifier.width(width).fitScreen().padding(CardPad), verticalArrangement = Arrangement.spacedBy(DockItemGap)) {
        Header(state, actions.onToggle)
        HintLine(state)
        // Each button is 40 drawn in a slot of 48; the slots' spare room is taken off the gaps.
        Column(Modifier.tighten(MainButtonSpare), verticalArrangement = Arrangement.spacedBy(DockItemGap - MainButtonSpare * 2)) {
            val saved = state.saved
            if (saved != null && !state.again) SavedRow(saved, actions.onTakeAgain)
            Buttons(state, upright, width - CardPad * 2, actions)
        }
    }
    MinimiseButton(
        actions.onToggle,
        Modifier.align(Alignment.TopEnd).padding(top = MinimiseAt - DockTouch / 2, end = MinimiseAt - DockTouch / 2),
    )
}

@Composable
private fun Header(
    state: FeedbackDockState,
    onToggle: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = CardIcon).clickable(
            interactionSource = null,
            indication = null,
            onClickLabel = stringResource(R.string.dock_make_smaller),
            onClick = onToggle,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DockItemGap),
    ) {
        AppMark(state.stop.packageName, state.stop.label, state.stop.iconUrl.orEmpty(), size = CardIcon, outline = CircleShape)
        // The end is the minimise sign's, and the gap before it.
        Column(Modifier.weight(1f).padding(end = MinimiseAt - CardPad + 8.dp + DockItemGap)) {
            Text(
                state.stop.label.isolated(),
                style = MaterialTheme.typography.titleSmall,
                color = Tt.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            state.line()?.let { line ->
                val style = TextStyles.DeveloperStyle
                Text(line, style = if (line == state.count()) style.tabular() else style, color = Tt.colors.text4)
            }
        }
    }
}

/** What to do now, where the buttons do not say it by themselves. */
@Composable
private fun HintLine(state: FeedbackDockState) {
    val room = Modifier.padding(horizontal = 2.dp)
    if (state.noPicture) {
        val warn = Tone.WARN.ink()
        val style = TextStyles.PageLine.copy(fontWeight = FontWeight.SemiBold)
        IconLine(Lucide.TriangleAlert, warn, AnnotatedString(tr(R.string.frun_no_picture)), style, warn, room, iconSize = 15.dp)
        return
    }
    if (state.phase == FeedbackDockPhase.AWAY || state.again) return
    val line =
        when {
            state.stop.noBox -> R.string.frun_box_whole
            state.single -> R.string.frun_no_box_one
            else -> R.string.frun_no_box
        }
    Text(tr(line), room, style = TextStyles.PageLine, color = Tt.colors.text2)
}

/**
 * The main button, and Stop. One under the other on a side, main first; lying flat they stand side by
 * side with Stop first, unless the main one's words need the whole line.
 */
@Composable
private fun Buttons(
    state: FeedbackDockState,
    upright: Boolean,
    width: Dp,
    actions: FeedbackDockActions,
) {
    val away = state.phase == FeedbackDockPhase.AWAY
    val words = tr(if (away) R.string.frun_open_play else R.string.frun_take)
    val main =
        @Composable { modifier: Modifier ->
            when (state.phase) {
                FeedbackDockPhase.OPENING -> DockWaitButton(stringResource(R.string.dock_wait), modifier)
                FeedbackDockPhase.AWAY ->
                    DockFilledButton(words, actions.onReopen, modifier, least = LABEL_LEAST) { ink ->
                        Icon(DockIcons.Play, null, Modifier.size(16.dp), tint = ink)
                    }
                else ->
                    DockFilledButton(words, actions.onTake, modifier, least = LABEL_LEAST) { ink ->
                        Icon(DockIcons.Camera, null, Modifier.size(18.dp), tint = ink)
                    }
            }
        }
    val stop = @Composable { modifier: Modifier ->
        CancelRunButton(actions.onStop, modifier, label = tr(R.string.frun_stop), least = LABEL_LEAST)
    }
    val whole = Modifier.fillMaxWidth()
    val half = (width - DockItemGap) / 2
    val beside = !upright && fits(words, half)
    if (!beside) main(whole)
    if (state.again) {
        CancelRunButton(actions.onLeaveAgain, whole, label = tr(R.string.frun_keep_first), least = LABEL_LEAST)
    }
    if (beside) {
        Row(whole, horizontalArrangement = Arrangement.spacedBy(DockItemGap)) {
            Box(Modifier.weight(1f)) { stop(whole) }
            Box(Modifier.weight(1f)) { main(whole) }
        }
    } else {
        stop(whole)
    }
}

/** Whether a filled button [width] wide holds [words] at their own size, its sign and its round ends counted. */
@Composable
private fun fits(
    words: String,
    width: Dp,
): Boolean {
    val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val room = with(LocalDensity.current) { (width - 18.dp - 6.dp - 16.dp).roundToPx() }
    return measurer.measure(words, style, maxLines = 1).size.width <= room
}
