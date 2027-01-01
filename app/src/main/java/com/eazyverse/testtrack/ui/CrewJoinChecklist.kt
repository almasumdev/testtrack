package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.LogIn
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.labelLines
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Barlow
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * What an account still needs before it can take a seat, drawn inside the crew box.
 *
 * Only the missing steps are listed, as plain rows numbered from 1: a step that is done is never
 * drawn, and a step whose answer has not arrived yet is not drawn either (a row that appears and
 * then goes would be worse than one that appears a moment later). Whether a particular app is ready
 * is not asked here; that is the seat sheet's job, once an app is picked.
 */

internal const val CREW_JOIN_TAG = "crew-join"

/** The account steps, in the order they are listed and done. */
enum class JoinStep(
    private val titled: () -> String,
    private val nextSaid: () -> String,
    val icon: ImageVector,
) {
    SIGN_IN({ tr(R.string.seat_sign_in) }, { tr(R.string.seat_sign_in) }, Lucide.LogIn.mirrored()),
    GROUP({ tr(R.string.seat_step_group) }, { tr(R.string.seat_step_group) }, Lucide.ArrowRight.mirrored()),
    APP({ tr(R.string.seat_step_app) }, { tr(R.string.seat_step_app_next) }, Lucide.ArrowRight.mirrored()),
    TIX({ trn(R.plurals.seat_step_tix, CrewRules.SEAT_COST) }, { tr(R.string.seat_step_tix_next) }, Lucide.ArrowRight.mirrored()),
    ;

    val title: String get() = titled()

    /** The step's name as the button says it, inside seat_join_next. */
    val next: String get() = nextSaid()
}

/**
 * What is known about the account. A null is "not answered yet": [closedApp] until My apps has
 * been read, [tix] until the balance has arrived.
 */
data class CrewJoinState(
    val signedOut: Boolean = false,
    val member: Boolean = true,
    /** Any app of yours that is still in a closed test (not live on Play), verified or not. */
    val closedApp: Boolean? = null,
    val tix: Int? = null,
    /** Usage access and the timer over other apps; asked for apart from the steps. */
    val permissions: Boolean = true,
) {
    /** The steps still to do, in order. Signed out, signing in is the only one that can be known. */
    val missing: List<JoinStep>
        get() =
            if (signedOut) {
                listOf(JoinStep.SIGN_IN)
            } else {
                listOfNotNull(
                    JoinStep.GROUP.takeIf { !member },
                    JoinStep.APP.takeIf { closedApp == false },
                    JoinStep.TIX.takeIf { tix != null && tix < CrewRules.SEAT_COST },
                )
            }
}

/** The heading over the list: how many are left, or just that something is, when nobody is signed in. */
internal fun joinHeading(
    count: Int,
    signedOut: Boolean,
): String =
    when {
        signedOut -> tr(R.string.seat_join_before)
        else -> trn(R.plurals.seat_join_steps, count)
    }

private val HeadingStyle = TextStyle(fontFamily = Barlow, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
private val NowStyle = tileStyle(15f, 19f, FontWeight.SemiBold)
private val TodoStyle = tileStyle(14f, 19f, FontWeight.Normal)
private val BodyStyle = TextStyle(fontFamily = Barlow, fontSize = 13.sp, lineHeight = 18.sp)
private val DetailedNowStyle = tileStyle(15f, 22f, FontWeight.SemiBold)
private val DetailedStyle = tileStyle(14f, 22f, FontWeight.Medium)
private val StepSubStyle = tileStyle(12.5f, 17f, FontWeight.Normal)
private val StepStateStyle = tileStyle(12.5f, 17f, FontWeight.SemiBold)
private val DotStyle =
    TextStyle(fontFamily = Barlow, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")

/**
 * A hairline, the heading, the missing steps and the one bar that does the first of them. The
 * first step is open with its one plain line under it; the rest are one line each. [steps] is
 * never empty.
 */
@Composable
internal fun CrewJoinChecklist(
    steps: List<JoinStep>,
    signedOut: Boolean,
    tix: Int?,
    onNext: (JoinStep) -> Unit,
) {
    val t = Tt.colors
    Column(Modifier.fillMaxWidth().testTag(CREW_JOIN_TAG)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(t.cardLine))
        Spacer(Modifier.height(14.dp))
        Text(joinHeading(steps.size, signedOut), style = HeadingStyle, color = t.text)
        Spacer(Modifier.height(6.dp))
        steps.forEachIndexed { index, step ->
            StepRow(index + 1, step.title, now = index == 0)
            if (index == 0) StepLine(step, tix, more = steps.size > 1)
        }
        val offer = rememberVolunteerOffer()
        if (steps.first() == JoinStep.TIX && offer != null) {
            Spacer(Modifier.height(12.dp))
            VolunteerRow(offer)
        }
        Spacer(Modifier.height(14.dp))
        FloatingActionBar(
            label =
                styled(R.string.seat_join_next, steps.first().next, b = SpanStyle(color = t.text3, fontWeight = FontWeight.Medium)),
            onClick = { onNext(steps.first()) },
            icon = rememberVectorPainter(steps.first().icon),
            gutter = 0.dp,
        )
    }
}

/** A numbered dot and the step's name: the one being done is filled and bolder, the others a ring. */
@Composable
internal fun StepRow(
    number: Int,
    title: String,
    now: Boolean,
    done: Boolean = false,
    minHeight: Dp = 36.dp,
) = StepRow(number, AnnotatedString(title), now, done, minHeight)

/**
 * The same row with a title that can carry bold words. A [done] step shows a tick on the soft
 * green instead of its number, in the plain ink of a step still to come.
 */
@Composable
internal fun StepRow(
    number: Int,
    title: AnnotatedString,
    now: Boolean,
    done: Boolean = false,
    /** The row's least height: 36 in a checklist, 32 over a how-to's picture. */
    minHeight: Dp = 36.dp,
) {
    val current = now && !done
    Row(Modifier.fillMaxWidth().heightIn(min = minHeight), verticalAlignment = Alignment.CenterVertically) {
        StepDot(number, current, done)
        Spacer(Modifier.width(12.dp))
        Text(
            title,
            Modifier.weight(1f),
            style = if (current) NowStyle else TodoStyle,
            color = if (current) Tt.colors.text else Tt.colors.text3,
            maxLines = labelLines(1),
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The same step with more to say: how it stands at the end of its line ([state], dropping under the
 * title when the two do not fit), a quiet line under it ([sub]), and anything else it needs under
 * that ([content]). The title and the lines wrap, so it holds at any font size. A step on its own has
 * no [number], and shows a mark only once it is done.
 */
@Composable
internal fun StepRow(
    number: Int?,
    title: String,
    now: Boolean,
    state: StepState,
    sub: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val t = Tt.colors
    val done = state == StepState.DONE
    val current = now && !done
    // The dot sits on the middle of the title's first line, which grows with the text.
    val line = with(LocalDensity.current) { DetailedNowStyle.lineHeight.toDp() }
    Row(Modifier.fillMaxWidth()) {
        if (number != null || done) {
            Box(Modifier.heightIn(min = line), contentAlignment = Alignment.Center) { StepDot(number ?: 1, current, done) }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    // The least gap before the state, inside the title so the wrap counts it.
                    Modifier.padding(end = 10.dp),
                    style = if (current) DetailedNowStyle else DetailedStyle,
                    color = if (current) t.text else t.text3,
                )
                StepStateLabel(state, current)
            }
            sub?.let { Text(it, style = StepSubStyle, color = t.text3) }
            content?.invoke(this)
        }
    }
}

/** How a step with a state stands. */
internal enum class StepState { TODO, CHECKING, DONE }

/** The state's words: amber on the step to do now, green once done, none on one still to come. */
@Composable
internal fun StepStateLabel(
    state: StepState,
    now: Boolean,
) {
    val t = Tt.colors
    when (state) {
        StepState.CHECKING ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(13.dp), color = t.accent, strokeWidth = 2.dp)
                Spacer(Modifier.width(6.dp))
                Text(tr(R.string.sys_group_button_checking), style = StepStateStyle, color = t.text4)
            }
        StepState.DONE -> Text(tr(R.string.sys_move_done), style = StepStateStyle, color = t.ok)
        StepState.TODO -> if (now) Text(tr(R.string.sys_move_todo), style = StepStateStyle, color = t.warn)
    }
}

/** The numbered dot: filled on the [current] step, a green tick once [done], a ring before that. */
@Composable
private fun StepDot(
    number: Int,
    current: Boolean,
    done: Boolean,
) {
    val t = Tt.colors
    Box(
        Modifier
            .size(22.dp)
            .then(
                when {
                    done -> Modifier.background(t.okBg, CircleShape)
                    current -> Modifier.background(t.accent, CircleShape)
                    else -> Modifier.border(1.dp, t.text4, CircleShape)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(Lucide.Check, null, Modifier.size(13.dp), tint = t.ok)
        } else {
            Text("$number", style = DotStyle, color = if (current) t.onAccent else t.text4, textAlign = TextAlign.Center)
        }
    }
}

/** The one plain line under the open step. */
@Composable
private fun StepLine(
    step: JoinStep,
    tix: Int?,
    more: Boolean,
) {
    val t = Tt.colors
    val bold = SpanStyle(fontWeight = FontWeight.SemiBold, color = t.text)
    val text =
        when (step) {
            JoinStep.SIGN_IN -> AnnotatedString(tr(R.string.seat_join_line_sign_in))
            JoinStep.GROUP -> AnnotatedString(tr(R.string.seat_join_line_group))
            JoinStep.APP -> AnnotatedString(tr(R.string.seat_join_line_app))
            JoinStep.TIX ->
                styled(R.string.seat_join_line_tix, trn(R.plurals.common_tix, CrewRules.SEAT_COST), tix ?: 0, b = bold)
        }
    Text(text, Modifier.padding(top = 2.dp, bottom = if (more) 6.dp else 0.dp), style = BodyStyle, color = t.text2)
}
