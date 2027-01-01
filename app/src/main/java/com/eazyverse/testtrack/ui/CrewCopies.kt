package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.AppNight
import com.eazyverse.testtrack.domain.OpensForm
import com.eazyverse.testtrack.domain.opensWhen
import com.eazyverse.testtrack.domain.tr

/*
 * The copy of an app on this phone, against what the crew has: an update out, and when the old
 * copy stops counting.
 */

/**
 * When the old copy stops counting, said short for a row: "6:40 PM" today, "tomorrow 6:40 PM",
 * or null when the owner's time is unknown or already past.
 */
internal fun updateBy(
    app: CrewApp,
    now: java.time.Instant = java.time.Instant.now(),
): String? {
    val told =
        runCatching {
            java.time.OffsetDateTime
                .parse(app.versionAt)
                .toInstant()
        }.getOrNull() ?: return null
    val by = told.plusSeconds(CrewRules.UPDATE_GRACE_HOURS * 3600L)
    if (!by.isAfter(now)) return null
    return opensWhen(by, now, form = OpensForm.ROW)
}

/** The sheet's line about an update out: whose version, and until when the old copy counts. */
internal fun updateLine(
    app: CrewApp,
    owner: String,
): String {
    val named = app.versionName.isNotBlank()
    val by = updateBy(app)
    return if (app.updateRequired || by == null) {
        if (named) tr(R.string.run_update_named_now, owner, app.versionName) else tr(R.string.run_update_new_now, owner)
    } else {
        if (named) tr(R.string.run_update_named_until, owner, app.versionName, by) else tr(R.string.run_update_new_until, owner, by)
    }
}

/** The copy on this phone is older than the version the owner told the crew about. */
internal fun olderHere(
    app: CrewApp,
    actions: CrewActions,
): Boolean {
    val newer = app.versionCode ?: return false
    return actions.isInstalled(app.packageName) && (actions.localVersion(app.packageName) ?: newer) < newer
}

/** What this phone holds of an app, as the server judges an open of it. */
data class HereCopy(
    val installed: Boolean,
    /** Google Play put it here, and that has been read: a copy from Android Studio or a file does not count. */
    val fromPlay: Boolean = true,
    val versionCode: Long? = null,
    /** Known to be from somewhere else. False while the source is still being read, so nothing warns early. */
    val sideloaded: Boolean = installed && !fromPlay,
)

/** The copy of [pkg] on this phone, as the rows see it. */
internal fun CrewActions.copyOf(pkg: String) = HereCopy(isInstalled(pkg), fromPlay(pkg), localVersion(pkg), sideloaded(pkg))

/**
 * An open of [app] from [copy] the server will refuse: a copy Google Play did not install, or one
 * older than the owner's newest once its 24 hours are over. Its row offers the way out instead.
 */
fun refusedHere(
    app: CrewApp,
    copy: HereCopy,
): Boolean {
    if (!copy.installed) return false
    if (copy.sideloaded) return true
    val newer = app.versionCode ?: return false
    return app.updateRequired && (copy.versionCode ?: newer) < newer
}

/**
 * What Open all opens: owed tonight, on this phone, and nothing the server is known to refuse.
 * Left out too: an app whose feedback is late, and one whose tonight's picture is only waiting to
 * send. What is left out stays on its row, with its own button.
 *
 * A copy whose source is still being read counts here, so counts and cards never flash. The round
 * itself ([openAllRoundOf]) takes only a copy known to be Play's.
 */
fun openAllOf(
    apps: List<CrewApp>,
    copy: (String) -> HereCopy,
    sendingTonight: (CrewApp) -> Boolean = { false },
): List<CrewApp> =
    apps.filter { app ->
        val here = copy(app.packageName)
        !app.done && !app.reported && !app.feedbackLate && here.installed && !refusedHere(app, here) && !sendingTonight(app)
    }

/**
 * The apps that lock a crew's Open all: owed tonight and not on this phone. Opening everybody
 * else's while one was never installed is not fair to its owner. Reporting it lifts it, and so does
 * a skip its owner earned by leaving the reader's own app unopened. One already opened never
 * locks, and nor do the reader's own app or one that is optional, let off or out tonight.
 * A volunteer is under the same rule, except on a first night that is optional.
 */
fun openAllBlockers(
    crew: Crew,
    copy: (String) -> HereCopy,
    sendingTonight: (CrewApp) -> Boolean = { false },
): List<CrewApp> =
    crew.apps.filter { app ->
        crew.volunteer?.optionalNight != true &&
            !app.done &&
            !app.reported &&
            !app.pictureDue &&
            !sendingTonight(app) &&
            !app.own &&
            app.skips == 0 &&
            app.packageName.isNotBlank() &&
            !copy(app.packageName).installed
    }

/** What Open all takes from one crew: [openAllOf], or nothing while the crew is locked. */
fun openAllIn(
    crew: Crew,
    copy: (String) -> HereCopy,
    sendingTonight: (CrewApp) -> Boolean = { false },
): List<CrewApp> = if (openAllBlockers(crew, copy, sendingTonight).isEmpty()) openAllOf(crew.apps, copy, sendingTonight) else emptyList()

/**
 * What a round of Open all opens: [openAllIn] per crew, then the reader's own app of each crew that
 * has something to open, last, so they do not forget to open it. Only an app of theirs that is in
 * the run, in a running crew and on this phone; one that is not here is left out without a word.
 * It is marked [CrewApp.own]: only opened, with no timer and nothing sent for it.
 * Another tester's app goes in only once its copy is known to be from Play. [order] is the app ids as the
 * page that asked shows them; empty keeps each crew's own order.
 */
fun openAllRoundOf(
    crews: List<Crew>,
    copy: (String) -> HereCopy,
    sendingTonight: (CrewApp) -> Boolean = { false },
    order: List<String> = emptyList(),
): List<CrewApp> {
    val theirs =
        crews
            .map { crew -> crew to openAllIn(crew, copy, sendingTonight).filter { copy(it.packageName).fromPlay } }
            .filter { it.second.isNotEmpty() }
    val own =
        theirs.mapNotNull { (crew, _) ->
            val seat = crew.mine ?: return@mapNotNull null
            val runs = crew.phase == CrewPhase.RUN && !crew.out && seat.state == SeatState.CONFIRMED
            if (!runs || seat.packageName.isBlank() || !copy(seat.packageName).installed) return@mapNotNull null
            CrewApp(seat.id, seat.appName, seat.packageName, seat.owner, crew.name, day = crew.day, notes = seat.notes, own = true)
                .copy(ownerKey = seat.ownerKey)
        }
    return theirs.flatMap { it.second }.inOrder(order) { it.id } + own.distinctBy { it.id }
}

/**
 * [crews] with every app whose picture has reached the server since the answer was read marked
 * opened: its visit was counted already, and the picture was the only thing it waited for. The
 * next read says the same, so this only closes the gap before it.
 */
internal fun withLandedPictures(
    crews: List<Crew>,
    landed: Set<AppNight>,
): List<Crew> {
    if (landed.isEmpty()) return crews

    fun marked(apps: List<CrewApp>) =
        apps.map { if (!it.done && AppNight(it.id, it.day) in landed) it.copy(done = true, pictureDue = false) else it }
    return crews.map { it.copy(apps = marked(it.apps), optional = marked(it.optional), strip = marked(it.strip)) }
}
