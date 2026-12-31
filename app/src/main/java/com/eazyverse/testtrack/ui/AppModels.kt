package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.FIRST_GROUP
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn

/*
 * My apps as the screens draw it: each app added once, one status line and the problems it has.
 *
 * Mapped from the server's answer in the view model, so no screen here reaches the network to
 * be drawn, and every word a tile says is worked out by plain functions a test can call.
 */

/** Where an app is with crews: the newest seat that was not simply given up. */
data class AppCrewStatus(
    /** waiting, checking, starting, testing, finished, rejected or removed. */
    val state: String,
    val crewId: String,
    val crewName: String,
    val day: Int = 0,
    val runDays: Int = CrewRules.RUN_DAYS,
)

/** The newest feedback request for an app. */
data class AppFeedbackStatus(
    /** collecting, done or closed. */
    val state: String,
    val postId: String,
    val done: Int = 0,
    val bought: Int = 0,
    /** Reviews of this request waiting for the owner to accept or refuse. */
    val toCheck: Int = 0,
    /** Taken off Circle because testers could not install the app. */
    val unlisted: Boolean = false,
)

/** One app on My apps. */
data class AppEntry(
    val id: String,
    val pkg: String,
    val name: String,
    /** Play's icon, or ours for one picked from a phone; blank only for an app typed on an old build. */
    val icon: String = "",
    val developer: String = "",
    /** What the app is, as Play has it or its owner wrote it; blank when there is nothing. */
    val shortDescription: String = "",
    val fullDescription: String = "",
    val live: Boolean = false,
    /** play, crew or review; null while unverified. */
    val verifiedBy: String? = null,
    val crew: AppCrewStatus? = null,
    val crewsDone: Int = 0,
    val feedback: AppFeedbackStatus? = null,
    val reviewsReceived: Int = 0,
    val canCrew: Boolean = false,
    val canFeedback: Boolean = false,
    val canDelete: Boolean = false,
    val whyNotDelete: String = "",
    /** The testers group it takes to install it. */
    val testerGroup: String = FIRST_GROUP,
) {
    val verified: Boolean get() = verifiedBy != null

    /** A feedback request still collecting. */
    val collecting: Boolean get() = feedback?.state == "collecting"
}

/** What the status line under an app's name is coloured and weighted as. */
enum class StatusTone { ACCENT, BODY, QUIET, FAINT, WARN }

/** The small icon that may lead the status line. */
enum class StatusMark { NONE, DONE, WAITING, WARN }

/**
 * The one line under an app's name: [text], then [crew] the crew's name, then [tail] for a language
 * whose words go on after the name. Only the name may end in an ellipsis when the line is short of
 * room.
 */
data class AppStatusLine(
    val text: String,
    val crew: String = "",
    val tone: StatusTone = StatusTone.BODY,
    val mark: StatusMark = StatusMark.NONE,
    val tail: String = "",
)

/** Stands where the crew's name goes, while the sentence round it is filled in. */
private const val CREW_SLOT = "\u0001"

/**
 * The sentence [id] as a line cut at its crew's name, which is always its last argument, so the
 * name can be shortened on its own wherever the language puts it.
 */
internal fun aroundCrew(
    id: Int,
    crew: String,
    vararg args: Any,
): AppStatusLine {
    val said = tr(id, *args, CREW_SLOT)
    return AppStatusLine(said.substringBefore(CREW_SLOT), crew, tail = said.substringAfter(CREW_SLOT, ""))
}

/** What is wrong with an app, shown by a mark on the right of its tile rather than in its status. */
enum class AppProblem { UNLISTED, NOT_VERIFIED, SENT_BACK, TAKEN_OUT }

/** A count as a tile says it: the number, or "99+" above the cap. */
fun cappedCount(
    count: Int,
    cap: Int = 99,
): String = if (count > cap) "$cap+" else "$count"

/** Reviews of this app's request that wait for its owner to accept or refuse. */
val AppEntry.toCheck: Int get() = feedback?.toCheck?.coerceAtLeast(0) ?: 0

/** Where one request stands, as its card says it at the top right. */
enum class RequestState(
    private val labelRes: Int,
    private val datedRes: Int,
) {
    ON_CIRCLE(R.string.apps_request_on_circle, R.string.apps_request_on_circle_on),
    OFF_CIRCLE(R.string.apps_request_off_circle, R.string.apps_request_off_circle_on),
    DONE(R.string.apps_request_done, R.string.apps_request_done_on),
    CLOSED(R.string.apps_request_closed, R.string.apps_request_closed_on),
    ;

    val label: String get() = tr(labelRes)

    /** The state with the day it ended: "Done Nov 9". */
    fun dated(day: String): String = tr(datedRes, day)
}

/** One bought review, as a face on a request's card: the word under its count, and how it is read out. */
enum class ReviewFace(
    internal val wordRes: Int,
    internal val spokenRes: Int,
) {
    DONE(R.string.apps_faces_word_done, R.plurals.apps_faces_spoken_done),
    TO_CHECK(R.string.apps_faces_word_to_check, R.plurals.apps_faces_spoken_to_check),
    IN_PROGRESS(R.string.apps_faces_word_under_way, R.plurals.apps_faces_spoken_under_way),
    OPEN(R.string.apps_faces_word_open, R.plurals.apps_faces_spoken_open),
}

/** A request's reviews, one count for each face. */
data class ReviewCounts(
    val done: Int = 0,
    val toCheck: Int = 0,
    val inProgress: Int = 0,
    val open: Int = 0,
) {
    val total: Int get() = done + toCheck + inProgress + open

    /** In: accepted, or waiting for the owner to accept or refuse. */
    val inCount: Int get() = done + toCheck
}

private val IN_PROGRESS_STATES = setOf("claimed", "installed", "used", "checking")

/** Accepted is what the server counts as done; open is what was bought and nobody has started. */
fun Request.reviewCounts(): ReviewCounts {
    val done = this.done.coerceAtLeast(0)
    val toCheck = reviews.count { it.state == "submitted" }
    val inProgress = reviews.count { it.state in IN_PROGRESS_STATES }
    return ReviewCounts(done, toCheck, inProgress, (bought - done - toCheck - inProgress).coerceAtLeast(0))
}

/** Filled first, then closed, then off Circle while testers can't install it. */
fun Request.cardState(): RequestState =
    when {
        bought > 0 && done >= bought -> RequestState.DONE
        closed -> RequestState.CLOSED
        unlisted -> RequestState.OFF_CIRCLE
        else -> RequestState.ON_CIRCLE
    }

val RequestState.finished: Boolean get() = this == RequestState.DONE || this == RequestState.CLOSED

/** The card's title: how many reviews are in. */
fun requestTitle(
    state: RequestState,
    counts: ReviewCounts,
): String {
    val n = counts.total
    return when {
        state == RequestState.DONE -> trn(R.plurals.apps_request_all_in, n)
        counts.inCount == 0 -> tr(R.string.apps_request_none_in)
        else -> trn(R.plurals.apps_request_some_in, n, counts.inCount, n)
    }
}

/** One face per review, in a fixed order: done, to check, under way, open. */
fun ReviewCounts.faces(): List<ReviewFace> =
    List(done) { ReviewFace.DONE } +
        List(toCheck) { ReviewFace.TO_CHECK } +
        List(inProgress) { ReviewFace.IN_PROGRESS } +
        List(open) { ReviewFace.OPEN }

/** Most faces a card draws one by one; above it the card shows [summary] instead. */
const val MAX_REVIEW_FACES = 10

val ReviewCounts.summarised: Boolean get() = total > MAX_REVIEW_FACES

/** One stack of the summary: a face kind, how many, and the word under the count. */
data class FaceGroup(
    val face: ReviewFace,
    val count: Int,
    val word: String,
)

/** The summary's stacks, in the faces' order, leaving out the kinds with none. */
fun ReviewCounts.summary(): List<FaceGroup> =
    listOf(
        ReviewFace.DONE to done,
        ReviewFace.TO_CHECK to toCheck,
        ReviewFace.IN_PROGRESS to inProgress,
        ReviewFace.OPEN to open,
    ).filter { it.second > 0 }
        .map { (face, count) -> FaceGroup(face, count, tr(face.wordRes)) }

/** The faces in words, for a screen reader: "2 done, 1 to check, 2 open". */
fun ReviewCounts.spoken(): String =
    summary()
        .map { trn(it.face.spokenRes, it.count) }
        .reduceOrNull { said, next -> tr(R.string.common_list_sep, said, next) }
        ?: tr(R.string.apps_faces_none)

/** How a row of faces fills a width: faces per row, each face's outer size, and the gap between them. */
data class FaceFit(
    val perRow: Int,
    val face: Float,
    val gap: Float,
)

/**
 * As many faces of at least [minFace] as fit with [minGap] between them; the faces then grow to
 * fill the row, up to [maxFace], and what is left goes to the gaps. A face's size is its outer
 * edge, ring included, so two neighbours always keep the whole gap between them.
 */
fun fitFaces(
    width: Float,
    minFace: Float,
    maxFace: Float,
    minGap: Float,
): FaceFit {
    val perRow = maxOf(1, ((width + minGap) / (minFace + minGap)).toInt())
    if (perRow == 1) return FaceFit(1, minOf(maxFace, width), 0f)
    val face = minOf(maxFace, (width - minGap * (perRow - 1)) / perRow)
    return FaceFit(perRow, face, (width - perRow * face) / (perRow - 1))
}

/** How far a face's mark reaches past its bottom right: an eighth of the face, kept 2dp clear of the next face. */
fun markOverhang(
    face: Float,
    gap: Float,
): Float = minOf(face * 0.125f, (gap - 2f).coerceAtLeast(0f))

/** The request shown in full (the open one, else the newest), and every other one, newest first. */
fun List<Request>.splitForPage(): Pair<Request?, List<Request>> {
    val newest = sortedByDescending { it.createdAt ?: Long.MIN_VALUE }
    val lead = newest.firstOrNull { !it.cardState().finished } ?: newest.firstOrNull()
    return lead to newest.filter { it !== lead }
}

/** What a request's card says under its faces. */
enum class RequestFoot { OFF_CIRCLE, TO_CHECK, ASK_AGAIN, TIX_BACK, ON_IT, NONE }

/** The first that applies wins; [newestFinished] is the newest request once it is over and none is open. */
fun requestFoot(
    request: Request,
    compact: Boolean,
    newestFinished: Boolean,
): RequestFoot {
    val state = request.cardState()
    return when {
        state == RequestState.OFF_CIRCLE -> RequestFoot.OFF_CIRCLE
        request.reviewCounts().toCheck > 0 -> RequestFoot.TO_CHECK
        newestFinished && state.finished -> RequestFoot.ASK_AGAIN
        state == RequestState.CLOSED && (request.refunded ?: 0) > 0 -> RequestFoot.TIX_BACK
        state == RequestState.ON_CIRCLE && !compact -> RequestFoot.ON_IT
        else -> RequestFoot.NONE
    }
}

/** The tag after a block's heading: when it is for. */
val CREW_WHEN: String get() = tr(R.string.apps_crew_when)
val FEEDBACK_WHEN: String get() = tr(R.string.apps_feedback_when)

/** What an empty start tile says it is for, so nobody has to guess which one to pick. */
val CREW_START_LINE: String get() = tr(R.string.apps_crew_start_line)
val FEEDBACK_START_LINE: String get() = tr(R.string.apps_feedback_start_line)

/** The problems an app has, in the order a tile lists them. */
fun AppEntry.problems(): List<AppProblem> =
    listOfNotNull(
        AppProblem.UNLISTED.takeIf { feedback?.unlisted == true },
        AppProblem.NOT_VERIFIED.takeIf { !live && !verified },
        AppProblem.SENT_BACK.takeIf { crew?.state == "rejected" },
        AppProblem.TAKEN_OUT.takeIf { crew?.state == "removed" },
    )

/** The crew's name, or null when there is none to say. */
private fun AppEntry.namedCrew(): String? = crew?.crewName?.ifBlank { null }?.let(::crewShown)

/** The short line a problem opens with, in the callout and as the mark's spoken label. */
fun AppProblem.title(app: AppEntry): String =
    when (this) {
        AppProblem.UNLISTED -> tr(R.string.apps_problem_unlisted_title)
        AppProblem.NOT_VERIFIED -> tr(R.string.apps_problem_unverified_title)
        AppProblem.SENT_BACK ->
            app.namedCrew()?.let { tr(R.string.apps_problem_sent_back_title, it) }
                ?: tr(R.string.apps_problem_sent_back_title_noname)
        AppProblem.TAKEN_OUT ->
            app.namedCrew()?.let { tr(R.string.apps_problem_taken_out_title, it) }
                ?: tr(R.string.apps_problem_taken_out_title_noname)
    }

/** One plain sentence for a problem, said under its title in the callout. */
fun AppProblem.sentence(): String =
    when (this) {
        AppProblem.UNLISTED -> tr(R.string.apps_problem_unlisted_body)
        AppProblem.NOT_VERIFIED -> tr(R.string.apps_problem_unverified_body)
        AppProblem.SENT_BACK -> tr(R.string.apps_problem_sent_back_body)
        AppProblem.TAKEN_OUT -> tr(R.string.apps_problem_taken_out_body)
    }

/**
 * What an app is doing, in one line. The first that applies wins; problems are never here, they
 * have their own mark. The crew's length comes from the server, never from a number written here.
 * [toMove] is an app its owner has to give our new testers group, which comes before all of it.
 */
fun AppEntry.statusLine(toMove: Boolean = false): AppStatusLine {
    val crew = crew
    val feedback = feedback
    val state = crew?.state
    val name = crewShown(crew?.crewName.orEmpty())
    return when {
        toMove -> AppStatusLine(tr(R.string.apps_status_move), tone = StatusTone.WARN, mark = StatusMark.WARN)
        toCheck > 0 ->
            AppStatusLine(trn(R.plurals.apps_status_to_check, toCheck, cappedCount(toCheck)), tone = StatusTone.ACCENT)
        crew != null && state == "testing" && crew.day <= crew.runDays ->
            aroundCrew(R.string.apps_status_day, name, crew.day, crew.runDays)
        crew != null && state == "testing" -> AppStatusLine(tr(R.string.apps_status_all_days, crew.runDays))
        state == "starting" -> aroundCrew(R.string.apps_status_starts_tonight, name)
        state == "checking" -> aroundCrew(R.string.apps_status_being_checked, name)
        state == "waiting" -> aroundCrew(R.string.apps_status_waiting_in, name)
        feedback?.state == "collecting" ->
            AppStatusLine(
                if (feedback.done > 0) {
                    trn(R.plurals.apps_status_reviews_in, feedback.bought, feedback.done, feedback.bought)
                } else {
                    tr(R.string.apps_status_collecting)
                },
            )
        state == "finished" -> AppStatusLine(crewTestsDone(crewsDone), tone = StatusTone.QUIET, mark = StatusMark.DONE)
        feedback?.state == "done" ->
            AppStatusLine(
                trn(R.plurals.apps_status_all_reviews_in, feedback.bought),
                tone = StatusTone.QUIET,
                mark = StatusMark.DONE,
            )
        feedback?.state == "closed" -> AppStatusLine(tr(R.string.apps_status_feedback_closed), tone = StatusTone.FAINT)
        live && !verified -> AppStatusLine(tr(R.string.apps_waiting_play), tone = StatusTone.QUIET, mark = StatusMark.WAITING)
        state == "rejected" || state == "removed" -> AppStatusLine(tr(R.string.apps_status_not_in_crew), tone = StatusTone.QUIET)
        live -> AppStatusLine(tr(R.string.apps_status_ready_feedback), tone = StatusTone.QUIET)
        // A closed app Play has not shown to the group yet is not ready for anything; its mark says why.
        !verified -> AppStatusLine(tr(R.string.apps_status_add_group), tone = StatusTone.QUIET)
        else -> AppStatusLine(tr(R.string.apps_status_ready_crew), tone = StatusTone.QUIET)
    }
}

/** "Crew test done", or how many once there is more than one. */
private fun crewTestsDone(done: Int): String = trn(R.plurals.apps_crew_tests_done, maxOf(1, done))

/** How the app is known to be real, in the chip under its name. */
fun verifiedChip(app: AppEntry): String =
    when (app.verifiedBy) {
        "play" -> tr(R.string.apps_verified_play)
        "crew" -> tr(R.string.apps_verified_crew)
        "review" -> tr(R.string.apps_verified_review)
        else -> tr(R.string.apps_not_verified)
    }

/** Where the app is with crews, short enough for one line of its row. */
fun crewStatus(app: AppEntry): String {
    val crew = app.crew
    return when {
        crew == null && app.live -> tr(R.string.apps_crew_live_apps)
        crew == null -> tr(R.string.apps_crew_not_yet)
        crew.state == "waiting" -> tr(R.string.apps_crew_filling, crewShown(crew.crewName))
        crew.state == "checking" -> tr(R.string.apps_crew_checking, crewShown(crew.crewName))
        crew.state == "starting" -> tr(R.string.apps_crew_starts, crewShown(crew.crewName))
        crew.state == "testing" && crew.day > crew.runDays -> tr(R.string.apps_crew_nights_done, crewShown(crew.crewName))
        crew.state == "testing" -> tr(R.string.apps_status_day, crew.day, crew.runDays, crewShown(crew.crewName))
        crew.state == "finished" -> crewTestsDone(app.crewsDone)
        crew.state == "rejected" -> tr(R.string.apps_crew_sent_back, crewShown(crew.crewName))
        crew.state == "removed" -> tr(R.string.apps_crew_left, crewShown(crew.crewName))
        else -> crewShown(crew.crewName)
    }
}
