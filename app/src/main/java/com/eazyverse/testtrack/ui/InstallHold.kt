package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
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

/** Under the main button on the install step, while a slot is there to install for: the app won't install. */
@Composable
internal fun CantInstall(
    job: ReviewJob,
    hold: SlotHold,
    busy: Boolean,
    onReport: (() -> Unit)?,
) {
    if (onReport == null || job.step != ReviewStep.INSTALL || !job.canReportInstall || job.onPhone || hold == SlotHold.Over) return
    Spacer(Modifier.height(8.dp))
    Secondary("Can't install", Modifier.fillMaxWidth(), enabled = !busy, onClick = onReport)
}

/** The step area while the review is held: the clock is stopped and the developer has been told. */
@Composable
internal fun InstallHoldPanel() {
    val strong = SpanStyle(fontWeight = FontWeight.SemiBold, color = Tt.colors.text)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReviewLineGap)) {
        ReviewSectionTitle(Lucide.Pause, "Waiting for the developer")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    append("Your time is ")
                    withStyle(strong) { append("paused") }
                    append(" and nothing counts against you.")
                },
                Modifier.weight(1f, fill = false),
                style = TextStyles.PageLine,
                color = Tt.colors.text2,
            )
            InfoDot("Waiting for the developer", Tt.colors.text3) {
                CalloutLine(AnnotatedString("You told them it won't install. We'll tell you when it's fixed."))
            }
        }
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
internal fun SideloadNotice() {
    Notice(Status.short, Lucide.TriangleAlert) {
        Text(
            "Install the Google Play version to continue.",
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
