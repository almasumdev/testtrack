package com.eazyverse.testtrack.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private enum class AppPickerPhase { OPENING, LOADING, READY }

/**
 * Choosing which app, from Circle's Ask for feedback. Crew's Take a seat has its own sheet,
 * [CrewSeatSheet], which also walks the app through what it needs.
 *
 * Every app lives on My apps now, so the button asks which one rather than for a link: the apps
 * that can go there, then a way to add a new one, which opens the add page.
 */
@Composable
internal fun AppPickerSheet(
    apps: List<AppEntry>,
    /** My apps has not answered yet, so an empty list says nothing about what there is. */
    loading: Boolean,
    onPick: (AppEntry) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fits = apps.filter { it.canFeedback }
    val waiting = loading && apps.isEmpty()
    val waitingNow by rememberUpdatedState(waiting)
    var phase by remember { mutableStateOf(if (waiting) AppPickerPhase.OPENING else AppPickerPhase.READY) }
    // Fast replies replace the quiet opening frame immediately, without ever starting shimmer.
    LaunchedEffect(waiting) {
        if (!waiting && phase == AppPickerPhase.OPENING) phase = AppPickerPhase.READY
    }
    LaunchedEffect(Unit) {
        if (phase == AppPickerPhase.READY) return@LaunchedEffect
        delay(180)
        if (!waitingNow || phase == AppPickerPhase.READY) return@LaunchedEffect
        phase = AppPickerPhase.LOADING
        // Once visible, don't flash the skeleton for only a frame or two.
        delay(300)
        snapshotFlow { waitingNow }.first { !it }
        phase = AppPickerPhase.READY
    }
    var typed by rememberSaveable { mutableStateOf("") }
    val found = fits.filter { typed.isBlank() || it.name.contains(typed.trim(), true) || it.pkg.contains(typed.trim(), true) }
    PickerSheet(
        title = tr(R.string.apps_picker_title),
        subtitle =
            when {
                phase != AppPickerPhase.READY || fits.isNotEmpty() -> tr(R.string.apps_picker_can_go)
                apps.isEmpty() -> tr(R.string.apps_picker_none)
                else -> tr(R.string.apps_picker_all_open)
            },
        onDismiss = onDismiss,
        search = if (fits.size > SEARCH_OVER) sheetSearch(typed, { typed = it }, tr(R.string.apps_pick_search)) else null,
        footer =
            if (phase != AppPickerPhase.READY) {
                null
            } else {
                { close ->
                    Outlined(
                        tr(R.string.apps_picker_add),
                        Modifier.fillMaxWidth(),
                        icon = { Icon(Lucide.Plus, null, Modifier.size(18.dp)) },
                    ) { close(onAdd) }
                }
            },
    ) { close ->
        Crossfade(
            targetState = phase,
            modifier = Modifier.fillMaxWidth().animateContentSize(tween(180)),
            animationSpec = tween(180),
            label = "app-picker-load",
        ) { shown ->
            Column {
                when (shown) {
                    AppPickerPhase.OPENING -> Spacer(Modifier.height(180.dp))
                    AppPickerPhase.LOADING -> {
                        // A short picker, not a whole page of placeholders that abruptly shrinks.
                        repeat(3) {
                            AppRowLoading()
                            Spacer(Modifier.height(AppRowGap))
                        }
                    }
                    AppPickerPhase.READY -> {
                        found.forEach { app ->
                            PickRow(app) { close { onPick(app) } }
                            Spacer(Modifier.height(AppRowGap))
                        }
                        if (found.isEmpty() && fits.isNotEmpty()) NothingFound(tr(R.string.apps_picker_no_match, typed.trim()))
                    }
                }
            }
        }
    }
}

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
