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
import com.eazyverse.testtrack.domain.timeLeft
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
            waiting.filter { it.id !in seenWaiting }.forEach { review ->
                post(
                    context,
                    "New review of ${review.appName.ifBlank { "your app" }}",
                    "${review.reviewerName.ifBlank { "A reviewer" }} sent theirs. " +
                        if (review.isLive) {
                            "Check it on Google Play. It accepts itself in a few days if you don't."
                        } else {
                            "It accepts itself in a day if you don't check it."
                        },
                )
            }
            waiting.forEach { review ->
                val until = review.decideBy?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: return@forEach
                val left = until - now
                if (left in 1..SOON && review.id !in warned) {
                    nowWarned += review.id
                    post(
                        context,
                        "${review.appName.ifBlank { "Your app" }}'s review accepts itself soon",
                        "In about ${left / HOUR + 1}h it's accepted and paid. Check it now if anything's wrong.",
                    )
                }
            }
            mine.forEach { review ->
                val before = states[review.id] ?: return@forEach
                if (before == review.state) return@forEach
                val app = review.appName.ifBlank { "the app" }
                when (review.state) {
                    "approved" ->
                        post(
                            context,
                            "Your review of $app was accepted",
                            "+${review.reward} tix are yours.",
                        )
                    "disputed" -> post(context, "Your review of $app was refused", refusedBody(review))
                    "rejected" ->
                        post(
                            context,
                            if (unproven(review)) "Your review of $app wasn't paid" else "The TestTrack team sided with the developer",
                            if (unproven(review)) "No new screenshot came in time." else "Your review of $app wasn't paid.",
                        )
                    // Only opened, never installed: nothing was started, so nothing to tell.
                    "expired" ->
                        if (before != "claimed") {
                            post(
                                context,
                                "Your review of $app ran out",
                                when {
                                    // Timing 2 after its first visit: four days from that visit.
                                    review.timing >= 2 && review.step1DoneAt != null ->
                                        "It wasn't sent within four days of your first visit, so the slot went back."
                                    review.isLive -> "It sat unfinished for three days, so the slot went back."
                                    else -> "It sat unfinished for a day, so the slot went back."
                                },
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

    /** How long they have to answer a refusal, or that it is already with the team. */
    private fun refusedBody(review: ApiReview): String {
        val now = Instant.now()
        return when (val after = afterRefusalOf(review.state, review.repliedAt != null, review.answerUntil, now)) {
            is AfterRefusal.Answering -> {
                val left = after.until?.let { timeLeft(it.toEpochMilli(), now.toEpochMilli()) }
                (if (left != null) "You have $left to answer." else "You can answer once.") + " Then the TestTrack team decides."
            }
            else -> "The TestTrack team is deciding."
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
         * was said, so the next periodic pass does not say it again.
         */
        fun fromPush(
            context: Context,
            title: String,
            body: String,
            event: String,
            ref: String,
        ) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (ref.isNotEmpty()) {
                prefs.edit {
                    when (event) {
                        "new_review" ->
                            putStringSet(KEY_WAITING, prefs.getStringSet(KEY_WAITING, emptySet()).orEmpty() + ref)
                        "approved", "disputed", "rejected", "expired" ->
                            putStringSet(
                                KEY_STATES,
                                prefs
                                    .getStringSet(KEY_STATES, emptySet())
                                    .orEmpty()
                                    .filterNot { it.startsWith("$ref=") }
                                    .toSet() +
                                    "$ref=$event",
                            )
                    }
                }
            }
            ensureChannel(context)
            post(context, title, body)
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
                NotificationChannel(CHANNEL, "Feedback", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Reviews to check, and your reviews accepted or refused."
                },
            )
        }

        @SuppressLint("MissingPermission") // every caller checks PushRepo.granted first
        private fun post(
            context: Context,
            title: String,
            body: String,
        ) {
            val id = (title + body).hashCode()
            val open =
                PendingIntent.getActivity(
                    context,
                    id,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        // Whatever it is about, even something this build no longer has, it lives on Circle.
                        putExtra(TappedNote.EXTRA_OPEN_CIRCLE, true)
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
                    .setContentIntent(open)
                    .build()
            runCatching { NotificationManagerCompat.from(context).notify(id, note) }
        }
    }
}
