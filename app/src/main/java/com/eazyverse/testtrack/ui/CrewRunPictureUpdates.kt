package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.CloudUpload
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn

/** Run's compact proof updates. Crew detail retains its existing page-level recovery card. */
@Composable
internal fun CrewRunPictureUpdates(
    apps: List<CrewApp>,
    actions: CrewActions,
) {
    val unique = apps.distinctBy { it.id }
    val missing = unique.filter { it.pictureDue && !actions.sendingPicture(it) }
    val sending = unique.filter { actions.sendingPicture(it) || actions.waitingPicture(it.id) }
    var choosing by remember { mutableStateOf<CrewApp?>(null) }
    if (missing.isNotEmpty()) {
        CrewCard(padding = CrewUpdatePadding) {
            missing.forEachIndexed { index, app ->
                if (index > 0) Spacer(Modifier.height(12.dp))
                StatusLine(
                    Lucide.Image,
                    tr(R.string.run_shots_missing),
                    tone = Tone.WARN,
                    note = AnnotatedString(tr(R.string.run_shots_time_saved, app.label)),
                    info =
                        tr(
                            R.string.common_join_sentences,
                            tr(R.string.run_shot_saved_why),
                            tr(R.string.run_shots_retake_or_saved),
                        ),
                ) { InlineAction(tr(R.string.run_shots_add), enabled = actions.busySeat != app.id) { choosing = app } }
            }
        }
    }
    if (sending.isNotEmpty()) {
        val late = sending.any { actions.latePicture(it.id) }
        val why = actions.picturesStuck
        val label =
            when {
                late -> tr(R.string.run_shots_waiting)
                why != null -> trn(R.plurals.run_shots_failed, sending.size)
                else -> trn(R.plurals.run_shots_uploading, sending.size)
            }
        val explanation =
            when {
                late -> {
                    val said = tr(R.string.run_shots_late_why)
                    why?.let { tr(R.string.common_join_sentences, said, it).trim() } ?: said
                }
                why != null -> tr(R.string.common_join_sentences, tr(R.string.run_shots_failed_why), why)
                else -> trn(R.plurals.run_shots_counts_once, sending.size)
            }
        CrewCard(padding = CrewUpdatePadding) {
            StatusLine(
                if (late) Lucide.Clock else Lucide.CloudUpload,
                label,
                tone =
                    when {
                        late -> Tone.BAD
                        why != null -> Tone.WARN
                        else -> Tone.QUIET
                    },
                note = if (late || why != null) AnnotatedString(trn(R.plurals.run_shots_saved, sending.size)) else null,
                info = explanation,
                actions =
                    if (late || why != null) ({ InlineAction(tr(R.string.common_retry), onClick = actions.onRetryPictures) }) else null,
            )
        }
    }
    choosing?.let { app -> CrewScreenshotChoice(app, actions) { choosing = null } }
}
