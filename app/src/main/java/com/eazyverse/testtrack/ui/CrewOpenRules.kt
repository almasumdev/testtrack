package com.eazyverse.testtrack.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.labelLines
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * The Open tab's rules card (docs/design/crew-open/rules.html, option A). Closed it is six fact
 * tiles; "All rules" opens the checked list in place. No rules between anything: spacing only.
 * Figures come from CrewRules and the crew's own size and run length, never a literal.
 */

private val TileFigure = TextStyles.RuleFigure
private val TileUnit = TextStyles.RuleUnit
private val TileLabel = TextStyles.RuleLabel
private val LineStyle = TextStyles.RuleLine
private val HeadingStyle = TextStyles.RuleHeading

@Composable
internal fun CrewRulesCard(
    runDays: Int = CrewRules.RUN_DAYS,
    size: Int = CrewRules.SEATS,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        SmallHeading(tr(R.string.seat_rules_heading), top = 0.dp)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FactTile("$size", trn(R.plurals.seat_fact_apps, size), tr(R.string.seat_fact_apps_label))
                FactTile("$runDays", trn(R.plurals.seat_fact_nights, runDays), tr(R.string.seat_fact_nights_label))
                FactTile("${CrewRules.SEAT_COST}", trn(R.plurals.seat_fact_tix, CrewRules.SEAT_COST), tr(R.string.seat_fact_tix_label))
            }
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FactTile("${CrewRules.OPEN_SECONDS}", tr(R.string.seat_fact_seconds), tr(R.string.seat_fact_seconds_label))
                FactTile(
                    "${CrewRules.FEEDBACK_BY_NIGHT}",
                    trn(R.plurals.seat_fact_nights, CrewRules.FEEDBACK_BY_NIGHT),
                    tr(R.string.seat_fact_feedback_label),
                )
                FactTile(
                    "${CrewRules.MISSES_IN_A_ROW}",
                    trn(R.plurals.seat_fact_misses, CrewRules.MISSES_IN_A_ROW),
                    tr(R.string.seat_fact_misses_label),
                    Tone.BAD,
                )
            }
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            AllRules(size)
        }
        RulesToggle(open) { open = !open }
    }
}

/** The one control that opens the rest: a full-width soft row at the bottom of the card. */
@Composable
private fun RulesToggle(
    open: Boolean,
    onToggle: () -> Unit,
) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "rulesChevron")
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(Tt.colors.tile)
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (open) tr(R.string.seat_rules_less) else tr(R.string.seat_rules_all),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Tt.colors.accentInk,
                maxLines = labelLines(1),
            )
            Spacer(Modifier.width(4.dp))
            Icon(Lucide.ChevronDown, null, Modifier.size(18.dp).rotate(turn), tint = Tt.colors.accentInk)
        }
    }
}

/** A big figure with its unit on one line and a short label under it. */
@Composable
private fun RowScope.FactTile(
    figure: String,
    unit: String,
    label: String,
    tone: Tone = Tone.ACCENT,
) {
    val ink = if (tone == Tone.BAD) tone.ink() else Tt.colors.tabSelected
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .tileFrame(RoundedCornerShape(12.dp), fill = Color.Transparent)
            .padding(start = 10.dp, top = 9.dp, end = 10.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(figure, style = TileFigure, color = ink, maxLines = 1)
            Spacer(Modifier.width(3.dp))
            Text(
                unit,
                Modifier.padding(bottom = 2.dp),
                style = TileUnit,
                color = Tt.colors.text3,
                maxLines = labelLines(1),
                overflow = TextOverflow.Clip,
            )
        }
        Text(label, Modifier.padding(top = 3.dp), style = TileLabel, color = Tt.colors.text3)
    }
}

// ------------------------------------------------------------------ the full list

@Composable
private fun AllRules(size: Int) {
    val bold = SpanStyle(fontWeight = FontWeight.SemiBold, color = Tt.colors.text)

    Column {
        RuleGroup(Lucide.CalendarDays, Tone.ACCENT, tr(R.string.seat_rules_run)) {
            RuleLine(styledN(R.plurals.seat_rule_starts, size, b = bold))
            RuleLine(AnnotatedString(tr(R.string.seat_rule_sent_back)))
        }
        RuleGroup(Lucide.Moon, Tone.ACCENT, tr(R.string.seat_rules_night)) {
            RuleLine(
                styledN(R.plurals.seat_rule_open, CrewRules.OPEN_SECONDS, CrewRules.OPEN_SECONDS, CrewRules.VISIT_SECONDS, b = bold),
            )
            RuleLine(AnnotatedString(tr(R.string.seat_rule_play_only)))
            RuleLine(styledN(R.plurals.seat_rule_old_version, CrewRules.UPDATE_GRACE_HOURS, b = bold))
            RuleLine(styled(R.string.seat_rule_feedback, CrewRules.FEEDBACK_BY_NIGHT, b = bold))
        }
        RuleGroup(Lucide.TriangleAlert, Tone.WARN, tr(R.string.seat_rules_missed)) {
            RuleLine(styledN(R.plurals.seat_rule_missed_day, CrewRules.MISS_UNOPENED, b = bold))
            RuleLine(styledN(R.plurals.seat_rule_warning, CrewRules.MISSES_IN_A_ROW, b = bold))
        }
        RuleGroup(Lucide.Coins, Tone.ACCENT, trn(R.plurals.seat_rules_tix, CrewRules.SEAT_COST)) {
            RuleLine(AnnotatedString(tr(R.string.seat_rule_back_leave)))
            RuleLine(styledN(R.plurals.seat_rule_back_reports, CrewRules.REPORTS_TO_RETURN, b = bold))
            RuleLine(AnnotatedString(tr(R.string.seat_rule_back_check)))
            RuleLine(AnnotatedString(tr(R.string.seat_rule_back_team)))
            RuleLine(AnnotatedString(tr(R.string.seat_rule_back_finish)))
            RuleLine(AnnotatedString(tr(R.string.seat_rule_kept)))
        }
    }
}

/** A section: a 28dp icon square and its heading, then its lines 6dp apart. 16dp of air above every group. */
@Composable
private fun RuleGroup(
    icon: ImageVector,
    tone: Tone,
    title: String,
    lines: @Composable () -> Unit,
) {
    Column(Modifier.padding(top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, 28.dp, tone, corner = 9.dp, glyph = 14.dp, tint = tone.ink())
            Spacer(Modifier.width(10.dp))
            Text(title, style = HeadingStyle, color = Tt.colors.text)
        }
        Column(
            Modifier.padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) { lines() }
    }
}

/** A 4dp dot flush at the content edge; wrapped lines hang under the text. */
@Composable
internal fun RuleLine(text: AnnotatedString) {
    Row(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .padding(top = 6.5.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(Tt.colors.text4),
        )
        Spacer(Modifier.width(8.dp))
        Text(text, Modifier.weight(1f), style = LineStyle, color = Tt.colors.text2)
    }
}
