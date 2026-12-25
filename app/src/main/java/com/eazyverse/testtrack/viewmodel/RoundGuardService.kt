package com.eazyverse.testtrack.viewmodel

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.eazyverse.testtrack.data.AppLanguage
import com.eazyverse.testtrack.data.Telemetry

/**
 * Lives as long as a crew round and does one job: hear that TestTrack was closed.
 *
 * The round runs in the app's process, with the testing control floating over somebody else's
 * app, so nothing else is told when TestTrack is swiped away from recents. A started service is,
 * through [onTaskRemoved] (it is kept on `stopWithTask` false in the manifest). It then ends the
 * round the way Cancel run does, without bringing TestTrack forward, and goes itself. It shows
 * nothing and is not a foreground service.
 */
class RoundGuardService : Service() {
    private val handler = Handler(Looper.getMainLooper())

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int = START_NOT_STICKY

    override fun onTaskRemoved(rootIntent: Intent?) {
        runCatching { NightRound.onAppClosed(this) }.onFailure { Telemetry.broke("round_guard_closed", it) }
        // The round stops this service when it has saved what it had; this is only if it never does.
        handler.postDelayed({ stopSelf() }, GIVE_UP_MS)
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        /** Longest the process is kept after TestTrack closes, for the last visit to be sent. */
        private const val GIVE_UP_MS = 45_000L

        /** Up with the round. Never throws: without it a round still runs, it just outlives a closed app. */
        fun start(context: Context) {
            runCatching { context.startService(Intent(context, RoundGuardService::class.java)) }
                .onFailure { Telemetry.broke("round_guard_start", it) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, RoundGuardService::class.java)) }
        }
    }
}
