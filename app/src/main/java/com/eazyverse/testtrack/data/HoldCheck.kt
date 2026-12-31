package com.eazyverse.testtrack.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.ServerClock
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiError
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Looking for the app while a review slot is held, with TestTrack closed.
 *
 * The install is what makes the slot the reviewer's, and [FeedbackWatch] runs too seldom to catch
 * it inside the hour. A few one-off looks are queued when the hold starts; the one ten minutes
 * before the end also reminds somebody who has not installed yet.
 */
class HoldCheck(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val id = inputData.getString(KEY_REVIEW) ?: return Result.success()
        val pkg = inputData.getString(KEY_PACKAGE) ?: return Result.success()
        // Signed out, or into another account: not this one's to say any more.
        // The same member under a new address still counts. See [AccountRekey].
        val asked = inputData.getString(KEY_ACCOUNT) ?: return Result.success()
        if (Session.emailOn(context) != AccountRekey.nowCalled(context, asked)) return Result.success()
        val here = InstalledApps.info(context, pkg).fromPlay
        val remind = inputData.getBoolean(KEY_REMIND, false) && PushRepo.granted(context)
        if (!here && !remind) return Result.success()
        if (!runCatching { ApiAuth.ensure(context) }.getOrDefault(false)) return Result.retry()
        return try {
            if (here) Api.installed(id) else remind(context, id)
            Result.success()
        } catch (e: ApiError) {
            // A 409 is the server already past this, or refusing for good: nothing to say again.
            if (e.status >= 500) Result.retry() else Result.success()
        } catch (_: IOException) {
            Result.retry()
        }
    }

    /** Only while the server still says the hour is running, so a late job stays quiet. */
    private suspend fun remind(
        context: Context,
        id: String,
    ) {
        val review = Api.myReviews().firstOrNull { it.id == id } ?: return
        if (review.state != "claimed" || review.slotHold != "held" || review.installBlockedAt != null) return
        val until = instantOf(review.installBy)?.let { ServerClock.onPhone(it) } ?: return
        if (!Instant.now().isBefore(until)) return
        FeedbackWatch.fromPush(
            context,
            tr(R.string.sys_hold_title, inputData.getString(KEY_APP).orEmpty()),
            tr(R.string.sys_hold_body),
            event = "",
            ref = "",
        )
    }

    companion object {
        private const val TAG = "hold_check"
        private const val KEY_REVIEW = "review"
        private const val KEY_PACKAGE = "package"
        private const val KEY_APP = "app"
        private const val KEY_ACCOUNT = "account"
        private const val KEY_REMIND = "remind"

        /** A new hold of [holdMinutes] on [reviewId]: its looks replace any queued for an earlier one. */
        fun schedule(
            context: Context,
            reviewId: String,
            packageName: String,
            appName: String,
            holdMinutes: Int,
        ) {
            val account = Session.emailOn(context) ?: return
            val reminder = holdMinutes - 10L
            val work = WorkManager.getInstance(context)
            listOf(10L, 25L, reminder, holdMinutes + 15L).forEach { minutes ->
                val look =
                    OneTimeWorkRequestBuilder<HoldCheck>()
                        .setInitialDelay(minutes, TimeUnit.MINUTES)
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                        .setInputData(
                            workDataOf(
                                KEY_REVIEW to reviewId,
                                KEY_PACKAGE to packageName,
                                KEY_APP to appName,
                                KEY_ACCOUNT to account,
                                KEY_REMIND to (minutes == reminder),
                            ),
                        ).addTag(TAG)
                        .addTag("$TAG:$reviewId")
                        .build()
                work.enqueueUniqueWork("$TAG:$reviewId:$minutes", ExistingWorkPolicy.REPLACE, look)
            }
        }

        /** Given up or reported: nothing left to look for. */
        fun cancel(
            context: Context,
            reviewId: String,
        ) {
            WorkManager.getInstance(context).cancelAllWorkByTag("$TAG:$reviewId")
        }

        /** On sign-out. */
        fun cancelAll(context: Context) {
            WorkManager.getInstance(context).cancelAllWorkByTag(TAG)
        }
    }
}
