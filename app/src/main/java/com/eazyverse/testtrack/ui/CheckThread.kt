package com.eazyverse.testtrack.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.Text
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.AfterRefusal
import com.eazyverse.testtrack.domain.ChatThread
import com.eazyverse.testtrack.domain.Evidence
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.RequestReview
import com.eazyverse.testtrack.domain.Waiting
import com.eazyverse.testtrack.domain.pays
import com.eazyverse.testtrack.domain.shownPhrase
import com.eazyverse.testtrack.domain.timeLeft
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * The body of the Check review page: what the reviewer sent and everything since, in order, as
 * one thread. The reviewer is on the left under their name; the owner, reading, on the right.
 */

/** A review already decided, seen again from its request. */
class SettledReview(
    /** Accepted (and paid), rather than refused with the team still to decide. */
    val accepted: Boolean,
    /** What the owner said when refusing it, and what each side showed. */
    val reason: String = "",
    val evidence: Evidence = Evidence(),
    /** Refused and still open: the owner can accept it after all. */
    val canAcceptLater: Boolean = false,
    /** Refused: whose turn it is at a moment, the reviewer's or the team's. */
    val after: (Instant) -> AfterRefusal = { AfterRefusal.Deciding(answered = false) },
)

/** The pictures the owner and the reviewer add to a refusal: a little smaller than the review's own. */
private fun disputePicture(ref: String) = ThreadPart.Picture(ref, width = 130.dp, height = 170.dp)

/** What the owner said, for want of their own words, when asking for a new screenshot. */
private val askedAgain: String get() = tr(R.string.circle_thread_asked_again)

@Composable
internal fun ReviewThread(
    review: Waiting,
    settled: SettledReview?,
    proof: @Composable (String) -> Unit,
) {
    val name = review.reviewerName.trim().ifBlank { tr(R.string.circle_reviewer_name) }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val hour24 = DateFormat.is24HourFormat(LocalContext.current)
    val sent = review.sentAt?.let(Instant::ofEpochMilli)
    val asked = review.askedAt?.let(Instant::ofEpochMilli)
    val again = review.recheckedRef.isNotBlank()
    val updated = review.firstProofRef.isNotBlank()
    val updatedAt = review.updatedAt?.let(Instant::ofEpochMilli)
    Thread {
        sent?.let { ThreadDay(ChatThread.dayLabel(it.atZone(zone).toLocalDate(), today)) }
        if (review.needsChars > 0) {
            val figure = SpanStyle(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
            ThreadNote(styledN(R.plurals.circle_thread_asked_chars, review.needsChars, b = figure), icon = Lucide.Text.mirrored())
        }
        val sentTime = ChatThread.clock(sent, hour24 = hour24)
        ThreadGroup(
            listOfNotNull(
                review.firstProofRef
                    .ifBlank { review.proofRef }
                    .takeIf { it.isNotBlank() }
                    ?.let { ThreadPart.Picture(it) },
                reviewWords(review.written, review.needsChars, review.textUse),
            ),
            who = name,
            time =
                when {
                    !again && !updated -> sentTime
                    sentTime.isBlank() -> tr(R.string.circle_first_screenshot)
                    else -> tr(R.string.circle_first_screenshot_at, sentTime)
                },
            picture = proof,
        )
        if (updated) {
            if (updatedAt != null && sent != null && !sameDay(updatedAt, sent, zone)) {
                ThreadDay(ChatThread.dayLabel(updatedAt.atZone(zone).toLocalDate(), today))
            }
            ThreadGroup(
                listOfNotNull(
                    review.proofRef.takeIf { it.isNotBlank() }?.let { ThreadPart.Picture(it) },
                    review.updateNote.takeIf { it.isNotBlank() }?.let { ThreadPart.Words(it) },
                ),
                who = name,
                time =
                    ChatThread.clock(updatedAt, hour24 = hour24).let {
                        if (it.isBlank()) tr(R.string.circle_updated) else tr(R.string.circle_updated_at, it)
                    },
                picture = proof,
            )
        }
        if (review.noBox) {
            val back = review.reward - review.pays
            ThreadNote(
                noteText(tr(R.string.circle_thread_no_box)),
                NoteTone.INFO,
                Lucide.Coins,
                more =
                    strong(
                        R.string.circle_thread_no_box_more,
                        trn(R.plurals.common_tix, review.pays),
                        trn(R.plurals.common_tix, back),
                    ),
                moreTitle = tr(R.string.circle_thread_half_pay_title),
            )
        }
        if (review.isLive && review.kept == false) {
            ThreadNote(
                tr(R.string.circle_thread_uninstalled),
                NoteTone.WARN,
                Lucide.TriangleAlert,
                more = tr(R.string.circle_thread_uninstalled_more),
                moreTitle = tr(R.string.circle_thread_uninstalled_title),
            )
        }
        if (again) {
            if (asked != null && sent != null && !sameDay(asked, sent, zone)) {
                ThreadDay(ChatThread.dayLabel(asked.atZone(zone).toLocalDate(), today))
            }
            ThreadGroup(
                listOf(ThreadPart.Words(askedAgain)),
                side = ThreadSide.RIGHT,
                time = ChatThread.clock(asked, hour24 = hour24),
                picture = proof,
            )
            ThreadGroup(
                listOf(ThreadPart.Picture(review.recheckedRef)),
                who = name,
                time = tr(R.string.circle_new_when_asked),
                picture = proof,
            )
        }
        if (settled != null && !settled.accepted) {
            val evidence = settled.evidence
            ThreadGroup(
                listOfNotNull(
                    settled.reason.takeIf { it.isNotBlank() }?.let { ThreadPart.Words(shownPhrase(it)) },
                    evidence.ownerProofRef.takeIf { it.isNotBlank() }?.let(::disputePicture),
                ),
                side = ThreadSide.RIGHT,
                picture = proof,
            )
            val held = trn(R.plurals.common_tix, FeedRules.STAKE)
            val now = Instant.now()
            val after = settled.after(now)
            if (after is AfterRefusal.Answering) {
                val left = after.until?.let { timeLeft(it.toEpochMilli(), now.toEpochMilli()) }
                ThreadNote(
                    noteText(tr(R.string.circle_thread_refused_answer)),
                    NoteTone.WARN,
                    Lucide.Scale,
                    more =
                        if (left != null) {
                            strong(R.string.circle_thread_refused_more_left, left, held)
                        } else {
                            strong(R.string.circle_thread_refused_more_once, held)
                        },
                    moreTitle = tr(R.string.circle_thread_next_title),
                )
            } else {
                ThreadNote(noteText(tr(R.string.circle_refused)), NoteTone.WARN, Lucide.Scale)
            }
            ThreadGroup(
                listOfNotNull(
                    evidence.reply.takeIf { it.isNotBlank() }?.let { ThreadPart.Words(it) },
                    evidence.replyProofRef.takeIf { it.isNotBlank() }?.let(::disputePicture),
                ),
                who = name,
                picture = proof,
            )
            if (after is AfterRefusal.Deciding) {
                ThreadNote(
                    noteText(tr(R.string.circle_thread_team_deciding)),
                    NoteTone.QUIET,
                    Lucide.Hourglass,
                    more =
                        strong(
                            if (after.answered) R.string.circle_thread_held_until else R.string.circle_thread_no_answer_held,
                            held,
                        ),
                    moreTitle = tr(R.string.circle_thread_next_title),
                )
            }
        }
        if (settled?.accepted == true) {
            val paid = trn(R.plurals.common_tix, review.pays)
            ThreadNote(
                if (review.pays > 0) {
                    noteText(tr(R.string.circle_thread_accepted_paid, paid), paid)
                } else {
                    noteText(tr(R.string.circle_accepted))
                },
                NoteTone.OK,
                Lucide.CircleCheck,
            )
        }
    }
}

internal fun sameDay(
    a: Instant,
    b: Instant,
    zone: ZoneId,
): Boolean = a.atZone(zone).toLocalDate() == b.atZone(zone).toLocalDate()

/** A request's reviews that open the Check review page: waiting on the owner, refused and not decided yet, or accepted. */
internal val RequestReview.opensCheck: Boolean get() = state == "submitted" || state == "disputed" || state == "approved"

/**
 * A request's review that was refused (and not decided yet) or accepted, as the Check
 * review page draws it: the review, and how it was decided. Null for any other state.
 */
internal fun settledCheck(
    request: Request,
    review: RequestReview,
): Pair<Waiting, SettledReview>? {
    val accepted = review.state == "approved"
    if (!accepted && review.state != "disputed") return null
    val shown =
        Waiting(
            id = review.id,
            appName = request.appName,
            written = review.written,
            proofRef = review.proofRef,
            reviewerName = review.reviewerName,
            reviewerNameKey = review.reviewerNameKey,
            reward = request.reward,
            isLive = request.isLive,
            decideBy = review.decideBy,
            packageName = request.packageName,
            icon = request.icon,
            feedback = request.feedback,
            needsChars = request.needsChars,
            textUse = review.textUse,
            noBox = review.noBox,
            recheckedRef = review.recheckedRef,
            checked = review.checked,
        )
    return shown to SettledReview(accepted, review.reason, review.evidence, review.canAcceptLater, review::afterRefusal)
}
