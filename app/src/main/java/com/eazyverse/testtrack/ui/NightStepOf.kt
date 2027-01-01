package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.domain.NightApp
import com.eazyverse.testtrack.domain.NightCrew
import com.eazyverse.testtrack.domain.NightStep
import com.eazyverse.testtrack.domain.NightWait
import com.eazyverse.testtrack.domain.nightStep
import com.eazyverse.testtrack.viewmodel.FeedbackStop

/*
 * Tonight's next step from the crews and what this phone holds: every running crew for the Run tab,
 * one for its own page. The decision itself is [nightStep].
 */

/** Tonight, decided, with the crews' own apps behind it. */
internal class Night(
    val step: NightStep,
    /** What a feedback run started now goes through, in its order. */
    val stops: List<FeedbackStop>,
    private val crews: List<Crew>,
) {
    /** The apps the main button is about. */
    val apps: List<CrewApp> by lazy {
        val about = step.ids.toSet()
        crews.flatMap { it.apps }.filter { it.id in about }.distinctBy { it.id }
    }

    /** The crew whose nights the ask counts, named only where there is more than one. */
    val askCrew: String? get() = crews.takeIf { it.size > 1 }?.firstOrNull { it.id == step.ask?.crewId }?.name
}

internal fun nightOf(
    runs: List<Crew>,
    actions: CrewActions,
): Night {
    val going = runs.filter { it.phase == CrewPhase.RUN && !it.out && !it.nightsDone }
    val stops = going.associate { it.id to feedbackStopsOf(it, actions) }
    val facts =
        going.map { crew ->
            val asked = stops.getValue(crew.id).mapTo(HashSet()) { it.seatId }
            val owed = crew.apps.mapTo(HashSet()) { it.id }
            val locks = openAllBlockers(crew, { actions.copyOf(it) }, actions.sendingPicture).mapTo(HashSet()) { it.id }
            NightCrew(
                crew.id,
                crew.day,
                crew.runDays,
                // The strip has every other app of the run on every night, so feedback is asked for those off tonight too.
                (crew.apps + crew.optional + crew.strip.filter { !it.out }).distinctBy { it.id }.map { app ->
                    NightApp(
                        app.id,
                        wait = if (app.id in owed) nightWait(app, actions) else null,
                        asks = app.id in asked,
                        asksLater = crew.volunteer == null && feedbackAfterInstall(app, actions),
                        dueDay = app.feedbackDueDay,
                        locks = app.id in locks,
                    )
                },
            )
        }
    // The crew with the soonest night first; within a crew the run's own order stays.
    val soonest = { crew: Crew ->
        val asked = stops.getValue(crew.id).mapTo(HashSet()) { it.seatId }
        val due = (crew.apps + crew.optional + crew.strip).filter { it.id in asked && it.feedbackDueDay > 0 }
        due.minOfOrNull { it.feedbackDueDay - crew.day } ?: Int.MAX_VALUE
    }
    return Night(nightStep(facts), going.sortedBy(soonest).flatMap { stops.getValue(it.id) }.distinctBy { it.seatId }, going)
}

/** The apps a run would take in [crew]: a volunteer's none, and every late one, whatever else the phone is still reading. */
private fun feedbackStopsOf(
    crew: Crew,
    actions: CrewActions,
): List<FeedbackStop> {
    if (crew.volunteer != null) return emptyList()
    val stops = actions.feedbackStops(crew)
    val listed = stops.mapTo(HashSet()) { it.seatId }
    val late = crew.apps.filter { it.id !in listed && nightWait(it, actions) == NightWait.FEEDBACK }
    return stops + late.map { app -> feedbackStopOf(app, crew.id, crew.seats.firstOrNull { it.id == app.id }?.icon) }
}

/** One app on its own, as a feedback run takes it. */
internal fun feedbackStopOf(
    app: CrewApp,
    crewId: String,
    icon: String?,
    /** Play shows no feedback box for it, so the picture is of its page. */
    noBox: Boolean = false,
) = FeedbackStop(app.id, crewId, app.label, app.packageName, icon?.takeIf { it.isNotBlank() }, noBox = noBox)

/** What [app] waits for tonight, the first thing that has to go; null once it is settled. */
internal fun nightWait(
    app: CrewApp,
    actions: CrewActions,
): NightWait? {
    val copy = actions.copyOf(app.packageName)
    return when {
        app.done || app.reported -> null
        actions.sendingPicture(app) ->
            if (actions.picturesStuck != null || actions.latePicture(app.id)) NightWait.NOT_SENT else NightWait.SENDING
        !copy.installed -> NightWait.INSTALL
        copy.sideloaded -> NightWait.PLAY_COPY
        refusedHere(app, copy) -> NightWait.UPDATE
        app.feedbackLate -> if (feedbackGoing(app, actions)) NightWait.SENDING_FEEDBACK else NightWait.FEEDBACK
        app.pictureDue -> NightWait.PICTURE
        else -> NightWait.READY
    }
}

/** Its feedback picture is on its way, or in and the crew not read again yet. */
internal fun feedbackGoing(
    app: CrewApp,
    actions: CrewActions,
): Boolean = actions.feedbackUpload(app.id)?.let { !it.failed } == true

/** Its feedback is owed, and the phone has no Google Play copy to write it from: Play shows its box only for an installed app. */
internal fun feedbackAfterInstall(
    app: CrewApp,
    actions: CrewActions,
): Boolean {
    if (app.feedbackSent || app.reported || feedbackGoing(app, actions)) return false
    return !actions.isInstalled(app.packageName) || actions.sideloaded(app.packageName)
}
