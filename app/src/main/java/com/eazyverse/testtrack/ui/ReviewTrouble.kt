package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt

/**
 * Quiet recovery under the primary action, available only after starting a review: a question
 * and the way out, underlined, centred in a 44dp row, as "Refused by mistake?" on the Check page.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewRecoveryHelp(
    job: ReviewJob,
    busy: Boolean,
    onDrop: (() -> Unit)?,
    onGiveUp: (() -> Unit)?,
    onUpdate: (() -> Unit)? = null,
    onCancelUpdate: (() -> Unit)? = null,
) {
    val (prompt, label, action) =
        when {
            job.updating && onCancelUpdate != null ->
                Triple(R.string.review_help_update_cancel_ask, R.string.review_help_update_cancel, onCancelUpdate)
            job.canUpdate && onUpdate != null -> {
                val ask = if (job.live && !job.noBox) R.string.review_help_update_ask_live else R.string.review_help_update_ask
                Triple(ask, R.string.review_help_update, onUpdate)
            }
            job.canDrop && onDrop != null -> {
                val ask = if (job.held) R.string.review_help_drop_ask_held else R.string.review_help_drop_ask
                Triple(ask, R.string.review_help_drop, onDrop)
            }
            job.canGiveUp && onGiveUp != null -> Triple(R.string.review_help_giveup_ask, R.string.review_help_giveup, onGiveUp)
            else -> return
        }
    // Big text puts the way out under its question rather than squeezing both.
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            tr(prompt),
            Modifier.align(Alignment.CenterVertically),
            style = tileStyle(13.5f, 18f, FontWeight.Normal),
            color = Tt.colors.text3,
        )
        InlineAction(tr(label), enabled = !busy, underline = true, onClick = action)
    }
}
