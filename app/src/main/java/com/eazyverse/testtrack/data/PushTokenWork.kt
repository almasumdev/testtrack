package com.eazyverse.testtrack.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiError
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * This phone's push token on its way to our server, with a connection, until the server has it.
 * Without this a failed send leaves the phone unreachable until the app is next opened.
 */
class PushTokenWork(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        if (Session.emailOn(context) == null) return Result.success()
        return try {
            if (ApiAuth.ensure(context)) PushRepo.sendToken()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            // Refused for good is not worth asking again. A lapsed session or a busy server is.
            if (e.status >= 500 || e.isAuth || e.status == TOO_MANY) Result.retry() else Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "push_token"
        private const val TOO_MANY = 429
        private const val FIRST_WAIT_SECONDS = 30L

        /** One at a time, the newest replacing any still waiting. Nothing to do signed out. */
        fun enqueue(context: Context) {
            if (Session.emailOn(context) == null) return
            val work =
                OneTimeWorkRequestBuilder<PushTokenWork>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, FIRST_WAIT_SECONDS, TimeUnit.SECONDS)
                    .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, work)
        }

        /** On sign-out. */
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
