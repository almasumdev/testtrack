package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.net.FIRST_GROUP

/*
 * Moving people to TestTrack's own testers group: who is asked, for what, and when the dialog opens.
 * Plain functions; the view model brings the facts and keeps the memory on the phone.
 */

/** Whether the target group is still to become the current one, or already is. */
enum class MoveMoment { BEFORE, AFTER }

/** The two things asked for. */
enum class MoveStep { JOIN, APPS }

/** What is known about this account and the target group. Only the server's own no makes it [OUT]. */
enum class JoinFact { IN, OUT, UNKNOWN }

/** What an app open does. */
enum class MoveOpening { NOTHING, ASK, FINISHED }

/** Away this long, coming back counts as opening the app again. */
const val MOVE_AWAY_MS = 30 * 60_000L

/**
 * The group people are moved to: the current one when it is not the first, else before the switch a
 * listed group newer than it. Null when there is nothing to ask. [listed] holds no retired group.
 */
fun moveTarget(
    current: String,
    listed: List<String>,
): String? =
    if (current != FIRST_GROUP) {
        current
    } else {
        listed.filter { groupNumber(it) > groupNumber(current) }.maxByOrNull(::groupNumber)
    }

/** Those of [listed] that came before [target]: being on one is what makes somebody a mover. */
fun olderGroups(
    target: String,
    listed: List<String>,
): List<String> = listed.filter { groupNumber(it) < groupNumber(target) }

private fun groupNumber(key: String): Int = key.removePrefix("g").toIntOrNull() ?: 0

fun moveMoment(
    target: String,
    current: String,
): MoveMoment = if (target == current) MoveMoment.AFTER else MoveMoment.BEFORE

/**
 * Whether the app coming forward is an open of its own. [leftAt] is when it last went away, null
 * when it never did; [begun] once it has been in front. A clock that went backwards is a new start.
 */
fun isNewOpen(
    leftAt: Long?,
    now: Long,
    begun: Boolean,
): Boolean = if (leftAt == null) !begun else now - leftAt !in 0 until MOVE_AWAY_MS

/** A verified closed app on a group that is not the current one. The move card's rule. */
fun needsMove(
    verified: Boolean,
    live: Boolean,
    behind: Boolean,
): Boolean = verified && !live && behind

/** What the app step needs to know about one app. [crew] is its crew's state, null without one. */
data class MoveAppFacts(
    val id: String,
    val verified: Boolean,
    val live: Boolean,
    val behind: Boolean,
    val crew: String? = null,
) {
    /** Still to be moved by its owner. An app of a crew that is starting or testing is left alone. */
    val toMove: Boolean get() = needsMove(verified, live, behind) && crew != "starting" && crew != "testing"
}

/**
 * The app step's list, in the order of [apps]: those still to move (false), and those of [listed]
 * that have moved since (true). One of [listed] that is only held back by its crew is left out.
 */
fun moveList(
    apps: List<MoveAppFacts>,
    listed: Set<String>,
): List<Pair<String, Boolean>> =
    apps.mapNotNull {
        when {
            it.toMove -> it.id to false
            it.id in listed && !needsMove(it.verified, it.live, it.behind) -> it.id to true
            else -> null
        }
    }

/** What the phone remembers for one account and one target group. */
data class MoveMemory(
    /** The dialog was shown, and not stopped since. */
    val seen: Boolean = false,
    val finishedShown: Boolean = false,
    val stopped: Set<MoveStep> = emptySet(),
    /** When the last stop was made. */
    val stoppedAt: MoveMoment? = null,
    /** Every app the dialog has listed, for the finished face. */
    val apps: Set<String> = emptySet(),
) {
    fun shown(listed: Collection<String>): MoveMemory = copy(seen = true, apps = apps + listed)

    fun stop(
        steps: Set<MoveStep>,
        moment: MoveMoment,
    ): MoveMemory = copy(seen = false, stopped = stopped + steps, stoppedAt = moment)

    fun finish(): MoveMemory = copy(finishedShown = true)

    /** "Don't show again" covers [step]. A stop made before the switch only ever covers joining. */
    fun silences(step: MoveStep): Boolean = step in stopped && (step == MoveStep.JOIN || stoppedAt == MoveMoment.AFTER)
}

/** The steps not done. There is no app step before the switch. */
fun undoneSteps(
    moment: MoveMoment,
    join: JoinFact,
    appsToMove: Boolean,
): Set<MoveStep> =
    buildSet {
        if (join == JoinFact.OUT) add(MoveStep.JOIN)
        if (moment == MoveMoment.AFTER && appsToMove) add(MoveStep.APPS)
    }

/**
 * What this open shows. Nothing while the server has not answered about the group: a failed or
 * unknown read never counts as undone. Apps that could not be read do not hide a needed join, but
 * they are never asked about, and nothing is called finished without them.
 */
fun moveOpening(
    moment: MoveMoment,
    join: JoinFact,
    appsKnown: Boolean,
    appsToMove: Boolean,
    memory: MoveMemory,
): MoveOpening {
    if (join == JoinFact.UNKNOWN) return MoveOpening.NOTHING
    // Before the switch there is no app step to know about.
    val known = appsKnown || moment == MoveMoment.BEFORE
    val undone = undoneSteps(moment, join, appsToMove && known)
    return when {
        undone.isEmpty() -> if (known && memory.seen && !memory.finishedShown) MoveOpening.FINISHED else MoveOpening.NOTHING
        undone.all(memory::silences) -> MoveOpening.NOTHING
        else -> MoveOpening.ASK
    }
}
