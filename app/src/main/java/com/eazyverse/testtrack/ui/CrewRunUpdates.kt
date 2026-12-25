package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageCircle
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/** Compact actionable updates, outside tonight's progress and start button. */
@Composable
internal fun CrewRunUpdates(
    runs: List<Crew>,
    tonight: List<CrewApp>,
    actions: CrewActions,
    onOpenCrew: (String) -> Unit,
) {
    val risky = runs.filter { it.atRisk && it.owed > 0 }
    val installs = tonight.filter { !actions.isInstalled(it.packageName) || actions.sideloaded(it.packageName) }.distinctBy { it.id }
    val apps = runs.filter { !it.out && !it.nightsDone }.flatMap { it.apps + it.optional }
    val pictures = apps.any { it.pictureDue || actions.sendingPicture(it) || actions.waitingPicture(it.id) }
    val attention = if (risky.isEmpty() && installs.isEmpty() && !pictures) crewRunAttention(tonight, actions) else null
    var installsOpen by rememberSaveable { mutableStateOf(false) }
    var attentionOpen by rememberSaveable { mutableStateOf(false) }

    if (risky.isNotEmpty() || installs.isNotEmpty() || pictures || attention != null) {
        Column {
            CrewHeading(tr(R.string.run_updates_heading))
            Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (risky.isNotEmpty()) MissedNightCard(risky, onOpenCrew)
                if (installs.isNotEmpty()) {
                    CrewCard(padding = CrewUpdatePadding) {
                        StatusLine(
                            Lucide.Download,
                            trn(R.plurals.run_updates_to_install, installs.size),
                            note = AnnotatedString(trn(R.plurals.run_updates_get_copy, installs.size)),
                        ) { InlineAction(tr(R.string.run_updates_view)) { installsOpen = true } }
                    }
                }
                if (pictures) CrewRunPictureUpdates(apps, actions)
                attention?.let { note ->
                    CrewCard(padding = CrewUpdatePadding) {
                        StatusLine(
                            when (note.kind) {
                                CrewRunAttentionKind.FEEDBACK -> Lucide.MessageCircle
                                CrewRunAttentionKind.UPDATE -> Lucide.RefreshCw
                                CrewRunAttentionKind.MIXED -> Lucide.TriangleAlert
                            },
                            note.title,
                            tone = Tone.WARN,
                            info = note.explanation,
                        ) { InlineAction(tr(R.string.run_updates_view)) { attentionOpen = true } }
                    }
                }
            }
        }
    }
    if (installsOpen) CrewRunInstallsSheet(installs, runs, actions) { installsOpen = false }
    if (attentionOpen && attention != null) CrewRunAttentionSheet(attention, runs, actions, onOpenCrew) { attentionOpen = false }
}

/** The inside of an update card: 14 at the sides, 12 above and below. */
internal val CrewUpdatePadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)

@Composable
private fun MissedNightCard(
    risky: List<Crew>,
    onOpenCrew: (String) -> Unit,
) {
    val deadline = SpanStyle(fontWeight = FontWeight.Medium, color = Tt.colors.text)
    CrewCard(padding = CrewUpdatePadding) {
        risky.forEachIndexed { index, crew ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            StatusLine(
                Lucide.TriangleAlert,
                if (risky.size == 1) tr(R.string.run_updates_missed) else tr(R.string.run_updates_missed_in, crewShown(crew.name)),
                tone = Tone.WARN,
                // With one crew the heading does not name it, so this line does.
                note =
                    if (risky.size == 1) {
                        styledN(R.plurals.run_updates_left_in, crew.owed, crew.owed, crewShown(crew.name), b = deadline)
                    } else {
                        styledN(R.plurals.run_updates_left, crew.owed, b = deadline)
                    },
                info = tr(R.string.common_join_sentences, tr(R.string.run_miss_tonight_too), tr(R.string.run_updates_finish)),
            ) { InlineAction(tr(R.string.run_view_crew)) { onOpenCrew(crew.id) } }
        }
    }
}
