package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Smartphone
import com.eazyverse.testtrack.domain.SlotHold
import java.time.Instant

/** One route and one short action list. Upcoming steps already have their place on the route. */
@Composable
internal fun ReviewStepGuide(
    job: ReviewJob,
    usageAccess: Boolean,
    now: Instant = Instant.now(),
    hold: SlotHold = job.slotHold(now),
    sideloaded: Boolean = false,
) {
    // The send step says what it needs in the box, the thread and the lines under them instead.
    val sending = job.step == ReviewStep.PROVE
    // A claimed review the tester reported: held while the developer fixes it, then a note to try again.
    val claimed = job.step == ReviewStep.INSTALL && job.review.state == "claimed"
    val slot = job.step == ReviewStep.INSTALL && job.showsSlot(hold)
    val showTask =
        !sending &&
            !job.held &&
            !slot &&
            hold != SlotHold.Over &&
            (
                job.step != ReviewStep.INSTALL ||
                    job.onPhone ||
                    (job.requiresPlayInstall && job.review.state != "claimed")
            )
    Column(Modifier.fillMaxWidth()) {
        ReviewProgress(job)
        // With no slot to install it for, the copy here is not the reader's to swap yet.
        if (sideloaded && !job.noSlotNow(hold)) {
            Spacer(Modifier.height(ReviewSectionGap))
            SideloadNotice(job)
        }
        SlotIsYours(
            shown = job.step == ReviewStep.USE && usageAccess && !job.waitingForDay && job.review.usedMs < 1000,
            atOnce = job.onPhone,
        )
        if (slot) {
            Spacer(Modifier.height(ReviewSectionGap))
            SlotPanel(job, hold, now)
        } else if (claimed && (job.held || job.firstReportCleared)) {
            Spacer(Modifier.height(ReviewSectionGap))
            if (job.held) InstallHoldPanel(job) else FixedNote(startAgain = hold == SlotHold.Over)
        }
        if (showTask) {
            Spacer(Modifier.height(ReviewSectionGap))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReviewLineGap)) {
                val icon =
                    when (job.step) {
                        ReviewStep.INSTALL -> if (job.onPhone) Lucide.CircleCheck else Lucide.Download
                        ReviewStep.USE -> if (job.waitingForDay) Lucide.Clock else Lucide.Smartphone
                        ReviewStep.LEAVE -> Lucide.MessageSquare
                        ReviewStep.PROVE -> Lucide.Camera
                        ReviewStep.WAIT -> Lucide.Clock
                    }
                val title =
                    when {
                        job.step == ReviewStep.INSTALL -> if (job.onPhone) "Already installed" else "Install to continue"
                        job.step == ReviewStep.USE && !usageAccess -> "Usage access"
                        job.step == ReviewStep.USE && job.waitingForDay -> "Return visit"
                        job.step == ReviewStep.USE -> "Use time"
                        else -> "What to do"
                    }
                ReviewSectionTitle(icon, title)
                when (job.step) {
                    ReviewStep.INSTALL -> {
                        val hours = if (job.live) FeedRules.LIVE_CLAIM_HOURS else FeedRules.CLAIM_HOURS
                        if (job.onPhone && job.paced) {
                            ReviewBullet(body = "Tap Start review to begin.", highlights = listOf("Start review"))
                        } else if (job.onPhone) {
                            ReviewBullet(
                                body = "Tap Start review to begin your $hours-hour finish timer.",
                                highlights = listOf("Start review", "$hours-hour"),
                            )
                        } else {
                            ReviewBullet(
                                body = "Install the Google Play version. Your progress is saved.",
                                highlights = listOf("Google Play"),
                            )
                        }
                    }
                    ReviewStep.USE -> ReviewUseTask(job, usageAccess, now)
                    ReviewStep.LEAVE -> {
                        val feedback =
                            when {
                                !job.live -> "private feedback"
                                job.needsChars > 0 -> "5-star rating and review"
                                else -> "5-star rating"
                            }
                        ReviewBullet(body = "Leave $feedback on Google Play.", highlights = listOf(feedback, "Google Play"))
                        ReviewBullet(
                            body = "Capture what you posted before returning here.",
                            highlights = listOf("Capture what you posted"),
                        )
                    }
                    ReviewStep.PROVE, ReviewStep.WAIT -> Unit
                }
            }
        }
    }
}

@Composable
private fun ReviewUseTask(
    job: ReviewJob,
    usageAccess: Boolean,
    now: Instant,
) {
    when {
        !usageAccess -> ReviewBullet(body = "Enable TestTrack in Android's Usage access settings.", highlights = listOf("Enable TestTrack"))
        job.waitingForDay -> ReviewReturnVisit(job, now)
        else -> {
            ReviewUsageProgress(job)
            if (job.secondsLeft == 0) {
                ReviewBullet(body = "Usage complete. Checking your progress.", highlights = listOf("Usage complete"))
            } else {
                ReviewBullet(
                    body = "Keep the app open in the foreground.",
                    highlights = listOf("foreground"),
                )
            }
        }
    }
}
