package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.CircleHelp
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr

/** Make the fallback discoverable, with its payout clear before anybody switches to it. */
@Composable
internal fun ReviewNoPlayOption(
    job: ReviewJob,
    onNoBox: () -> Unit,
) {
    val reward = job.post.reward / 2
    var open by rememberSaveable(job.post.id, job.review.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReviewLineGap)) {
        ReviewSectionTitle(Lucide.CircleHelp, tr(R.string.review_nobox_title))
        ReviewBullet(body = styledN(R.plurals.review_nobox_body, reward, b = strongInk()))
        RowPill(tr(R.string.review_nobox_check), PillKind.SOFT, onClick = { open = true })
    }
    if (!open) return
    NoPlayOptionSheet(job, onDismiss = { open = false }, onContinue = onNoBox)
}
