package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquareText
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.FeedbackStop

/** The apps a feedback run would go through now, over every crew the reader owes it in. A volunteer owes none. */
internal fun feedbackOwed(
    runs: List<Crew>,
    actions: CrewActions,
): List<FeedbackStop> =
    runs
        .filter { !it.out && !it.nightsDone && it.volunteer == null }
        .flatMap(actions.feedbackStops)
        .distinctBy { it.seatId }

/**
 * The Run page's one line about private feedback: how many apps still need it, by when, and Start,
 * which goes through them one after the other. Amber once any of them is overdue.
 */
@Composable
internal fun FeedbackRunCard(
    stops: List<FeedbackStop>,
    runs: List<Crew>,
    onStart: (List<FeedbackStop>) -> Unit,
) {
    val seats = stops.mapTo(HashSet()) { it.seatId }
    // The strip has them on every night of the run.
    val apps = runs.flatMap { it.apps + it.strip }.distinctBy { it.id }.filter { it.id in seats }
    val late = apps.count { it.feedbackLate }
    val due = apps.filter { it.feedbackDueDay > 0 }.minOfOrNull { it.feedbackDueDay }
    val note =
        when {
            late == stops.size -> tr(R.string.frun_row_late)
            late > 0 -> trn(R.plurals.frun_row_late_some, late)
            due != null -> tr(R.string.frun_row_by, due)
            else -> null
        }
    val amber = SpanStyle(color = Tt.colors.warn, fontWeight = FontWeight.Medium)
    CrewCard(padding = CrewUpdatePadding) {
        StatusLine(
            Lucide.MessageSquareText,
            trn(R.plurals.run_attention_feedback, stops.size),
            tone = if (late > 0) Tone.WARN else Tone.QUIET,
            note = note?.let { if (late > 0) AnnotatedString(it, amber) else AnnotatedString(it) },
        ) { RowPill(tr(R.string.cpage_feedback_start), PillKind.SOFT) { onStart(stops) } }
    }
}

// ------------------------------------------------------------------ previews

@Composable
private fun FeedbackRunCardSamples() {
    fun crew(vararg late: Boolean) =
        Crew(
            "crew",
            "Crew 64",
            CrewPhase.RUN,
            apps = late.mapIndexed { i, it -> CrewApp("$i", "App $i", "com.example.a$i", "Nadia", feedbackDueDay = 7, feedbackLate = it) },
        )

    fun stops(crew: Crew) = crew.apps.map { FeedbackStop(it.id, crew.id, it.label, it.packageName, null) }
    Column(Modifier.padding(Gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(crew(false, false, false), crew(true, false, false), crew(true)).forEach { crew ->
            FeedbackRunCard(stops(crew), listOf(crew)) {}
        }
    }
}

@Preview(name = "Feedback row, 360dp", widthDp = 360)
@Preview(name = "Feedback row, font 1.5", widthDp = 360, fontScale = 1.5f)
@Composable
private fun FeedbackRunCardPreview() = TestTrackTheme(darkTheme = false) { FeedbackRunCardSamples() }

@Preview(name = "Feedback row, dark", widthDp = 360)
@Composable
private fun FeedbackRunCardDarkPreview() = TestTrackTheme(darkTheme = true) { FeedbackRunCardSamples() }
