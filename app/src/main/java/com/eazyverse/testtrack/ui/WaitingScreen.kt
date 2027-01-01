package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.Waiting
import com.eazyverse.testtrack.domain.closeTo
import com.eazyverse.testtrack.domain.grouped
import com.eazyverse.testtrack.domain.pays
import com.eazyverse.testtrack.domain.shownAppName
import com.eazyverse.testtrack.domain.timeLeft
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/**
 * Everything waiting on a decision from this account: the reviews of its apps, to accept or refuse.
 */
@Composable
fun WaitingBody(
    reviews: List<Waiting>,
    loading: Boolean = false,
    offline: Boolean = false,
    signedOut: Boolean = false,
    onOpenReview: (Waiting) -> Unit = {},
    onSignIn: () -> Unit = {},
    onRetry: () -> Unit = {},
    onAsk: () -> Unit = {},
    askBusy: Boolean = false,
) {
    // Asked before the network is blamed. This branch used to be the offline one and it was
    // titled "Sign in to see what is waiting", so a dropped connection told the reader they were
    // the problem, and a reader without an account was never told anything at all.
    if (signedOut) {
        RobotState(
            Prop.Lock,
            tr(R.string.chat_waiting_signin_title),
            tr(R.string.chat_waiting_signin_line),
            action = tr(R.string.chat_waiting_signin),
            onAction = onSignIn,
        )
        return
    }
    if (offline && reviews.isEmpty()) {
        RobotOffline(tr(R.string.chat_waiting_failed), onRetry)
        return
    }
    if (DebugLooks.holdLoading || (loading && reviews.isEmpty())) {
        TicketLoadingList()
        return
    }
    if (reviews.isEmpty()) {
        RobotState(
            Prop.IceCream,
            tr(R.string.chat_waiting_empty_title),
            tr(R.string.chat_waiting_empty_line),
            action = tr(R.string.chat_waiting_ask_feedback),
            onAction = onAsk,
            actionBusy = askBusy,
        )
        return
    }

    // A list like Mine: one ticket each, and the deciding is done on the ticket's own page, where the
    // screenshot can be seen at full size. Cards with the screenshot and both buttons inline took
    // most of a screen each.
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = HeadedListTop, bottom = Gutter + dockRoom()),
    ) {
        val now = System.currentTimeMillis()
        item(key = "h-reviews") { CrewHeading(tr(R.string.chat_waiting_heading), "${reviews.size}", top = 0.dp) }
        items(reviews, key = { "review-${it.id}" }) { review ->
            val until = review.decideBy
            val who = review.reviewerName.ifBlank { tr(R.string.chat_waiting_reviewer) }
            val left = until?.let { timeLeft(it, now, R.string.common_time_left) }
            CheckCard(
                Modifier.animateItem(),
                review.shownAppName,
                waitingNote(who, review.isLive, left),
                onClick = { onOpenReview(review) },
                packageName = review.packageName,
                icon = review.icon,
                // Time left rides in the note, amber in the last twelve hours.
                noteIcon = if (until != null) Lucide.Clock else null,
                noteTone = if (until != null && closeTo(until, now)) Tt.colors.warn else Tt.colors.text3,
            ) {
                if (review.pays > 0) {
                    TicketStubFigure(grouped(review.pays), trn(R.plurals.common_tix, review.pays))
                } else {
                    TicketStubIcon(Lucide.Clock, tr(R.string.chat_waiting_for_you))
                }
            }
        }
    }
}

/** Who reviewed and what kind of app, then the time left to decide when there is a deadline. */
private fun waitingNote(
    who: String,
    live: Boolean,
    left: String?,
): String =
    if (left == null) {
        tr(if (live) R.string.chat_waiting_note_live else R.string.chat_waiting_note_test, who)
    } else {
        tr(if (live) R.string.chat_waiting_note_live_time else R.string.chat_waiting_note_test_time, who, left)
    }

/** One thing waiting on this account, as a ticket with the stub's figure chosen by the caller. */
@Composable
private fun CheckCard(
    modifier: Modifier,
    appName: String,
    note: String,
    onClick: () -> Unit,
    packageName: String,
    icon: String,
    noteIcon: ImageVector? = null,
    noteTone: Color = Tt.colors.text3,
    stub: @Composable () -> Unit,
) {
    // The caller's modifier fades the card in and out and glides it to its new place.
    Box(modifier) {
        Box(Modifier.padding(horizontal = Gutter, vertical = 4.dp)) {
            TicketCard(
                leading = { AppMark(packageName, appName, icon, size = rowIconSize()) },
                title = appName,
                note = note,
                noteIcon = noteIcon,
                noteTone = noteTone,
                onClick = onClick,
                stub = stub,
            )
        }
    }
}
