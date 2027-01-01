package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr

/** The compact summary's View action names each blocker and keeps its existing recovery action. */
@Composable
internal fun CrewRunAttentionSheet(
    attention: CrewRunAttention,
    runs: List<Crew>,
    actions: CrewActions,
    onOpenCrew: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    PickerListSheet(
        title =
            tr(
                when (attention.kind) {
                    CrewRunAttentionKind.FEEDBACK -> R.string.run_attention_feedback_title
                    CrewRunAttentionKind.UPDATE -> R.string.run_attention_update_title
                    CrewRunAttentionKind.MIXED -> R.string.run_attention_mixed_title
                },
            ),
        onDismiss = onDismiss,
        gap = AppRowGap,
        leading = { IconTile(Lucide.TriangleAlert, 36.dp, Tone.WARN, corner = 12.dp, glyph = 18.dp, tint = Tone.WARN.ink()) },
    ) { close ->
        if (attention.apps.isEmpty()) item { Text(tr(R.string.run_attention_ready)) }
        items(attention.apps, key = { it.id }) { app ->
            val crew = runs.firstOrNull { run -> run.apps.any { it.id == app.id } }
            val seat =
                crew?.seats?.firstOrNull { it.id == app.id }
                    ?: CrewSeat(app.id, app.label, app.owner, app.packageName, ownerKey = app.ownerKey)
            val state = crewRunAppState(app, seat, CrewRunAppKind.REQUIRED, actions)
            val act = { close { if (state.action != null) state.run() else crew?.let { onOpenCrew(it.id) } } }
            AppRow(
                app.label,
                app.packageName,
                seat.icon,
                note = AnnotatedString(state.text),
                end =
                    AppEnd.Pill(
                        state.action ?: tr(R.string.run_view_crew),
                        busy = actions.busySeat == app.id || state.busy,
                        onClick = act,
                    ),
                onClick = act,
                opens = false,
            )
        }
    }
}
