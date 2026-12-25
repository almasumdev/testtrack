package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * The review page's words: the app it is about, and what each step is called and asks for.
 * Split from ReviewScreen.kt.
 */

/**
 * What losing a dispute costs the reviewer, said before the review starts: no pay for it, and
 * a fee from their tix, as the server settles it (dispute_settle).
 */
@Composable
internal fun DisputeNote() {
    ReviewBullet(body = styledN(R.plurals.review_dispute_note, FeedRules.STAKE, b = strongInk()))
}

/**
 * The app under review: its mark, its name, and where it is: [AppHead] with the package flush under
 * the name, as the Send and Waiting pages were approved.
 */
@Composable
internal fun ReviewAppRow(
    name: String,
    packageName: String,
    live: Boolean,
    owner: String,
    offline: Boolean = false,
    icon: String = "",
) {
    val t = Tt.colors
    Column(Modifier.padding(top = 4.dp)) {
        AppHead(
            packageName,
            name,
            icon,
            live,
            packageName,
            trailing = if (offline) ({ StatusChip(tr(R.string.review_app_offline), Tone.PLAIN, size = ChipSize.LARGE) }) else null,
            subGap = 0.dp,
            subStyle = TextStyles.DeveloperStyle,
        )
        if (owner.isNotBlank()) {
            Text(
                tr(R.string.review_app_by, owner),
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = t.text3,
            )
        }
    }
}

internal fun stepShort(
    step: ReviewStep,
    job: ReviewJob,
): String =
    when (step) {
        ReviewStep.INSTALL -> tr(R.string.review_step_install)
        ReviewStep.USE -> tr(R.string.review_step_use)
        ReviewStep.LEAVE -> tr(if (job.live) R.string.review_step_review else R.string.review_step_feedback)
        ReviewStep.PROVE -> tr(R.string.review_step_prove)
        ReviewStep.WAIT -> ""
    }

internal fun usageLeftLabel(left: Int): String {
    val minutes = left / 60
    val seconds = left % 60
    return when {
        minutes == 0 -> trn(R.plurals.review_seconds, seconds)
        seconds == 0 -> trn(R.plurals.review_minutes, minutes)
        else -> tr(R.string.review_minutes_seconds, minutes, seconds)
    }
}

internal fun stepAction(
    step: ReviewStep,
    job: ReviewJob,
): String =
    when (step) {
        ReviewStep.INSTALL ->
            when {
                job.onPhone -> tr(R.string.review_start)
                job.requiresPlayInstall -> tr(R.string.review_open_google_play)
                else -> tr(R.string.review_get_on_play)
            }
        ReviewStep.USE -> tr(R.string.review_open_app)
        ReviewStep.LEAVE -> tr(if (job.live) R.string.review_review_on_play else R.string.review_feedback_on_play)
        ReviewStep.PROVE ->
            when {
                job.rechecking -> tr(R.string.review_send_new_screenshot)
                else -> tr(R.string.review_send_proof)
            }
        ReviewStep.WAIT -> ""
    }
