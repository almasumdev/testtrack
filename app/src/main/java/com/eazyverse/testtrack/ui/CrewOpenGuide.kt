package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Armchair
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Trophy
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.labelLines
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * The Open tab's guide, under the crew that is filling: what a crew is,
 * how the fortnight goes in four lines, and the rules card (closed to six fact tiles).
 *
 * Every number is the server's rule (CrewRules mirrors app/core/rules.py), so the page cannot
 * promise what the server will not do. What an account still needs before a seat is not here: it
 * sits in the crew box (CrewJoinChecklist.kt).
 */

/** The guide's parts, in the order somebody reads them. */
internal fun LazyListScope.crewGuide(
    runDays: Int = CrewRules.RUN_DAYS,
    /** The size of the crew a seat here goes into. */
    size: Int = CrewRules.SEATS,
) {
    item(key = "story") { GuideRow { CrewCard(padding = PaddingValues(16.dp)) { CrewStory(size) } } }
    item(key = "journey") { GuideRow { CrewCard(padding = PaddingValues(16.dp)) { CrewJourney(size) } } }
    item(key = "rules") { GuideRow { CrewCard(padding = PaddingValues(16.dp)) { CrewRulesCard(runDays, size) } } }
}

@Composable
private fun GuideRow(content: @Composable () -> Unit) {
    Box(Modifier.padding(horizontal = Gutter)) { content() }
}

// ------------------------------------------------------------------ what a crew is

@Composable
private fun CrewStory(size: Int) {
    SmallHeading(tr(R.string.seat_guide_what), top = 0.dp)
    val strong = SpanStyle(fontWeight = FontWeight.SemiBold, color = Tt.colors.accentInk)
    Text(
        styled(
            R.string.seat_guide_story,
            trn(R.plurals.seat_guide_developers, size),
            trn(R.plurals.common_days, CrewRules.RUN_DAYS),
            b = strong,
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = Tt.colors.text2,
    )
    Text(
        tr(
            R.string.seat_guide_google,
            trn(R.plurals.seat_guide_testers, CrewRules.FLOOR),
            trn(R.plurals.common_days, CrewRules.RUN_DAYS),
            size,
        ),
        Modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = Tt.colors.text2,
    )
}

// ------------------------------------------------------------------ how it goes

private class Step(
    val icon: ImageVector,
    val title: String,
    val line: String,
)

/** Four steps, each one line under its name beside a 40dp tile, so the text is never taller than the icon. */
@Composable
private fun CrewJourney(size: Int) {
    SmallHeading(tr(R.string.seat_guide_how), top = 0.dp)
    val steps =
        listOf(
            Step(Lucide.Armchair, tr(R.string.seat_guide_fill), tr(R.string.seat_guide_fill_line, size)),
            Step(Lucide.Download, tr(R.string.seat_guide_install, size - 1), tr(R.string.seat_guide_install_line)),
            Step(
                Lucide.Play,
                tr(R.string.seat_guide_open),
                tr(
                    R.string.seat_guide_open_line,
                    trn(R.plurals.seat_seconds, CrewRules.OPEN_SECONDS),
                    trn(R.plurals.common_days, CrewRules.RUN_DAYS),
                ),
            ),
            Step(Lucide.Trophy, tr(R.string.seat_guide_apply), tr(R.string.seat_guide_apply_line)),
        )
    steps.forEachIndexed { index, step -> JourneyRow(step, first = index == 0) }
}

private val JourneyTitle = AppTileName
private val JourneyNote = tileStyle(12.5f, 15f, FontWeight.Normal)

@Composable
private fun JourneyRow(
    step: Step,
    first: Boolean,
) {
    val t = Tt.colors
    Row(Modifier.padding(top = if (first) 0.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(step.icon, 40.dp, glyph = 20.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(step.title, style = JourneyTitle, color = t.text, maxLines = labelLines(1), overflow = TextOverflow.Ellipsis)
            Text(step.line, style = JourneyNote, color = t.text3, maxLines = labelLines(1), overflow = TextOverflow.Ellipsis)
        }
    }
}
