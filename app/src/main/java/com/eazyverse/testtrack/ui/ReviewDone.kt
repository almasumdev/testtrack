package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CircleX
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.X
import com.eazyverse.testtrack.domain.AfterRefusal
import com.eazyverse.testtrack.domain.leftToAnswer
import com.eazyverse.testtrack.ui.theme.Tt
import java.time.Instant

/*
 * The review page's ends that are not a step. Sent and decided reviews are a chat thread
 * (ReviewWaitThread); a review given up or run out, and the first load that could not happen, are
 * the TestTrack robot holding a cartoon thing that says how things stand.
 */

/**
 * The review is out of the reviewer's hands. Given up or run out: the robot, one line on what that
 * means, and what it cost. Anything else (sent, refused, approved, not paid) is the thread.
 */
@Composable
internal fun ReviewDone(
    job: ReviewJob,
    room: Dp,
    now: Instant = Instant.now(),
) {
    val state = job.review.state
    if (job.requestClosed) {
        RequestClosed(job)
        return
    }
    if (state != "abandoned" && state != "expired") {
        ReviewWaitThread(job, now)
        return
    }
    val (prop, title) = if (state == "abandoned") Prop.Flag to "Given up" else Prop.Clock to "Ran out"
    Box(Modifier.fillMaxWidth().heightIn(min = room - 64.dp), contentAlignment = Alignment.Center) {
        RobotState(
            prop,
            title,
            reviewOutcome(state, job.live, job.review.endedReason, afterFirstVisit = job.paced && job.review.step1DoneAt != null),
            fill = false,
            robot = (room * 0.2f).coerceIn(96.dp, 132.dp),
            pad = PaddingValues(0.dp),
            robotGap = 18.dp,
            titleStyle = ReviewEndTitle,
            footerGap = 22.dp,
            footer = { FailedCard(job, state) },
        )
    }
}

/** The request closed under the review: nothing to install, and nothing the reviewer did. */
@Composable
private fun RequestClosed(job: ReviewJob) {
    // The team can also take down a request whose app is installed and in use.
    val used = job.review.usedMs > 0 || job.review.firstUsedAt != null
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReviewSectionGap)) {
        if (!used) ReviewProgress(job)
        Column(verticalArrangement = Arrangement.spacedBy(ReviewLineGap)) {
            ReviewSectionTitle(Lucide.CircleX, "Request closed")
            ReviewBullet(
                body =
                    "${job.post.appName}'s request is no longer open. " +
                        (if (used) "" else "You don't need to install it. ") + "Nothing counts against you.",
                highlights = listOf("Nothing counts against you"),
            )
        }
    }
}

/** The robot's words on a review page that is over: given up, run out, or its hour gone. */
internal val ReviewEndTitle: TextStyle
    @Composable get() = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)

/** What did not happen to a review given up or run out: the slot, then the pay. */
@Composable
private fun FailedCard(
    job: ReviewJob,
    state: String,
) {
    val t = Tt.colors
    val shape = RoundedCornerShape(CardRadius)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(t.glass)
            .border(1.dp, t.glassBorder, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        FailedRow(
            when {
                state == "abandoned" -> "You gave it up"
                job.paced && job.review.step1DoneAt != null ->
                    "Not sent within ${FeedRules.LIVE_FINISH_HOURS / 24} days of your first visit"
                job.live -> "Not finished within three days"
                else -> "Not finished within a day"
            },
            "The slot went back for somebody else",
        )
        Box(
            Modifier
                .padding(start = STAGE_DOT / 2 - 1.dp, top = 3.dp, bottom = 3.dp)
                .size(width = 2.dp, height = 12.dp)
                .background(t.glassBorder),
        )
        FailedRow("+${job.reward} tix", "Not paid")
    }
}

/**
 * Under a sent or decided review: a hint and the button. The reviewer may answer a refusal once;
 * otherwise the page is done, with a word on what happens next while it waits.
 */
@Composable
internal fun WaitFoot(
    job: ReviewJob,
    busy: Boolean,
    onDone: () -> Unit,
    onAnswer: () -> Unit,
    now: Instant = Instant.now(),
) {
    val state = job.review.state
    val after = job.afterRefusal(now)
    val hint: Pair<ImageVector, String>? =
        when {
            after is AfterRefusal.Answering ->
                Lucide.Clock to (
                    after.leftToAnswer(now)?.let { "$it. Then the TestTrack team decides." }
                        ?: "You can answer once. Then the TestTrack team decides."
                )
            after is AfterRefusal.Deciding && after.answered -> Lucide.Hourglass to "Your answer is in. We'll tell you how it ends."
            after is AfterRefusal.Deciding -> Lucide.Hourglass to "The time to answer is over. We'll tell you how it ends."
            state == "submitted" && job.live && !job.noBox ->
                Lucide.Smartphone to "Keep the app installed. If they don't answer, we check after a day and pay you."
            state == "submitted" -> Lucide.Hourglass to "${job.reward} tix once it's accepted."
            else -> null
        }
    hint?.let { (icon, text) ->
        IconLine(
            icon,
            Tt.colors.text3,
            AnnotatedString(text),
            TextStyles.HintStyle,
            Tt.colors.text3,
            Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
    }
    if (after is AfterRefusal.Answering) {
        Primary("Answer the developer", busy = busy, onClick = onAnswer)
    } else {
        Primary("Done", onClick = onDone)
    }
}

/**
 * The first load failed and nothing was saved to show instead. The robot, why, and the page's
 * button tries again.
 */
@Composable
internal fun ReviewFailed(
    reason: String,
    room: Dp,
) {
    Box(Modifier.fillMaxWidth().heightIn(min = room - 64.dp), contentAlignment = Alignment.Center) {
        RobotState(
            Prop.Plug,
            "Can't open this review",
            reason,
            fill = false,
            robot = (room * 0.18f).coerceIn(88.dp, 120.dp),
        )
    }
}

/** One thing that did not happen: a red round with an X, what, and why. */
@Composable
private fun FailedRow(
    title: String,
    detail: String,
) {
    val t = Tt.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(STAGE_DOT).clip(CircleShape).background(t.bad), contentAlignment = Alignment.Center) {
            Icon(Lucide.X, null, Modifier.size(14.dp), tint = t.bg)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = TextStyles.ButtonWords,
                fontWeight = FontWeight.SemiBold,
                color = t.text,
            )
            Text(detail, style = TextStyles.SmallLine, color = t.text3)
        }
    }
}

private val STAGE_DOT = 28.dp
