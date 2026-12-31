package com.eazyverse.testtrack.data

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.eazyverse.testtrack.MainActivity
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.TappedNote
import com.eazyverse.testtrack.domain.AfterRefusal
import com.eazyverse.testtrack.domain.afterRefusalOf
import com.eazyverse.testtrack.domain.serverText
import com.eazyverse.testtrack.domain.timeLeft
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiReview
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Feedback news, as a backstop for push.
 *
 * The server pushes each of these the moment it happens (see [fromPush]); this catches anything a
 * push missed. Every two hours, with a connection, it asks the server what the To check and My reviews tabs
 * would show and compares that with what it saw last time. Anything new becomes a notification:
 * a review of your app to check, one about to accept itself, your own review accepted, refused,
 * settled or run out. The server sends nothing; the phone notices.
 *
 * The first pass after signing in (or into another account) only takes a reading, so somebody does not open the app to a
 * stack of notifications about things that happened before they had it.
 */
class FeedbackWatch(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!runCatching { ApiAuth.ensure(context) }.getOrDefault(false)) return Result.success()
        runCatching { look(context) }
        return Result.success()
    }

    private suspend fun look(context: Context) {
        val account = Session.emailOn(context) ?: return
        val mine = Api.myReviews()
        // Installed for or kept, as this phone sees it, said even while TestTrack stays closed,
        // and with notifications off, since a slot can depend on it.
        ReviewChecks.report(context, mine)
        if (PushRepo.granted(context)) pass(context, account, mine)
    }

    /** The news since last time, as notifications. */
    private suspend fun pass(
        context: Context,
        account: String,
        mine: List<ApiReview>,
    ) {
        val waiting = Api.waiting()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // A reading kept for another account is no reading of this one: the pass is a first one.
        // A phone that held the old Boolean "started" has already taken its first reading: not a silent first pass.
        val started = prefs.getString(KEY_STARTED, null)
        val first = if (started != null) started != account else prefs.all[LEGACY_STARTED] != true
        // Signed out, or into another account, while the server was asked: nothing is said or kept.
        if (Session.emailOn(context) != account) return

        val seenWaiting = prefs.getStringSet(KEY_WAITING, emptySet()).orEmpty()
        val warned = prefs.getStringSet(KEY_WARNED, emptySet()).orEmpty()
        val states =
            prefs
                .getStringSet(KEY_STATES, emptySet())
                .orEmpty()
                .mapNotNull { it.split('=', limit = 2).takeIf { p -> p.size == 2 } }
                .associate { (id, state) -> id to state }
        val now = System.currentTimeMillis()
        val nowWarned = warned.toMutableSet()

        if (!first) {
            ensureChannel(context)
            waiting.filter { it.id !in seenWaiting }.forEach { review -> post(context, review.id, newTitle(review), newBody(review)) }
            waiting.forEach { review ->
                val until = review.decideBy?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: return@forEach
                val left = until - now
                if (left in 1..SOON && review.id !in warned) {
                    nowWarned += review.id
                    post(
                        context,
                        review.id,
                        about(review, R.string.sys_feedback_soon_title, R.string.sys_feedback_soon_title_yours),
                        tr(R.string.sys_feedback_soon_body, left / HOUR + 1),
                    )
                }
            }
            mine.forEach { review ->
                val before = states[review.id] ?: return@forEach
                if (before == review.state) return@forEach
                when (review.state) {
                    "approved" ->
                        post(
                            context,
                            review.id,
                            about(review, R.string.sys_feedback_accepted, R.string.sys_feedback_accepted_unnamed),
                            trn(R.plurals.sys_feedback_tix_yours, review.reward),
                        )
                    "disputed" ->
                        post(
                            context,
                            review.id,
                            about(review, R.string.sys_feedback_refused, R.string.sys_feedback_refused_unnamed),
                            refusedBody(review),
                        )
                    "rejected" ->
                        if (unproven(review)) {
                            post(
                                context,
                                review.id,
                                about(review, R.string.sys_feedback_unpaid, R.string.sys_feedback_unpaid_unnamed),
                                tr(R.string.sys_feedback_no_screenshot),
                            )
                        } else {
                            post(
                                context,
                                review.id,
                                tr(R.string.sys_feedback_sided),
                                about(review, R.string.sys_feedback_unpaid_line, R.string.sys_feedback_unpaid_line_unnamed),
                            )
                        }
                    // Only opened, never installed: nothing was started, so nothing to tell.
                    "expired" ->
                        if (before != "claimed") {
                            post(
                                context,
                                review.id,
                                about(review, R.string.sys_feedback_ran_out, R.string.sys_feedback_ran_out_unnamed),
                                ranOutBody(review),
                            )
                        }
                }
            }
        }

        if (Session.emailOn(context) != account) return
        prefs.edit {
            remove(LEGACY_STARTED)
            remove(LEGACY_CASES)
            putString(KEY_STARTED, account)
            putStringSet(KEY_WAITING, waiting.map { it.id }.toSet())
            putStringSet(KEY_WARNED, nowWarned.intersect(waiting.map { it.id }.toSet()))
            putStringSet(KEY_STATES, mine.map { "${it.id}=${it.state}" }.toSet())
        }
    }

    /** A title or line about [review]'s app, in its own words when the app has no name. */
    private fun about(
        review: ApiReview,
        named: Int,
        unnamed: Int,
    ): String = if (review.appName.isBlank()) tr(unnamed) else tr(named, review.appName)

    /** The heading for a review of your app that is new. */
    private fun newTitle(review: ApiReview) = about(review, R.string.sys_feedback_new_review, R.string.sys_feedback_new_review_yours)

    /** Who sent the new review, and how long the owner has. */
    private fun newBody(review: ApiReview): String {
        val who =
            if (review.reviewerName.isBlank()) {
                tr(R.string.sys_feedback_sent_theirs_unnamed)
            } else {
                tr(R.string.sys_feedback_sent_theirs, serverText(review.reviewerName, review.reviewerNameKey))
            }
        val next = if (review.isLive) R.string.sys_feedback_check_on_play else R.string.sys_feedback_accepts_in_day
        return tr(R.string.common_join_sentences, who, tr(next))
    }

    /** Why the slot of a review that ran out went back. */
    private fun ranOutBody(review: ApiReview): String =
        when {
            // Timing 2 after its first visit: four days from that visit.
            review.timing >= 2 && review.step1DoneAt != null -> tr(R.string.sys_feedback_ran_out_visit)
            review.isLive -> tr(R.string.sys_feedback_ran_out_three_days)
            else -> tr(R.string.sys_feedback_ran_out_day)
        }

    /** How long they have to answer a refusal, or that it is already with the team. */
    private fun refusedBody(review: ApiReview): String {
        val now = Instant.now()
        return when (val after = afterRefusalOf(review.state, review.repliedAt != null, review.answerUntil, now)) {
            is AfterRefusal.Answering -> {
                val left = after.until?.let { timeLeft(it.toEpochMilli(), now.toEpochMilli()) }
                val answer = if (left != null) tr(R.string.sys_feedback_answer_left, left) else tr(R.string.sys_feedback_answer_once)
                tr(R.string.common_join_sentences, answer, tr(R.string.sys_feedback_then_team))
            }
            else -> tr(R.string.sys_feedback_team_deciding)
        }
    }

    /** Not paid because the new screenshot the developer asked for never came, not because the team decided so. */
    private fun unproven(review: ApiReview) = review.checkedAt != null && review.recheckedRef.isBlank()

    companion object {
        private const val WORK_NAME = "feedback_watch"
        private const val PREFS = "feedback_watch"
        private const val KEY_STARTED = "started_account"

        /** Older builds kept a Boolean under this key; reading it as a string threw. Never read now, removed on the first pass. */
        private const val LEGACY_STARTED = "started"
        private const val KEY_WAITING = "waiting"
        private const val KEY_WARNED = "warned"

        /** The cases older builds had already notified of, when members judged them. Never read now, removed on the next pass. */
        private const val LEGACY_CASES = "cases"
        private const val KEY_STATES = "states"
        internal const val CHANNEL = "feedback"
        private const val HOUR = 3_600_000L

        /** News for a tester at work: the request's text for testers (or the sign-in in it) changed. */
        private val OPENS_REVIEW = setOf("sign_in", "ask_changed")

        /** How close to accepting itself a review has to be before its owner is warned. */
        private const val SOON = 12 * HOUR

        /** Every two hours with a connection. UPDATE, so a phone still on the old period moves over and calling it on every launch keeps the next run time. */
        fun schedule(context: Context) {
            val work =
                PeriodicWorkRequestBuilder<FeedbackWatch>(2, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, work)
        }

        /**
         * A push about feedback arrived from the server: draw it on this channel, and remember it
         * was said, so the next periodic pass does not say it again. A note ahead of an answer, of an
         * unfinished review or of a second visit is only shown: the pass says none of those.
         */
        fun fromPush(
            context: Context,
            title: String,
            body: String,
            event: String,
            ref: String,
            quiet: Boolean = false,
        ) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val warned = prefs.getStringSet(KEY_WARNED, emptySet()).orEmpty()
            // The pass has already said this one accepts itself soon.
            if (event == "accepts_soon" && ref in warned) return
            if (ref.isNotEmpty()) {
                prefs.edit {
                    // A new screenshot starts the wait again, so its end is worth saying again.
                    if (event == "rechecked") putStringSet(KEY_WARNED, warned - ref)
                    when (event) {
                        "accepts_soon" -> putStringSet(KEY_WARNED, warned + ref)
                        // A new screenshot puts the review back among those to check, as a new one.
                        "new_review", "rechecked" ->
                            putStringSet(KEY_WAITING, prefs.getStringSet(KEY_WAITING, emptySet()).orEmpty() + ref)
                        "approved", "disputed", "rejected", "expired", "unproven" ->
                            putStringSet(
                                KEY_STATES,
                                prefs
                                    .getStringSet(KEY_STATES, emptySet())
                                    .orEmpty()
                                    .filterNot { it.startsWith("$ref=") }
                                    .toSet() +
                                    // Ended for want of a new screenshot: the server's state for it is rejected.
                                    "$ref=${if (event == "unproven") "rejected" else event}",
                            )
                    }
                }
            }
            ensureChannel(context)
            post(context, ref, title, body, quiet, page = event in OPENS_REVIEW)
        }

        /** The reading kept for the address [from] is this account's still under [to]. */
        fun rekey(
            context: Context,
            from: String,
            to: String,
        ) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.getString(KEY_STARTED, null) == from) prefs.edit { putString(KEY_STARTED, to) }
        }

        /** On sign-out: stop, and forget what was seen, so the next account starts fresh. */
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { clear() }
        }

        internal fun ensureChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            // Made again on a phone that has it, this only updates the description.
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, tr(R.string.sys_feedback_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = tr(R.string.sys_feedback_channel_about)
                },
            )
        }

        @SuppressLint("MissingPermission") // every caller checks PushRepo.granted first
        private fun post(
            context: Context,
            /** The review or request it is about, so two that read the same stay two; blank where there is none. */
            ref: String,
            title: String,
            body: String,
            quiet: Boolean = false,
            /** A tap opens the review itself, not only Circle. */
            page: Boolean = false,
        ) {
            val id = (ref + title + body).hashCode()
            val open =
                PendingIntent.getActivity(
                    context,
                    id,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        // Whatever it is about, even something this build no longer has, it lives on Circle.
                        if (page && ref.isNotEmpty()) {
                            putExtra(TappedNote.EXTRA_NOTE_KIND, CHANNEL)
                            putExtra(TappedNote.EXTRA_NOTE_REF, ref)
                        } else {
                            putExtra(TappedNote.EXTRA_OPEN_CIRCLE, true)
                        }
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            val note =
                NotificationCompat
                    .Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setAutoCancel(true)
                    .setSilent(quiet)
                    .setContentIntent(open)
                    .build()
            runCatching { NotificationManagerCompat.from(context).notify(id, note) }
        }
    }
}
