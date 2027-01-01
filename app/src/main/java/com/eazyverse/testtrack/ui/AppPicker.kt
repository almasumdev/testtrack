package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt

/**
 * Choosing which app, from Circle's Ask for feedback. Crew's Take a seat has its own sheet,
 * [CrewSeatSheet], which also walks the app through what it needs.
 *
 * Every app lives on My apps now, so the button asks which one rather than for a link: the apps
 * that can go there, then a way to add a new one, which opens the add page.
 *
 * It opens whole: [AppsAsk] holds it back until [apps] is known, or is known to have [failed].
 */
@Composable
internal fun AppPickerSheet(
    apps: List<AppEntry>,
    /** My apps could not be read and nothing is kept, so an empty list says nothing about what there is. */
    failed: Boolean,
    onPick: (AppEntry) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fits = apps.filter { it.canFeedback }
    var typed by rememberSaveable { mutableStateOf("") }
    val found = fits.filter { typed.isBlank() || it.name.contains(typed.trim(), true) || it.pkg.contains(typed.trim(), true) }
    PickerSheet(
        title = tr(R.string.apps_picker_title),
        subtitle =
            when {
                failed -> tr(R.string.seat_sheet_load_failed)
                fits.isNotEmpty() -> tr(R.string.apps_picker_can_go)
                apps.isEmpty() -> tr(R.string.apps_picker_none)
                else -> tr(R.string.apps_picker_all_open)
            },
        onDismiss = onDismiss,
        search = if (fits.size > SEARCH_OVER) sheetSearch(typed, { typed = it }, tr(R.string.apps_pick_search)) else null,
        footer = { close -> AppsSheetButton(tr(R.string.apps_picker_add), Lucide.Plus) { close(onAdd) } },
    ) { close ->
        if (failed) AppsNotRead(Modifier.padding(bottom = 4.dp))
        found.forEach { app ->
            PickRow(app) { close { onPick(app) } }
            Spacer(Modifier.height(AppRowGap))
        }
        if (found.isEmpty() && fits.isNotEmpty()) NothingFound(tr(R.string.apps_picker_no_match, typed.trim()))
    }
}

/** The button at the foot of a sheet that lists your apps: a new app, or another try at reading them. */
@Composable
internal fun AppsSheetButton(
    label: String,
    icon: ImageVector,
    busy: Boolean = false,
    onClick: () -> Unit,
) = Outlined(
    label,
    Modifier.fillMaxWidth(),
    icon = {
        if (busy) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Tt.colors.text4)
        } else {
            Icon(icon, null, Modifier.size(18.dp))
        }
    },
    enabled = !busy,
    onClick = onClick,
)

/** In place of the apps in a sheet, when they could not be read. */
@Composable
internal fun AppsNotRead(modifier: Modifier = Modifier) =
    IconLine(
        Lucide.TriangleAlert,
        Tt.colors.warn,
        AnnotatedString(tr(R.string.seat_sheet_offline)),
        TextStyles.PageLine,
        Tt.colors.text2,
        modifier.padding(horizontal = 2.dp),
        iconSize = 16.dp,
    )

/** The same outline and source mark as My apps, with the package ID in place of its status. */
@Composable
private fun PickRow(
    app: AppEntry,
    onClick: () -> Unit,
) {
    AppRow(
        app.name,
        app.pkg,
        app.icon,
        note = AnnotatedString(app.pkg.isolated()),
        noteCuts = true,
        onClick = onClick,
        live = app.live,
        ownIcon = true,
    )
}
