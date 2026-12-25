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
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.SlotHold
import com.eazyverse.testtrack.domain.tr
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
    Secondary(tr(R.string.apps_hold_cant_install), Modifier.fillMaxWidth(), enabled = !busy, onClick = onReport)
}

/** The step area while the review is held: the clock is stopped and the developer has been told. */
@Composable
internal fun InstallHoldPanel(job: ReviewJob) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReviewLineGap)) {
        ReviewSectionTitle(Lucide.Pause, tr(R.string.apps_hold_waiting))
        ReviewBullet(
            body = strong(if (job.slotHeld) R.string.apps_hold_slot_open else R.string.apps_hold_time_paused),
            info = AnnotatedString(tr(R.string.apps_hold_info)),
            infoTitle = tr(R.string.apps_hold_waiting),
        )
    }
}

/** After the developer says it's fixed: try the install again, or [startAgain] where a slot has to be held first. */
@Composable
internal fun FixedNote(startAgain: Boolean = false) {
    InfoLine(
        tr(
            R.string.common_join_sentences,
            tr(R.string.apps_hold_fixed),
            if (startAgain) tr(R.string.apps_hold_start_again) else tr(R.string.apps_hold_try_again),
        ),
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
                tr(R.string.apps_sideload_old)
            } else {
                tr(R.string.apps_sideload)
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
        title = tr(R.string.apps_drop_title),
        body = tr(R.string.apps_drop_body),
        confirm = tr(R.string.apps_drop_confirm),
        dismiss = tr(R.string.apps_drop_keep),
        onConfirm = onDrop,
        onDismiss = onDismiss,
    )
}
