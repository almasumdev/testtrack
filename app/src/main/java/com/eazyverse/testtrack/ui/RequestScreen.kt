package com.eazyverse.testtrack.ui

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Text
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.ChatThread
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.RequestReview
import com.eazyverse.testtrack.domain.requestReviewStatus
import com.eazyverse.testtrack.domain.shownPhrase
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.Text
import com.eazyverse.testtrack.ui.theme.Tt
import java.time.Instant

/*
 * One of your own requests for feedback, after the asking.
 *
 * Everything it has had, and how each ended: what was sent, what you decided, how a refusal came
 * out. Before this a review left the owner's sight the moment it was accepted, and a refusal was
 * never heard of again. Closing it is here too, and gives back what was held for the slots nobody
 * took.
 */

/**
 * The page for one request. [onOpenWaiting] opens a review on its own page: one waiting on the
 * owner, one refused and not decided yet, or one accepted.
 */
@Composable
fun RequestCheck(
    request: Request,
    busy: Boolean = false,
    proof: @Composable (String) -> Unit = {},
    onBack: () -> Unit = {},
    onClose: () -> Unit = {},
    onOpenWaiting: (String) -> Unit = {},
    /** The developer says it is fixed, after the page confirmed it: clears the reports and unpauses it. */
    onFixed: () -> Unit = {},
    /** Accept a review the owner refused, before the team has decided. */
    onAcceptLater: (String) -> Unit = {},
    /** Change its text for testers; only asked for while it is open. */
    onEditNote: () -> Unit = {},
) {
    val context = LocalContext.current
    var closing by remember { mutableStateOf(false) }
    var fixing by remember { mutableStateOf(false) }
    var accepting by remember { mutableStateOf<RequestReview?>(null) }
    CheckFrame(
        title = tr(R.string.circle_request_title),
        onBack = onBack,
        foot =
            if (request.closed) {
                null
            } else {
                {
                    if (request.unlisted) {
                        Primary(tr(R.string.circle_request_fixed_button), enabled = !busy) { fixing = true }
                        Spacer(Modifier.height(8.dp))
                    }
                    Secondary(
                        if (request.refundable > 0) {
                            trn(R.plurals.circle_request_close_refund, request.refundable)
                        } else {
                            tr(R.string.circle_request_close)
                        },
                        Modifier.fillMaxWidth(),
                        enabled = !busy,
                    ) { closing = true }
                }
            },
    ) {
        AppHead(
            request.packageName,
            request.appName,
            request.icon,
            request.isLive,
            sub = (if (request.isLive) CheckKind.PLAY else CheckKind.CLOSED).label,
            onClick = { openPlay(context, request.packageName) }.takeIf { request.packageName.isNotBlank() },
            onClickLabel = tr(R.string.circle_open_on_play, request.appName),
        )
        Spacer(Modifier.height(14.dp - AppHeadMarkRoom))
        ChipRow {
            StatusChip(tr(R.string.circle_request_done, request.done, request.bought), Tone.QUIET)
            StatusChip(
                if (request.closed) {
                    tr(R.string.circle_request_closed_chip)
                } else {
                    trn(R.plurals.circle_request_open_slots, request.open)
                },
                Tone.QUIET,
            )
            StatusChip(trn(R.plurals.circle_pays, request.reward), Tone.QUIET)
        }
        if (request.unlisted || request.openReports > 0) {
            Spacer(Modifier.height(14.dp))
            InstallReports(request, busy) { fixing = true }
        }
        askedLine(request.feedback, request.needsChars)?.let { said ->
            Spacer(Modifier.height(14.dp))
            InfoLine(styledSaid(said, strongInk()), icon = Lucide.Text.mirrored())
        }
        if (request.readyTexts.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            QuietNote(trn(R.plurals.circle_request_ready_note, request.readyTexts.size), center = false)
        }
        RequestNoteCard(request.testersNote, Modifier.padding(top = 14.dp), onEditNote.takeUnless { request.closed })
        SectionHeading(tr(R.string.circle_request_reviews), count = request.reviews.size.takeIf { it > 0 }, top = 22.dp)
        if (request.reviews.isEmpty()) {
            QuietNote(
                tr(if (request.closed) R.string.circle_request_none_closed else R.string.circle_request_none_yet),
                center = false,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                request.reviews.forEach { review ->
                    RequestReviewCard(review, request.needsChars, busy, proof, { accepting = review }) { onOpenWaiting(review.id) }
                }
            }
        }
    }

    if (closing) {
        Ask(
            title = tr(R.string.circle_request_close_title),
            body =
                if (request.refundable > 0) {
                    val back = trn(R.plurals.common_tix, request.refundable)
                    trn(R.plurals.circle_request_close_body_refund, request.open, back, request.open)
                } else {
                    tr(R.string.circle_request_close_body)
                },
            confirm = tr(R.string.circle_request_close_confirm),
            onConfirm = {
                closing = false
                onClose()
            },
            onDismiss = { closing = false },
        )
    }
    if (fixing) {
        Ask(
            title = tr(R.string.circle_request_fixed_title),
            body = tr(R.string.circle_request_fixed_body),
            confirm = tr(R.string.circle_request_fixed_yes),
            dismiss = tr(R.string.circle_request_fixed_no),
            onConfirm = {
                fixing = false
                onFixed()
            },
            onDismiss = { fixing = false },
        )
    }
    accepting?.let { review ->
        Ask(
            title = tr(R.string.circle_request_accept_title),
            body = acceptAfterAll(request.reward),
            confirm = tr(R.string.circle_accept_and_pay),
            onConfirm = {
                accepting = null
                onAcceptLater(review.id)
            },
            onDismiss = { accepting = null },
        )
    }
}

/** One review of the request: who, where it stands, and on tap what they sent. */
@Composable
private fun RequestReviewCard(
    review: RequestReview,
    needs: Int,
    busy: Boolean,
    proof: @Composable (String) -> Unit,
    onAcceptLater: () -> Unit,
    onOpenWaiting: () -> Unit,
) {
    val t = Tt.colors
    // Waiting on you, refused and not decided yet, or accepted: each opens the review's own page.
    val waiting = review.opensCheck
    val sent = review.proofRef.isNotBlank() || review.written.isNotBlank()
    var open by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .tileFrame(onClick = if (waiting || sent) ({ if (waiting) onOpenWaiting() else open = !open }) else null)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                review.reviewerName.ifBlank { tr(R.string.circle_request_a_reviewer) },
                Modifier.weight(1f),
                style = tileStyle(15f, 19f, FontWeight.Bold),
                color = t.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            StatusChip(requestReviewStatus(review), reviewTone(review))
            if (waiting || sent) {
                Icon(
                    when {
                        waiting -> Lucide.ChevronRight.mirrored()
                        open -> Lucide.ChevronUp
                        else -> Lucide.ChevronDown
                    },
                    null,
                    Modifier.padding(start = 6.dp).size(18.dp),
                    tint = t.text3,
                )
            }
        }
        if (review.state == "rejected" || review.state == "disputed") {
            if (review.reason.isNotBlank()) {
                QuietNote(tr(R.string.circle_request_you_said, shownPhrase(review.reason)), Modifier.padding(top = 4.dp), center = false)
            }
            if (review.canAcceptLater) {
                RefusedByMistake(onAcceptLater, Modifier.padding(top = 4.dp), enabled = !busy, center = false)
            }
        }
        AnimatedVisibility(open && !waiting) { SentThread(review, needs, proof) }
    }
}

/** What a review of the request sent, and any refusal and answer since, as the thread the Check pages draw. */
@Composable
private fun SentThread(
    review: RequestReview,
    needs: Int,
    proof: @Composable (String) -> Unit,
) {
    val who = review.reviewerName.trim().ifBlank { tr(R.string.circle_reviewer_name) }
    val again = review.recheckedRef.isNotBlank()
    val updated = review.firstProofRef.isNotBlank()
    val evidence = review.evidence
    Thread {
        ThreadGroup(
            listOfNotNull(
                review.firstProofRef
                    .ifBlank { review.proofRef }
                    .takeIf { it.isNotBlank() }
                    ?.let { ThreadPart.Picture(it) },
                reviewWords(review.written, needs, review.textUse),
            ),
            who = who,
            time = if (again || updated) tr(R.string.circle_first_screenshot) else "",
            picture = proof,
        )
        if (updated) {
            val at = review.updatedAt?.let(Instant::ofEpochMilli)
            val hour24 = DateFormat.is24HourFormat(LocalContext.current)
            ThreadGroup(
                listOfNotNull(
                    review.proofRef.takeIf { it.isNotBlank() }?.let { ThreadPart.Picture(it) },
                    review.updateNote.takeIf { it.isNotBlank() }?.let { ThreadPart.Words(it) },
                ),
                who = who,
                time =
                    ChatThread.clock(at, hour24 = hour24).let {
                        if (it.isBlank()) tr(R.string.circle_updated) else tr(R.string.circle_updated_at, it)
                    },
                picture = proof,
            )
        }
        if (again) {
            ThreadGroup(
                listOf(ThreadPart.Picture(review.recheckedRef)),
                who = who,
                time = tr(R.string.circle_new_when_asked),
                picture = proof,
            )
        }
        ThreadGroup(
            listOfNotNull(evidence.ownerProofRef.takeIf { it.isNotBlank() }?.let { ThreadPart.Picture(it) }),
            side = ThreadSide.RIGHT,
            picture = proof,
        )
        ThreadGroup(
            listOfNotNull(
                evidence.reply.takeIf { it.isNotBlank() }?.let { ThreadPart.Words(it) },
                evidence.replyProofRef.takeIf { it.isNotBlank() }?.let { ThreadPart.Picture(it) },
            ),
            who = who,
            picture = proof,
        )
    }
}

/** A review's status tone: settled in green, money at stake in amber, under way in the accent, ended unpaid in grey. */
private fun reviewTone(review: RequestReview): Tone =
    when (review.state) {
        "approved" -> Tone.OK
        "submitted", "disputed", "checking" -> Tone.WARN
        "claimed", "installed", "used" -> Tone.ACCENT
        else -> Tone.QUIET
    }
