package com.eazyverse.testtrack.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Wallet
import com.eazyverse.testtrack.domain.AfterRefusal
import com.eazyverse.testtrack.domain.ChatThread
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.shownPhrase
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
            ThreadGroup(mine, side = ThreadSide.RIGHT, time = "First screenshot")
            ThreadGroup(
                listOf(ThreadPart.Words(ASKED_FOR_NEW)),
                face = ThreadFace.APP,
                app = developer,
                time = ChatThread.clock(asked, hour24 = hour24),
            )
        } else {
            val label =
                if (updated) stamped(sent, hour24, "First screenshot, sent") { "First screenshot, sent $it" } else sentAt(sent, hour24)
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
                time = stamped(updatedAt, hour24, "Updated, sent") { "Updated, sent $it" },
            )
        }
        if (again) {
            if (sent != null && first != null && !sameDay(first, sent, zone)) ThreadDay(day(sent))
            ThreadGroup(
                listOf(ThreadPart.Picture(review.recheckedRef, 110.dp, 150.dp)),
                side = ThreadSide.RIGHT,
                sent = true,
                time = stamped(sent, hour24, "New, sent") { "New, sent $it" },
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
                val stake = "${FeedRules.STAKE} tix"
                val next = strong("If the team sides with the developer, you are not paid and lose up to $stake.", stake)
                val deciding = job.afterRefusal(now) is AfterRefusal.Deciding
                ThreadNote(
                    noteText(if (deciding) "Refused" else "Refused. You can answer once"),
                    NoteTone.WARN,
                    Lucide.Scale,
                    more = next.takeUnless { deciding },
                    moreTitle = "What happens next",
                )
                if (answer.isNotEmpty()) ThreadGroup(answer, side = ThreadSide.RIGHT, sent = true, time = answeredAt)
                if (deciding) {
                    ThreadNote(
                        noteText("The TestTrack team is deciding"),
                        NoteTone.QUIET,
                        Lucide.Hourglass,
                        more = next,
                        moreTitle = "What happens next",
                    )
                }
            }
            "approved" -> {
                if (refused) ThreadGroup(answer, side = ThreadSide.RIGHT, sent = true, time = answeredAt)
                val paid = "+${job.reward} tix"
                ThreadNote(noteText("Approved, $paid", paid), NoteTone.OK, Lucide.CircleCheck)
                if (job.live) {
                    ThreadNote(
                        noteText("Keep the app a few more days"),
                        NoteTone.QUIET,
                        Lucide.Smartphone,
                        more = AnnotatedString("So your review counts on Google Play."),
                        moreTitle = "Why keep it",
                    )
                }
            }
            "rejected" -> {
                if (refused) ThreadGroup(answer, side = ThreadSide.RIGHT, sent = true, time = answeredAt)
                val fee = "${FeedRules.STAKE} tix"
                ThreadNote(
                    noteText("Not paid"),
                    NoteTone.BAD,
                    Lucide.Wallet,
                    more =
                        if (unproven) {
                            AnnotatedString("No new screenshot came in time, so it was not paid.")
                        } else {
                            strong("The TestTrack team sided with the developer. The fee is up to $fee.", fee)
                        },
                    moreTitle = "Why",
                )
            }
        }
    }
}

/** Sent and with the developer: how long they have, or that it pays half. */
@Composable
private fun SubmittedNote(job: ReviewJob) {
    if (job.noBox) {
        val pays = "${job.reward} tix"
        ThreadNote(
            noteText("Sent here, half pay"),
            NoteTone.INFO,
            Lucide.Coins,
            more = strong("Play showed you no review box, so it pays $pays.", pays),
            moreTitle = "Half pay",
        )
    } else if (job.live) {
        ThreadNote(
            "With the developer",
            NoteTone.QUIET,
            Lucide.Hourglass,
            more = "They can accept it any time.",
            moreTitle = "What happens now",
        )
    } else {
        ThreadNote(
            "With the developer, up to a day",
            NoteTone.QUIET,
            Lucide.Hourglass,
            more = "If they don't answer, it accepts itself.",
            moreTitle = "What happens now",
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
): String = stamped(at, hour24, "Sent") { "Sent $it" }

/** [timed] with the time of [at] in it, or [bare] without a time. */
private fun stamped(
    at: Instant?,
    hour24: Boolean,
    bare: String,
    timed: (String) -> String,
): String {
    val clock = ChatThread.clock(at, hour24 = hour24)
    return if (clock.isBlank()) bare else timed(clock)
}
