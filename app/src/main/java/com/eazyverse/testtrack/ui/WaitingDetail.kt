package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.Waiting
import com.eazyverse.testtrack.domain.firstName
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.viewmodel.RequestNoteViewModel
import com.eazyverse.testtrack.viewmodel.acceptLater
import com.eazyverse.testtrack.viewmodel.approve
import com.eazyverse.testtrack.viewmodel.askAgain
import com.eazyverse.testtrack.viewmodel.reject

/*
 * The page a To check row opens: a review of your app to accept or refuse. It is where the
 * screenshot is seen at full size, which is the evidence the decision rests on.
 */

/**
 * A review on its own page, from the Circle tab's view model.
 *
 * A review that leaves the waiting list, decided here, answered on another phone or accepted by
 * the clock, gives way to the next one, the same app's first and then the other apps', so all of
 * them are checked in one go (see [CheckWalk]). With none left the page closes. It also closes if
 * what it was opened for is not there at all.
 */
@Composable
fun CheckScreen(
    feed: FeedViewModel,
    id: String,
    onClose: () -> Unit,
    /** Open another of these pages, by id: a request's review that is waiting on its owner. */
    onOpen: (String) -> Unit = {},
    notes: RequestNoteViewModel = viewModel(),
) {
    val context = LocalContext.current
    // The page closes once. Accepting the last review closes it from the decision, and the reload
    // that then drops that review would close it again while it is still leaving, popping Home too.
    var closed by remember { mutableStateOf(false) }
    val closeOnce = {
        if (!closed) {
            closed = true
            onClose()
        }
    }
    // The run through the waiting reviews, from the one opened.
    var walk by rememberSaveable(id, stateSaver = CheckWalkSaver) { mutableStateOf(CheckWalk(id)) }
    val rows = feed.waiting.map { it.checkRow() }
    // Worked out while composing, so no frame is drawn between a review going and the next one.
    val step = walk.follow(rows, feed.decidedHere, feed.waitingAnswered)
    SideEffect { walk = step }
    val current = step.current
    // The last review drawn and its figure: what stays up while the page leaves after the last one.
    var last by remember { mutableStateOf<Pair<Waiting, String?>?>(null) }
    val shown = if (step.finished) last else feed.waiting.firstOrNull { it.id == current }?.let { it to step.pager(rows) }
    SideEffect { last = shown }
    val review = shown?.first
    val request = feed.requests.firstOrNull { it.id == current }
    // A review of one of your requests already decided, opened from that request: refused and
    // not decided yet, or accepted. Drawn on the same page, with nothing left to answer.
    val settled =
        if (!step.finished && review == null && request == null) {
            feed.requests.firstNotNullOfOrNull { r -> r.reviews.firstOrNull { it.id == current }?.let { settledCheck(r, it) } }
        } else {
            null
        }
    var refusing by remember(current) { mutableStateOf(false) }
    var askingAgain by remember(current) { mutableStateOf(false) }
    var acceptingLater by remember(current) { mutableStateOf(false) }
    val missing = !step.finished && review == null && request == null && settled == null
    // Only a load started from here on can say it is gone: one that finished before the page
    // opened knew nothing of a request just posted or a review just sent.
    val opened = remember { feed.loadsStarted }
    // Arrived from My apps, perhaps before Circle has ever loaded: fetch, rather than find nothing.
    LaunchedEffect(Unit) { if (missing) feed.load(context) }
    LaunchedEffect(step.finished) { if (step.finished) closeOnce() }
    // A review arriving, or a refusal being answered or decided, shows on this page as it happens.
    WhileShown(onShow = { feed.startPageLive(context) }, onHide = feed::stopPageLive)
    LaunchedEffect(missing, feed.loadsFinished) {
        if (missing && feed.loadsFinished > opened && !feed.offline) closeOnce()
    }
    Column(Modifier.fillMaxSize()) {
        when {
            review != null ->
                // Keyed, so the next review starts at the top with nothing of this one's left over.
                key(review.id) {
                    ReviewCheck(
                        review,
                        busy = feed.busy || step.finished,
                        proof = { ref -> ProofImage(ref, whole = true) },
                        onBack = closeOnce,
                        onApprove = { feed.approve(context, review) },
                        onReject = { refusing = true },
                        onAskAgain = { askingAgain = true },
                        pager = shown?.second,
                    )
                }
            // Recreated while leaving: there is nothing left to draw.
            step.finished -> Unit
            settled != null ->
                ReviewCheck(
                    settled.first,
                    busy = feed.busy,
                    proof = { ref -> ProofImage(ref, whole = true) },
                    onBack = closeOnce,
                    settled = settled.second,
                    onAcceptLater = { acceptingLater = true },
                )
            request != null ->
                RequestCheck(
                    request,
                    busy = feed.busy,
                    proof = { ref -> ProofImage(ref, whole = true) },
                    onBack = closeOnce,
                    onClose = { feed.closeRequest(context, request.id) },
                    onFixed = { feed.fixRequest(context, request.id, request.unlisted) },
                    onOpenWaiting = onOpen,
                    onEditNote = { notes.open(request) },
                    onAcceptLater = { reviewId ->
                        val name = request.reviews.firstOrNull { it.id == reviewId }?.let { settledCheck(request, it)?.first?.firstName }
                        feed.acceptLater(context, reviewId, name ?: tr(R.string.circle_the_reviewer))
                    },
                )
            feed.offline -> {
                PageBar("", closeOnce)
                RobotOffline(tr(R.string.chat_waiting_load_failed), onRetry = { feed.load(context) })
            }
            else -> CheckSkeleton(closeOnce)
        }
    }
    RequestNoteHost(notes, feed)
    if (askingAgain && review != null && !step.finished) {
        Ask(
            title = tr(R.string.chat_waiting_ask_again_title),
            body =
                tr(
                    R.string.chat_waiting_ask_again_body,
                    trn(R.plurals.chat_waiting_hours, FeedRules.RECHECK_HOURS),
                    trn(R.plurals.common_tix, FeedRules.RECHECK_FEE),
                ),
            confirm = tr(R.string.chat_waiting_ask),
            onConfirm = {
                askingAgain = false
                feed.askAgain(context, review)
            },
            onDismiss = { askingAgain = false },
        )
    }
    val later = settled?.first
    if (acceptingLater && later != null) {
        Ask(
            title = tr(R.string.chat_waiting_accept_title),
            body = acceptAfterAll(later.reward),
            confirm = tr(R.string.chat_waiting_accept),
            onConfirm = {
                acceptingLater = false
                feed.acceptLater(context, later.id, later.firstName)
            },
            onDismiss = { acceptingLater = false },
        )
    }
    if (refusing && review != null && !step.finished) {
        FeedRefuseSheet(
            needsChars = review.needsChars,
            onRefuse = { reason, picture -> feed.reject(context, review, reason, picture) },
            onDismiss = { refusing = false },
        )
    }
}
