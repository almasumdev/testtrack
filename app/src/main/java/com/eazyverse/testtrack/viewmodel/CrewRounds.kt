package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.content.Context
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.InstalledApps
import com.eazyverse.testtrack.data.UsageRepo
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.CrewApp
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.DebugLooks
import com.eazyverse.testtrack.ui.Snacks
import com.eazyverse.testtrack.ui.openAllRoundOf
import com.eazyverse.testtrack.ui.packageNames
import com.eazyverse.testtrack.ui.tonight
import kotlinx.coroutines.launch

/*
 * Tonight's round: what a tap on Open or Open all starts, and what it picks up when TestTrack is
 * back in front. Kept beside CrewViewModel rather than in it, which is long enough already.
 */

/**
 * Tonight's open: go to the app, stay a moment, come back.
 *
 * The whole obligation is opening somebody's app, so this launches it, through the round:
 * with the testing control floating over it when "display over other apps" is allowed.
 */
fun CrewViewModel.openApp(
    context: Context,
    app: CrewApp,
) = round(context, listOf(app))

/**
 * Walk the whole night, one app at a time: only what is on this phone and will count, since
 * the rest is installed, updated or installed from Play first, from its own row. A crew with an
 * owed app still to install adds nothing (openAllBlockers).
 */
fun CrewViewModel.openAll(
    context: Context,
    crewId: String? = null,
    /** The app ids as the crew's page shows them, so the round goes down its list. */
    order: List<String> = emptyList(),
) {
    // A second tap while the first is still reading the phone is dropped.
    if (opening?.isActive == true) return
    opening =
        viewModelScope.launch {
            // An optional first night is opened only from its own crew, where it says so.
            val asked = if (crewId == null) crews else crews.filter { it.id == crewId }.map { it.tonight }
            // The phone is read again here: the lock and the Play check must not rest on an old answer.
            InstalledApps.reread(context, asked.packageNames())
            round(
                context,
                openAllRoundOf(
                    asked,
                    copy = { pkg -> copyOf(context, pkg) },
                    sendingTonight = { pictures.sending(it.id, it.day) },
                    order = order,
                ),
            )
        }
}

private fun CrewViewModel.round(
    context: Context,
    apps: List<CrewApp>,
) {
    val first = apps.firstOrNull() ?: return
    DebugLooks.crewDemoRoundMessage(apps)?.let {
        say(it)
        return
    }
    if (apps.any { it.packageName.isBlank() }) {
        say(tr(R.string.run_round_cant_open, first.label))
        return
    }
    // Asked at the first app somebody opens: without it the phone reads no time in the app,
    // the server refuses the visit, and the evening silently does not count.
    if (!UsageRepo.hasAccess(context)) {
        needsUsageFor = first.label
        return
    }
    val stops =
        apps.map { app ->
            val notes = crews.firstNotNullOfOrNull { c -> c.seats.firstOrNull { it.id == app.id } }?.notes ?: app.notes
            app.toStop(notes)
        }
    if (!NightRound.canFloat(context) && !overlayAsked) {
        overlayAsked = true
        needsOverlayFor = stops
        return
    }
    pictures.ask(stops, float = true, context)
}

/** "Not now": the round runs without the control, coming back to TestTrack between apps. */
fun CrewViewModel.skipOverlay(context: Context) {
    val stops = needsOverlayFor ?: return
    needsOverlayFor = null
    pictures.ask(stops, float = false, context)
}

/**
 * Back in front. A round waiting on the overlay switch starts now, either way; otherwise the
 * app last visited is measured and recorded, and the round says how it went.
 */
fun CrewViewModel.settle(context: Context) {
    needsOverlayFor?.let { stops ->
        needsOverlayFor = null
        pictures.ask(stops, float = NightRound.canFloat(context), context)
        return
    }
    NightRound.onTestTrackInFront(context) { said ->
        said?.let(Snacks::show)
        load(context)
    }
    (context as? Activity)?.let(pictures::send) // What could not go yet.
}
