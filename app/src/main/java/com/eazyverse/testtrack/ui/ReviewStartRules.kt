package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/**
 * Shared rules: the steps that apply to this review, numbered, then what it pays and what a lost
 * dispute costs. The request-specific requirements and agreement follow separately.
 */
@Composable
internal fun ReviewStartRules(job: ReviewJob) {
    val within = if (job.live) FeedRules.LIVE_CLAIM_HOURS else FeedRules.CLAIM_HOURS
    val useMinutes = ((job.review.neededMs + 59_999L) / 60_000L).coerceAtLeast(1).toInt()
    var step = 0
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ReviewLineGap),
    ) {
        ReviewSectionTitle(Lucide.ShieldCheck, tr(R.string.review_rules_title))
        if (job.holdsSlot && !job.onPhone) {
            ReviewStep(++step, styledN(R.plurals.review_rules_hold, FeedRules.HOLD_MINUTES / 60, b = strongInk()))
        }
        ReviewStep(++step, styledN(R.plurals.review_rules_use, useMinutes, b = strongInk()))
        if (job.paced) {
            val again = trn(R.plurals.review_hours, FeedRules.LIVE_AGAIN_HOURS)
            ReviewStep(++step, strong(R.string.review_rules_come_back, again, trn(R.plurals.review_minutes_more, useMinutes)))
        } else if (job.live) {
            ReviewStep(++step, styledN(R.plurals.review_rules_another_day, FeedRules.LIVE_RETURN_HOURS, b = strongInk()))
        }
        if (job.live) {
            val half = strong(R.string.review_rules_half)
            val body =
                if (job.paced) {
                    styledN(R.plurals.review_rules_after_open, FeedRules.LIVE_OPEN_HOURS, b = strongInk())
                } else {
                    strong(R.string.review_rules_give_review)
                }
            ReviewStep(++step, body, half, tr(R.string.review_rules_half_title))
        } else {
            ReviewStep(++step, strong(R.string.review_rules_private))
        }
        if (job.paced) {
            ReviewStep(++step, styledN(R.plurals.review_rules_send_days, FeedRules.LIVE_FINISH_HOURS / 24, b = strongInk()))
        } else {
            ReviewStep(++step, styledN(R.plurals.review_rules_send_hours, within, b = strongInk()))
        }
        if (job.live) {
            ReviewStep(++step, AnnotatedString(tr(R.string.review_rules_keep)))
        }
        Spacer(Modifier.height(4.dp))
        ReviewIconLine(
            Lucide.CircleCheck,
            Tone.OK,
            styledN(R.plurals.review_rules_earn, job.post.reward, b = strongInk()),
        )
        ReviewIconLine(
            Lucide.TriangleAlert,
            Tone.BAD,
            styledN(R.plurals.review_rules_lost, FeedRules.STAKE, b = strongInk()),
        )
    }
}

/**
 * Only the checkbox's own 48dp target toggles agreement; the label and row do not. The checkbox sits
 * on the label's first line, and wrapped label lines hang under the text. The row's first 15dp (the
 * touch target's empty top) overlap the gap above, so the visible gap to the box is the section gap.
 */
@Composable
internal fun ReviewRulesAgreement(
    accepted: Boolean,
    onAccepted: (Boolean) -> Unit,
) {
    val t = Tt.colors
    val label = tr(R.string.review_rules_agree)
    val style = MaterialTheme.typography.bodyMedium
    // The first line's centre sits at the checkbox's centre (24dp down in the 48dp target).
    val firstLine = with(LocalDensity.current) { style.lineHeight.toDp() }
    val top = (AgreeTarget / 2 - firstLine / 2).coerceAtLeast(0.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = AgreeTarget)
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val lift = AgreeLift.roundToPx()
                layout(placeable.width, placeable.height - lift) { placeable.place(0, -lift) }
            },
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.width(RuleMarkSlot).height(AgreeTarget), contentAlignment = Alignment.Center) {
            Checkbox(
                checked = accepted,
                onCheckedChange = onAccepted,
                modifier = Modifier.requiredSize(AgreeTarget).semantics { contentDescription = label },
                colors = CheckboxDefaults.colors(checkedColor = t.accent, checkmarkColor = t.onAccent, uncheckedColor = t.text4),
            )
        }
        Text(
            label,
            Modifier.weight(1f).padding(start = RuleMarkGap, top = top),
            style = style,
            fontWeight = FontWeight.Medium,
            color = t.text,
        )
    }
}

private val AgreeTarget = 48.dp

/** The empty top of the 48dp target above the 18dp box: (48 - 18) / 2. */
private val AgreeLift = 15.dp
