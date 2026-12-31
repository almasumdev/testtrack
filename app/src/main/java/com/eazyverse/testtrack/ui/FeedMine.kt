package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.ANSWER_TIME_UNKNOWN
import com.eazyverse.testtrack.domain.AfterRefusal
import com.eazyverse.testtrack.domain.FIRST_GROUP
import com.eazyverse.testtrack.domain.SlotHold
import com.eazyverse.testtrack.domain.afterRefusalOf
import com.eazyverse.testtrack.domain.slotHoldOf
import com.eazyverse.testtrack.domain.tr
import java.time.Instant

/*
 * Circle's "Mine" tab: every review this account has taken on, in three groups.
 *
 * A review leaves the Feedback list the moment it is sent, so it has to be findable somewhere:
 * here, under "Waiting for the developer", and later under "History" once it is decided.
 */

/** One of my reviews, as the list draws it. Plain values, so the tab can be opened in a test. */
data class MyReview(
    val id: String,
    val postId: String,
    val appName: String,
    val state: String,
    val reward: Int,
    val reason: String,
    val packageName: String = "",
    val isLive: Boolean = false,
    /** The app's icon as its owner's My apps has it; empty where it has none, or from an older server. */
    val icon: String = "",
    /** Days the app was used on for it, and whether its time in the app is done. */
    val daysUsed: Int = 0,
    val usedEnough: Boolean = false,
    /** A live review waiting on its second day: when it opens, as the server says. */
    val opensAt: String? = null,
    /** Sent in TestTrack because Play showed no review box: pays half. */
    val noBox: Boolean = false,
    /** Checking: by when the new screenshot is due. */
    val checkBy: String? = null,
    /** When the review was decided, and when it was sent, as the server says. */
    val decidedAt: String? = null,
    val submittedAt: String? = null,
    /**
     * Timing 2 (1 from an older server): whether each visit is done, from when the second counts and
     * the earliest the review opens, as the server says.
     */
    val timing: Int = 1,
    val firstVisitDone: Boolean = false,
    val secondVisitDone: Boolean = false,
    val useAgainFrom: String? = null,
    val reviewFrom: String? = null,
    /** Claimed but paused: the tester said it won't install and the developer has not fixed it. */
    val held: Boolean = false,
    /** A claimed one's hold on its slot, in the server's words (see [SlotHold]). */
    val holdState: String? = null,
    val installBy: String? = null,
    val canRestart: String? = null,
    val restartAt: String? = null,
    /** It ended because its request closed, by its owner or by the team, not by the reviewer. */
    val requestClosed: Boolean = false,
    /** Refused: whether the reviewer has answered, and until when they can (see [afterRefusalOf]). */
    val answered: Boolean = false,
    val answerUntil: String? = ANSWER_TIME_UNKNOWN,
    /** The testers group it takes to install it. */
    val testerGroup: String = FIRST_GROUP,
) {
    /** Whose turn it is on a refused one. */
    fun afterRefusal(now: Instant = Instant.now()): AfterRefusal = afterRefusalOf(state, answered, answerUntil, now)

    fun slotHold(now: Instant = Instant.now()): SlotHold =
        if (state != "claimed" || held) {
            SlotHold.None
        } else {
            slotHoldOf(holdState, installBy, canRestart, restartAt, onPhone = false, now = now)
        }

    /** Still the reader's own next step. A held one waits on the developer, so it adds nothing to a badge. */
    val owesAction: Boolean get() = state in InProgressStates && !held
}

/** The app's name as a screen says it, for one whose name is not known. */
val MyReview.shownAppName: String get() = appName.ifBlank { tr(R.string.circle_your_app) }

/**
 * States a review is still being worked on in. Tapping any row opens its review page. Checking is
 * one: the developer can't find it on Play and the reviewer owes a new screenshot.
 */
val InProgressStates = setOf("claimed", "installed", "used", "checking")

/** Sent, and with the developer, or refused and not decided yet. */
val PendingStates = setOf("submitted", "disputed")

/** Decided, one way or the other. */
val HistoryStates = setOf("approved", "rejected", "abandoned", "expired")

@Composable
fun MineBody(
    reviews: List<MyReview>,
    loading: Boolean,
    signedOut: Boolean,
    onSignIn: () -> Unit,
    onOpen: (MyReview) -> Unit,
    offline: Boolean = false,
    onRetry: () -> Unit = {},
    onFind: () -> Unit = {},
) {
    if (signedOut) {
        RobotState(
            Prop.Lock,
            tr(R.string.circle_mine_signed_out_title),
            tr(R.string.circle_mine_signed_out_body),
            action = tr(R.string.circle_sign_in),
            onAction = onSignIn,
        )
        return
    }
    if (offline && reviews.isEmpty()) {
        RobotOffline(tr(R.string.circle_mine_offline), onRetry)
        return
    }
    val going = reviews.filter { it.state in InProgressStates }
    val pending = reviews.filter { it.state in PendingStates }
    val history = reviews.filter { it.state in HistoryStates }
    if (!loading && going.isEmpty() && pending.isEmpty() && history.isEmpty()) {
        RobotState(
            Prop.Notes,
            tr(R.string.circle_mine_empty_title),
            tr(R.string.circle_mine_empty_body),
            action = tr(R.string.circle_mine_find),
            onAction = onFind,
        )
        return
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = HeadedListTop, bottom = Gutter + dockRoom()),
    ) {
        // The first heading sits where the other tabs' first card does; the gap above a heading
        // is for separating it from the section before, and the first has none.
        val first = listOf(going, pending, history).firstOrNull { it.isNotEmpty() }
        section("going", tr(R.string.circle_mine_in_progress), going, onOpen, first === going, counted = true)
        // Every row opens its review: one in progress at its step, a sent one at its outcome.
        section("pending", tr(R.string.circle_mine_waiting), pending, onOpen, first === pending)
        section("history", tr(R.string.circle_mine_history), history, onOpen, first === history)
    }
}

/** One section: its heading, then each review as a ticket of its own. */
private fun androidx.compose.foundation.lazy.LazyListScope.section(
    /** Names the heading in the list, whatever it says. */
    id: String,
    title: String,
    rows: List<MyReview>,
    onOpen: (MyReview) -> Unit,
    first: Boolean,
    /** Only what the reader still has to do carries a count, the same number the tab and the bar badge add up. */
    counted: Boolean = false,
) {
    if (rows.isEmpty()) return
    val count = if (counted) "${rows.count { it.owesAction }}" else null
    item(key = "h-$id") { CrewHeading(title, count, top = if (first) 0.dp else 20.dp) }
    items(rows, key = { it.id }) { review ->
        // Fades in, fades out and glides to its new place when the list changes.
        Box(Modifier.animateItem()) {
            Box(Modifier.padding(horizontal = Gutter, vertical = 4.dp)) { MineCard(review, onOpen) }
        }
    }
}
