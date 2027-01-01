package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.tabular
import mkit.ui.TapBox

/*
 * What the small controls over other apps are made of, and their open cards' buttons: the testing
 * control and the feedback control are one family. Each has pieces of its own in VisitDockParts and
 * FeedbackDockParts, and both stand on a [DockStage].
 */

/** The gap beside a name lying flat, and the open card's section gap. */
internal val DockItemGap = 8.dp

/** The size a touch target has: the small button, the open card's buttons and the sign-in rows sit in it. */
internal val DockTouch = 48.dp

/** Every circle in a small control: the ring, an app's icon, the button. */
internal val DockRound = 36.dp

/**
 * The room around the small button inside its touch slot, and the one gap round every circle. The
 * small control's corner is a circle's own and this, so the curves run side by side.
 */
internal val DockTouchInset = (DockTouch - DockRound) / 2

/** [DockItemGap] less that room: the gap to put in front of the small button so the drawn gap is [DockItemGap]. */
internal val DockSlotGap = DockItemGap - DockTouchInset

internal val MainButtonHeight = 40.dp

/** The room above and below an open-card button inside its touch slot. */
internal val MainButtonSpare = (DockTouch - MainButtonHeight) / 2

/** A sign in a circle. */
internal val DockSign = 20.dp

/** The spinner that stands in for the main button while there is nothing to press. */
@Composable
private fun WaitSpinner() {
    CircularProgressIndicator(Modifier.size(DockSign), color = Tt.colors.accent, strokeWidth = 2.5.dp)
}

/** A small control's round button, whatever its [glyph]: [DockRound] to look at, [DockTouch] to touch. */
@Composable
internal fun DockRoundButton(
    label: String,
    onClick: () -> Unit,
    fill: Color = Tt.colors.accent,
    /** False while a tap does nothing, such as while the picture is being taken. */
    enabled: Boolean = true,
    glyph: @Composable (Color) -> Unit,
) {
    val ink = Tt.colors.inkOn(fill)
    TapBox(DockRound, CircleShape, onClick, label, touch = DockTouch, enabled = enabled) {
        Box(Modifier.size(DockRound).background(fill), contentAlignment = Alignment.Center) { glyph(ink) }
    }
}

/** The spinner in that button's place while there is nothing to press. */
@Composable
internal fun DockRoundWait(label: String) {
    Box(Modifier.size(DockTouch), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(DockRound)
                .clip(CircleShape)
                .background(Tt.colors.glass2)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { WaitSpinner() }
    }
}

/**
 * The one line an upright control has room for, its count or "Away". Its words shrink until they fit
 * between the edges, in any language and at any text size, and the line with them.
 */
@Composable
internal fun DockLine(
    text: String,
    /** A count, in figures of one width. */
    figures: Boolean = false,
) {
    val style = if (figures) TextStyles.DeveloperStyle.tabular() else TextStyles.DeveloperStyle
    val most = style.fontSize.value
    BasicText(
        text,
        Modifier.width(DockTouch - 8.dp).heightIn(min = DockLineLeast).wrapContentHeight(),
        style =
            style.merge(
                color = Tt.colors.text4,
                lineHeight = (style.lineOf(text).value / most).em,
                textAlign = TextAlign.Center,
            ),
        overflow = TextOverflow.Ellipsis,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased((most * LINE_LEAST).sp, most.sp, (most * 0.025f).sp),
    )
}

/** A line of words that had to shrink is as high as a count, so the control keeps its length. */
private val DockLineLeast = 14.dp

/** As small as a [DockLine] gets, as a share of its size: a count of five figures fits at the largest text. */
private const val LINE_LEAST = 0.45f

/** The spinner in an open card's main button's place while there is nothing to press. */
@Composable
internal fun DockWaitButton(
    label: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .height(MainButtonHeight)
            .clip(DockPill)
            .background(Tt.colors.glass2)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { WaitSpinner() }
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
    /** How small its words get at most, see [FitText]. */
    least: Float = 0.7f,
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
        FitText(label, MaterialTheme.typography.labelLarge, ink, fontWeight = FontWeight.Bold, least = least)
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
    /** How small its words get at most, see [FitText]. */
    least: Float = 0.7f,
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
            least = least,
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
