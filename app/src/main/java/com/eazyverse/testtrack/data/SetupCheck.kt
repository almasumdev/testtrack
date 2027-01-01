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
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiVolunteerSetup
import com.eazyverse.testtrack.net.SetupInstallIn
import com.eazyverse.testtrack.net.VolunteerCheckIn
import com.eazyverse.testtrack.net.checkVolunteerSetup
import com.eazyverse.testtrack.net.volunteerSetup
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Which of [apps], a seat and its package each, are on this phone, as the server's check takes them. Read afresh. */
suspend fun setupInstalls(
    context: Context,
    apps: List<Pair<String, String>>,
): List<SetupInstallIn> {
    InstalledApps.reread(context, apps.map { it.second })
    return apps.mapNotNull { (seat, pkg) ->
        val here = InstalledApps.read(context, pkg)
        if (here.installed) SetupInstallIn(seat, here.installer.orEmpty(), here.versionCode) else null
    }
}

/**
 * Looking at a volunteer setup with TestTrack closed.
 *
 * Somebody who starts the last install in Play may never come back to TestTrack before the time is
 * up, so a few one-off looks are queued once the setup is known here. Each says what is on the phone; once
 * everything is in, the server confirms the volunteer and tells them itself.
 */
class SetupCheck(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val id = inputData.getString(KEY_SETUP) ?: return Result.success()
        // Signed out, or into another account: not this one's to say any more.
        // The same member under a new address still counts. See [AccountRekey].
        val asked = inputData.getString(KEY_ACCOUNT) ?: return Result.success()
        if (Session.emailOn(context) != AccountRekey.nowCalled(context, asked)) return Result.success()
        val phone = Device.fingerprint(context) ?: return Result.success()
        if (!runCatching { ApiAuth.ensure(context) }.getOrDefault(false)) return Result.retry()
        return try {
            val setup = Api.volunteerSetup(id)
            if (setup.state == "open") {
                val here = setupInstalls(context, setup.apps.map { it.seatId to it.packageName })
                val after = Api.checkVolunteerSetup(id, VolunteerCheckIn(phone, here))
                if (after.state != "open") cancel(context, id)
            } else {
                cancel(context, id)
            }
            Result.success()
        } catch (e: ApiError) {
            // A 4xx is the server past this, or refusing for good: nothing to say again.
            if (e.status >= 500) Result.retry() else Result.success()
        } catch (_: IOException) {
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "setup_check"
        private const val KEY_SETUP = "setup"
        private const val KEY_ACCOUNT = "account"

        /**
         * The looks at a setup with [minutes] left, by name, and in how many minutes each is: the last two
         * sit just before the end and just after it. A name stays the same however much time is left, so
         * the same look is never queued twice.
         */
        internal fun looks(minutes: Long): Map<String, Long> =
            (
                listOf(10L, 25L, 60L, 120L, 240L).filter { it < minutes - 15 }.associateBy { "$it" } +
                    mapOf("before" to minutes - 10, "after" to minutes + 10)
            ).filterValues { it > 0 }

        /** [setup] is open on this phone: its looks, spread over the time it has. The ones still due stay as they are. */
        fun schedule(
            context: Context,
            setup: ApiVolunteerSetup,
        ) {
            val account = Session.emailOn(context) ?: return
            val work = WorkManager.getInstance(context)
            looks(TimeUnit.MILLISECONDS.toMinutes(setup.remainingMs)).forEach { (name, minutes) ->
                val look =
                    OneTimeWorkRequestBuilder<SetupCheck>()
                        .setInitialDelay(minutes, TimeUnit.MINUTES)
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                        .setInputData(workDataOf(KEY_SETUP to setup.id, KEY_ACCOUNT to account))
                        .addTag(TAG)
                        .addTag("$TAG:${setup.id}")
                        .build()
                work.enqueueUniqueWork("$TAG:${setup.id}:$name", ExistingWorkPolicy.KEEP, look)
            }
        }

        /** Over: nothing left to look for. */
        fun cancel(
            context: Context,
            setupId: String,
        ) {
            WorkManager.getInstance(context).cancelAllWorkByTag("$TAG:$setupId")
        }

        /** On sign-out. */
        fun cancelAll(context: Context) {
            WorkManager.getInstance(context).cancelAllWorkByTag(TAG)
        }
    }
}
