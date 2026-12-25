package com.eazyverse.testtrack.ui

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.Waiting
import com.eazyverse.testtrack.domain.tr

/*
 * The run through the reviews waiting on you, from the one the Check page was opened on: which
 * comes next and the "x of y" at the top. Plain values, so it can be tested without the page.
 */

/** A waiting review as the run needs it: which one, and of which app. */
internal data class CheckRow(
    val id: String,
    val packageName: String = "",
    val appName: String = "",
) {
    /** Reviews of the same app, by its package, or its name from an older server that sent none. */
    fun sameApp(other: CheckRow): Boolean =
        if (packageName.isNotBlank() && other.packageName.isNotBlank()) packageName == other.packageName else appName == other.appName
}

internal fun Waiting.checkRow() = CheckRow(id, packageName, appName)

/** Where a Check page is in the run. */
internal data class CheckWalk(
    /** The review on the page. */
    val current: String,
    /** How many answered on this page it has gone past. */
    val done: Int = 0,
    /** [current] as the list last had it; null while it has not been on the list. */
    val row: CheckRow? = null,
    /** The reviews that were below the one the page was opened on. The run takes these before the ones above. */
    val below: Set<String> = emptySet(),
    /** [current] is gone and nothing is left, so the page closes. */
    val finished: Boolean = false,
) {
    /**
     * The run after the list became [rows]. A review that has left it, answered here (in [decided])
     * or elsewhere, gives way to the next. Nothing moves for a page that was never on the list (a
     * request, or a review already settled), or while the server has not [answered] for the list
     * and the review was not answered here.
     */
    fun follow(
        rows: List<CheckRow>,
        decided: Set<String>,
        answered: Boolean,
    ): CheckWalk {
        if (finished) return this
        val at = rows.indexOfFirst { it.id == current }
        if (at >= 0) {
            val under = if (row == null) rows.drop(at + 1).map { it.id }.toSet() else below
            return copy(row = rows[at], below = under)
        }
        val gone = row ?: return this
        val here = current in decided
        if (!(here || answered)) return this
        val counted = if (here) done + 1 else done
        val next = nextCheck(gone, rows, below) ?: return copy(done = counted, finished = true)
        return CheckWalk(next.id, counted, next, below)
    }

    /** "2 of 5" over every waiting review: how far this page has got, of those and the ones left. */
    fun pager(rows: List<CheckRow>): String? {
        if (rows.none { it.id == current }) return null
        val total = done + rows.size
        return if (total > 1) tr(R.string.circle_check_pager, done + 1, total) else null
    }
}

/**
 * The review to go on to after [current], among [rows]: one of the same app first, then the other
 * apps' in the list's order. The order starts under the review the page was opened on ([below]) and
 * comes round to the top, so those above it, new ones with them, are not missed.
 */
internal fun nextCheck(
    current: CheckRow,
    rows: List<CheckRow>,
    below: Set<String>,
): CheckRow? {
    val (under, over) = rows.filter { it.id != current.id }.partition { it.id in below }
    val round = under + over
    return round.firstOrNull { it.sameApp(current) } ?: round.firstOrNull()
}

/** The run kept through a rotation or the process being closed, as plain strings. */
internal val CheckWalkSaver: Saver<CheckWalk, Any> =
    listSaver(
        save = { walk ->
            val row = walk.row
            listOf(walk.current, walk.done.toString(), walk.finished.toString(), (row != null).toString()) +
                listOf(row?.packageName.orEmpty(), row?.appName.orEmpty()) + walk.below
        },
        restore = { saved ->
            CheckWalk(
                current = saved[0],
                done = saved[1].toInt(),
                finished = saved[2].toBoolean(),
                row = if (saved[3].toBoolean()) CheckRow(saved[0], saved[4], saved[5]) else null,
                below = saved.drop(6).toSet(),
            )
        },
    )
