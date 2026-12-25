package com.eazyverse.testtrack.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Wallet
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.AfterRefusal
import com.eazyverse.testtrack.domain.ChatThread
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.shownPhrase
import com.eazyverse.testtrack.domain.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * A sent review as the reviewer sees it, sent, refused, approved or not paid: one chat thread.
 * What I sent is on the right with its "Sent" time; the developer is on the left as "Developer"
 * under the app's icon, never their name or photo; what happened is said in one-line notes.
 */

/** The thread for a review in submitted, disputed, approved or rejected. */
@Composable
internal fun ReviewWaitThread(
    job: ReviewJob,
    now: Instant = Instant.now(),
) {
    val review = job.review
    val developer = ThreadApp(job.post.packageName, job.post.appName, job.post.icon)
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val hour24 = DateFormat.is24HourFormat(LocalContext.current)
    val sent = instantOf(review.submittedAt)
    val asked = instantOf(review.checkedAt)
    val again = review.recheckedRef.isNotBlank()
    val updated = review.firstProofRef.isNotBlank()
    val updatedAt = instantOf(review.proofUpdatedAt)
    // Not found on Play, and no new screenshot came in time: refused without the team.
    val unproven = review.state == "rejected" && asked != null && !again
    val refused = !unproven && (review.reason.isNotBlank() || review.ownerProofRef.isNotBlank())
    // Sending a new screenshot moves the sent time, so a thread with one starts on the ask's day.
    val first = if (again || unproven) asked ?: sent else sent
    val day: (Instant) -> String = { ChatThread.dayLabel(it.atZone(zone).toLocalDate(), today) }
    Thread {
        first?.let { ThreadDay(day(it)) }
        val mine =
            listOfNotNull(
                review.firstProofRef.ifBlank { review.proofRef }.takeIf { it.isNotBlank() }?.let {
                    if (again || unproven) ThreadPart.Picture(it, 110.dp, 150.dp) else ThreadPart.Picture(it, 120.dp, 165.dp)
                },
                review.written.takeIf { it.isNotBlank() }?.let { ThreadPart.Words(it) },
            )
        if (again || unproven) {
            ThreadGroup(mine, side = ThreadSide.RIGHT, time = tr(R.string.review_thread_first))
            ThreadGroup(
                listOf(ThreadPart.Words(askedForNew)),
                face = ThreadFace.APP,
                app = developer,
                time = ChatThread.clock(asked, hour24 = hour24),
            )
        } else {
            val label =
                if (updated) {
                    stamped(sent, hour24, R.string.review_thread_first_sent, R.string.review_thread_first_sent_at)
                } else {
                    sentAt(sent, hour24)
                }
            ThreadGroup(mine, side = ThreadSide.RIGHT, sent = true, time = label)
        }
        if (updated) {
            if (updatedAt != null && sent != null && !sameDay(sent, updatedAt, zone)) ThreadDay(day(updatedAt))
            ThreadGroup(
                listOfNotNull(
                    review.proofRef.takeIf { it.isNotBlank() }?.let { ThreadPart.Picture(it, 120.dp, 165.dp) },
                    review.updateNote.takeIf { it.isNotBlank() }?.let { ThreadPart.Words(it) },
                ),
                side = ThreadSide.RIGHT,
                sent = true,
                time = stamped(updatedAt, hour24, R.string.review_thread_updated, R.string.review_thread_updated_at),
            )
        }
        if (again) {
            if (sent != null && first != null && !sameDay(first, sent, zone)) ThreadDay(day(sent))
            ThreadGroup(
                listOf(ThreadPart.Picture(review.recheckedRef, 110.dp, 150.dp)),
                side = ThreadSide.RIGHT,
                sent = true,
                time = stamped(sent, hour24, R.string.review_thread_new, R.string.review_thread_new_at),
            )
        }
        // The refusal is only timed until the team decides: deciding moves the time it carries.
        val refusedAt = if (review.state == "disputed") instantOf(review.decidedAt) else null
        if (refused) {
            val before = if (again) sent else first
            if (refusedAt != null && before != null && !sameDay(before, refusedAt, zone)) ThreadDay(day(refusedAt))
            ThreadGroup(
                listOfNotNull(
                    review.reason.takeIf { it.isNotBlank() }?.let { ThreadPart.Words(shownPhrase(it)) },
                    review.ownerProofRef.takeIf { it.isNotBlank() }?.let { ThreadPart.Picture(it, 120.dp, 160.dp) },
                ),
                face = ThreadFace.APP,
                app = developer,
                time = ChatThread.clock(refusedAt, hour24 = hour24),
            )
        }
        val answer = answerParts(review.reply, review.replyProofRef)
        val answeredAt = sentAt(instantOf(review.repliedAt), hour24)
        when (review.state) {
            "submitted" -> SubmittedNote(job)
            "disputed" -> {
                val next = styledN(R.plurals.review_thread_stake, FeedRules.STAKE, b = strongInk())
                val deciding = job.afterRefusal(now) is AfterRefusal.Deciding
                ThreadNote(
                    noteText(tr(if (deciding) R.string.review_thread_refused else R.string.review_thread_refused_answer)),
                    NoteTone.WARN,
                    Lucide.Scale,
                    more = next.takeUnless { deciding },
                    moreTitle = tr(R.string.review_thread_next_title),
                )
                if (answer.isNotEmpty()) ThreadGroup(answer, side = ThreadSide.RIGHT, sent = true, time = answeredAt)
                if (deciding) {
                    ThreadNote(
                        noteText(tr(R.string.review_thread_deciding)),
                        NoteTone.QUIET,
                        Lucide.Hourglass,
                        more = next,
                        moreTitle = tr(R.string.review_thread_next_title),
                    )
                }
            }
            "approved" -> {
                if (refused) ThreadGroup(answer, side = ThreadSide.RIGHT, sent = true, time = answeredAt)
                val paid = styledN(R.plurals.review_thread_approved, job.reward, b = NoteBold)
                ThreadNote(paid, NoteTone.OK, Lucide.CircleCheck)
                if (job.live) {
                    ThreadNote(
                        noteText(tr(R.string.review_thread_keep)),
                        NoteTone.QUIET,
                        Lucide.Smartphone,
                        more = AnnotatedString(tr(R.string.review_thread_keep_more)),
                        moreTitle = tr(R.string.review_thread_keep_title),
                    )
                }
            }
            "rejected" -> {
                if (refused) ThreadGroup(answer, side = ThreadSide.RIGHT, sent = true, time = answeredAt)
                ThreadNote(
                    noteText(tr(R.string.review_not_paid)),
                    NoteTone.BAD,
                    Lucide.Wallet,
                    more =
                        if (unproven) {
                            AnnotatedString(tr(R.string.review_thread_no_new_shot))
                        } else {
                            styledN(R.plurals.review_thread_fee, FeedRules.STAKE, b = strongInk())
                        },
                    moreTitle = tr(R.string.review_thread_why),
                )
            }
        }
    }
}

/** Sent and with the developer: how long they have, or that it pays half. */
@Composable
private fun SubmittedNote(job: ReviewJob) {
    if (job.noBox) {
        ThreadNote(
            noteText(tr(R.string.review_thread_sent_half)),
            NoteTone.INFO,
            Lucide.Coins,
            more = styledN(R.plurals.review_thread_half_more, job.reward, b = strongInk()),
            moreTitle = tr(R.string.review_half_pay_title),
        )
    } else if (job.live) {
        ThreadNote(
            tr(R.string.review_thread_with_developer),
            NoteTone.QUIET,
            Lucide.Hourglass,
            more = tr(R.string.review_thread_any_time),
            moreTitle = tr(R.string.review_thread_now_title),
        )
    } else {
        ThreadNote(
            tr(R.string.review_thread_with_developer_day),
            NoteTone.QUIET,
            Lucide.Hourglass,
            more = tr(R.string.review_thread_accepts_itself),
            moreTitle = tr(R.string.review_thread_now_title),
        )
    }
}

/** My one answer to a refusal, words and picture, as bubbles; none when there was no answer. */
private fun answerParts(
    reply: String,
    pictureRef: String,
): List<ThreadPart> =
    listOfNotNull(
        reply.takeIf { it.isNotBlank() }?.let { ThreadPart.Words(it) },
        pictureRef.takeIf { it.isNotBlank() }?.let { ThreadPart.Picture(it, 110.dp, 150.dp) },
    )

/** "Sent 9:41 AM", or just "Sent" without a time. */
private fun sentAt(
    at: Instant?,
    hour24: Boolean,
): String = stamped(at, hour24, R.string.review_thread_sent, R.string.review_thread_sent_at)

/** The string [timed] with the time of [at] in it, or [bare] without a time. */
private fun stamped(
    at: Instant?,
    hour24: Boolean,
    bare: Int,
    timed: Int,
): String {
    val clock = ChatThread.clock(at, hour24 = hour24)
    return if (clock.isBlank()) tr(bare) else tr(timed, clock)
}

/** The bold of a figure inside a one-line note, as [noteText] draws it. */
internal val NoteBold = SpanStyle(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
