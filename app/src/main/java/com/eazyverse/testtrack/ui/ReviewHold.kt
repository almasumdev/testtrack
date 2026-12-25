package com.eazyverse.testtrack.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Users
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.OpensForm
import com.eazyverse.testtrack.domain.SlotHold
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.opensWhen
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.HoldCap
import com.eazyverse.testtrack.viewmodel.WaitingToInstall
import java.time.Instant

/*
 * The hour's hold on a review slot, drawn: held, over, taken by others, or not to be had right now.
 * Where it stands is domain SlotHold; the page that shows these is ReviewBody.
 */

/**
 * The developer fixed what this tester reported, and no slot has been held since. The report ended
 * the hold, not the hour, so the page says it is fixed rather than that the hour is up.
 */
internal val ReviewJob.fixedSinceHold: Boolean
    get() {
        if (!firstReportCleared) return false
        val by = instantOf(review.installBy) ?: return true
        return instantOf(review.installReportedAt)?.let(by::isBefore) ?: false
    }

/**
 * The hour ran out and it can be started again: a page of its own. Not for a review that never had
 * an hour, taken on an older build: that one is the plain install page, with Start again on it.
 */
internal fun ReviewJob.hourIsUp(hold: SlotHold): Boolean = hold == SlotHold.Over && slotHeld && !fixedSinceHold

/** No slot to be had for now: all there is to do is find another app. */
internal fun ReviewJob.noSlotNow(hold: SlotHold): Boolean = fullNow || hold == SlotHold.NoSlots || hold is SlotHold.WaitUntil

/** Whether [SlotPanel] has something to say. An app already here needs no hour to install it. */
internal fun ReviewJob.showsSlot(hold: SlotHold): Boolean = noSlotNow(hold) || (hold is SlotHold.Held && !onPhone)

/**
 * [hold] as the step page draws it. When the hour ends the page fades into "Your hour is up", and
 * until it has gone it keeps what it was showing rather than emptying first.
 */
@Composable
internal fun rememberStepHold(
    hold: SlotHold,
    hourIsUp: Boolean,
): SlotHold {
    val last = remember { arrayOf(hold) }
    if (!hourIsUp) last[0] = hold
    return last[0]
}

/** The step area for a slot that is held, gone, or not to be had yet. */
@Composable
internal fun SlotPanel(
    job: ReviewJob,
    hold: SlotHold,
    now: Instant,
) {
    when {
        job.fullNow ->
            SlotWords(Lucide.Users, tr(R.string.review_slot_full_title), strong(R.string.review_slot_full_body))
        hold is SlotHold.Held -> {
            val by = phoneClock(hold.until)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReviewLineGap)) {
                ReviewSectionTitle(Lucide.Clock, tr(R.string.review_slot_held_title))
                ReviewTimeTile(tr(R.string.review_slot_install_by_label), by)
                ReviewBullet(body = strong(R.string.review_slot_install_body, by))
            }
        }
        hold == SlotHold.NoSlots ->
            SlotWords(
                Lucide.Users,
                tr(R.string.review_slot_none_title),
                AnnotatedString(tr(if (job.slotHeld) R.string.review_slot_taken_after else R.string.review_slot_taken)),
            )
        hold is SlotHold.WaitUntil ->
            SlotWords(
                Lucide.Clock,
                hold.at?.let {
                    tr(
                        R.string.review_slot_try_again_at,
                        opensWhen(it, now, hour24 = phoneHour24(), form = OpensForm.NO_TODAY),
                    )
                }
                    ?: tr(R.string.review_slot_try_again_tomorrow),
                AnnotatedString(tr(if (hold.at == null) R.string.review_slot_twice_tomorrow else R.string.review_slot_twice_meanwhile)),
            )
    }
}

@Composable
private fun SlotWords(
    icon: ImageVector,
    title: String,
    body: AnnotatedString,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReviewLineGap)) {
        ReviewSectionTitle(icon, title)
        ReviewBullet(body = body)
    }
}

/**
 * Over the first use, until some of it is counted: installing it kept the slot. [atOnce] when the
 * app was on the phone before the start, so there was no install to speak of.
 */
@Composable
internal fun SlotIsYours(
    shown: Boolean,
    atOnce: Boolean,
) {
    AnimatedVisibility(shown, enter = EnterTransition.None, exit = shrinkVertically() + fadeOut()) {
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(ReviewSectionGap))
            val bold = SpanStyle(fontWeight = FontWeight.SemiBold)
            InfoLine(
                if (atOnce) {
                    styled(R.string.review_slot_yours, b = bold)
                } else {
                    styled(R.string.review_slot_installed_yours, a = SpanStyle(color = Tt.colors.text2), b = bold)
                },
                tone = Tone.OK,
                icon = Lucide.CircleCheck,
            )
        }
    }
}

/** The hour ran out before the app was installed. The page's button starts it again. */
@Composable
internal fun HourIsUp() {
    RobotState(
        Prop.Clock,
        tr(R.string.review_hour_up_title),
        tr(R.string.review_hour_up_body),
        fill = false,
        robot = 118.dp,
        pad = PaddingValues(top = 16.dp, bottom = 16.dp),
        robotGap = 16.dp,
        titleStyle = ReviewEndTitle,
    )
}

/** Too many apps already wait to be installed: the server's words, and those apps to go to. */
@Composable
internal fun HoldCapDialog(
    cap: HoldCap,
    onOpen: (WaitingToInstall) -> Unit,
    onClose: () -> Unit,
) {
    val rows: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            cap.waiting.forEach { app ->
                AskRow(
                    app.post.appName,
                    tr(R.string.review_holdcap_install_by, phoneClock(app.until)),
                    onClick = { onOpen(app) },
                    leading = { AppMark(app.post.packageName, app.post.appName, app.post.icon, size = 40.dp) },
                    lines = 2,
                    fill = Tt.colors.sheet,
                )
            }
        }
    }
    Ask(
        title = tr(R.string.review_holdcap_title),
        body = cap.message,
        confirm = tr(R.string.common_close),
        dismiss = null,
        onConfirm = onClose,
        onDismiss = onClose,
        content = if (cap.waiting.isEmpty()) null else ({ rows() }),
    )
}
