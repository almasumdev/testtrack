package com.eazyverse.testtrack.ui

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr

/** The Run updates' install count opens just these apps, with the existing Play action. */
@Composable
internal fun CrewRunInstallsSheet(
    apps: List<CrewApp>,
    runs: List<Crew>,
    actions: CrewActions,
    onDismiss: () -> Unit,
) {
    PickerListSheet(
        title = tr(R.string.run_installs_title),
        onDismiss = onDismiss,
        gap = AppRowGap,
        leading = { IconTile(Lucide.Download, 36.dp, corner = 12.dp, glyph = 18.dp, tint = Tone.ACCENT.ink()) },
    ) { close ->
        if (apps.isEmpty()) item { Text(tr(R.string.run_installs_ready)) }
        items(apps, key = { it.id }) { app ->
            val seat = runs.asSequence().flatMap { it.seats.asSequence() }.firstOrNull { it.id == app.id }
            val install = {
                close {
                    if (seat != null) actions.onInstall(seat) else actions.onUpdateApp(app)
                }
            }
            AppRow(
                app.label,
                app.packageName,
                seat?.icon.orEmpty(),
                note =
                    AnnotatedString(
                        tr(if (actions.isInstalled(app.packageName)) R.string.run_installs_get_play else R.string.run_installs_missing),
                    ),
                end = AppEnd.Pill(tr(R.string.common_install), onClick = install),
                onClick = install,
                opens = false,
            )
        }
    }
}
