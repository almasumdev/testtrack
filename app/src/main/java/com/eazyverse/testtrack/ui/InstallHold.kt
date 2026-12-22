package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Wrench
import com.eazyverse.testtrack.domain.SlotHold
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * A review the tester can't install: the button that says so, the one line shown while the review
 * waits on the developer, the note after they fix it, and the way out. The reason dialog is
 * InstallReportDialog.
 */

/**
 * Under the main button on the install step: the app won't install. Not once a hold is over, when
 * starting again comes first, unless there never was one.
 */
@Composable
internal fun CantInstall(
    job: ReviewJob,
    hold: SlotHold,
    busy: Boolean,
    onReport: (() -> Unit)?,
) {
    if (onReport == null || job.step != ReviewStep.INSTALL || !job.canReportInstall || job.onPhone) return
    if (hold == SlotHold.Over && (job.slotHeld || job.firstReportCleared)) return
    Spacer(Modifier.height(8.dp))
    Secondary("Can't install", Modifier.fillMaxWidth(), enabled = !busy, onClick = onReport)
}

/** The step area while the review is held: the clock is stopped and the developer has been told. */
@Composable
internal fun InstallHoldPanel(job: ReviewJob) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReviewLineGap)) {
        ReviewSectionTitle(Lucide.Pause, "Waiting for the developer")
        ReviewBullet(
            body =
                if (job.slotHeld) {
                    "Your slot is open to others. Nothing counts against you."
                } else {
                    "Your time is paused and nothing counts against you."
                },
            highlights = listOf("Nothing counts against you", "paused"),
            info = AnnotatedString("You told them it won't install. We'll tell you when it's fixed."),
            infoTitle = "Waiting for the developer",
        )
    }
}

/** After the developer says it's fixed: try the install again, or [startAgain] where a slot has to be held first. */
@Composable
internal fun FixedNote(startAgain: Boolean = false) {
    InfoLine(
        "The developer says it's fixed. " + if (startAgain) "Start again to hold a slot." else "Try installing it again.",
        tone = Tone.ACCENT,
        icon = Lucide.Wrench,
    )
}

/** Under the route, for an app that did not come from Google Play. */
@Composable
internal fun SideloadNotice(job: ReviewJob) {
    Notice(Status.short, Lucide.TriangleAlert) {
        Text(
            if (job.olderServer) {
                "Install the Google Play version to continue."
            } else {
                "This copy isn't from Google Play. Remove it, then install it from Play."
            },
            style = MaterialTheme.typography.bodySmall,
            color = Tt.colors.text,
        )
    }
}

/** Letting a reported review go: nothing counts against the tester. */
@Composable
internal fun DropDialog(
    onDrop: () -> Unit,
    onDismiss: () -> Unit,
) {
    Ask(
        title = "Drop this review?",
        body = "Nothing counts against you, and you can take it again once it's fixed.",
        confirm = "Drop it",
        dismiss = "Keep waiting",
        onConfirm = onDrop,
        onDismiss = onDismiss,
    )
}
