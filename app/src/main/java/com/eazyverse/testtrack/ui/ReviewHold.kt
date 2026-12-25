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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Users
import com.eazyverse.testtrack.domain.OpensForm
import com.eazyverse.testtrack.domain.SlotHold
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.opensWhen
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
            SlotWords(
                Lucide.Users,
                "Full right now",
                "A slot may open within the hour. Don't install it yet.",
                "Don't install it yet.",
            )
        hold is SlotHold.Held -> {
            val by = phoneClock(hold.until)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReviewLineGap)) {
                ReviewSectionTitle(Lucide.Clock, "Slot held for you")
                ReviewTimeTile("Install by", by)
                ReviewBullet(body = "Install it by $by, or the slot opens to others.", highlights = listOf(by))
            }
        }
        hold == SlotHold.NoSlots ->
            SlotWords(
                Lucide.Users,
                "No slots left",
                if (job.slotHeld) "Every slot was taken after your hour ended." else "Every slot is taken.",
            )
        hold is SlotHold.WaitUntil ->
            SlotWords(
                Lucide.Clock,
                hold.at?.let { "Try again ${opensWhen(it, now, hour24 = phoneHour24(), form = OpensForm.NO_TODAY)}" }
                    ?: "Try again tomorrow",
                "You started this one twice without installing it. " +
                    if (hold.at == null) "Try again tomorrow, or pick another app." else "Pick another app meanwhile.",
            )
    }
}

@Composable
private fun SlotWords(
    icon: ImageVector,
    title: String,
    body: String,
    strong: String = "",
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReviewLineGap)) {
        ReviewSectionTitle(icon, title)
        ReviewBullet(body = body, highlights = listOf(strong))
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
            InfoLine(
                buildAnnotatedString {
                    if (!atOnce) withStyle(SpanStyle(color = Tt.colors.text2)) { append("Installed. ") }
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("The slot is yours.") }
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
        "Your hour is up",
        "Start again to hold a slot, if one is still free.",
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
                    "Install by ${phoneClock(app.until)}",
                    onClick = { onOpen(app) },
                    leading = { AppMark(app.post.packageName, app.post.appName, app.post.icon, size = 40.dp) },
                    lines = 2,
                    fill = Tt.colors.sheet,
                )
            }
        }
    }
    Ask(
        title = "Install one first",
        body = cap.message,
        confirm = "Close",
        dismiss = null,
        onConfirm = onClose,
        onDismiss = onClose,
        content = if (cap.waiting.isEmpty()) null else ({ rows() }),
    )
}
