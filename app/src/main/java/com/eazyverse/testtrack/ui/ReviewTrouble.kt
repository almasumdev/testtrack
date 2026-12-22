package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
            job.updating && onCancelUpdate != null -> Triple("Changed your mind?", "Keep what I sent", onCancelUpdate)
            job.canUpdate && onUpdate != null ->
                Triple(if (job.live && !job.noBox) "Review not showing yet?" else "Wrong screenshot?", "Send an update", onUpdate)
            job.canDrop && onDrop != null ->
                Triple(if (job.held) "Don't want to wait?" else "Still can't install?", "Drop it", onDrop)
            job.canGiveUp && onGiveUp != null -> Triple("Can't finish?", "Give up review", onGiveUp)
            else -> return
        }
    // Big text puts the way out under its question rather than squeezing both.
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(prompt, Modifier.align(Alignment.CenterVertically), style = tileStyle(13.5f, 18f, FontWeight.Normal), color = Tt.colors.text3)
        InlineAction(label, enabled = !busy, underline = true, onClick = action)
    }
}
