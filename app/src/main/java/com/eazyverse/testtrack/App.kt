package com.eazyverse.testtrack

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.eazyverse.testtrack.data.AppLanguage
import com.eazyverse.testtrack.data.AppUpdateService
import com.eazyverse.testtrack.data.EmulatorGate
import com.eazyverse.testtrack.data.InstallInvite
import com.eazyverse.testtrack.data.ProofStore
import com.eazyverse.testtrack.data.Telemetry
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.ui.Snacks
import com.eazyverse.testtrack.viewmodel.CrewFeedbackUploads
import com.eazyverse.testtrack.viewmodel.FeedbackRun
import com.eazyverse.testtrack.viewmodel.NightRound
import com.eazyverse.testtrack.viewmodel.ReviewMoment
import com.eazyverse.testtrack.viewmodel.ThemeChoice

/**
 * Process start, which is not the same thing as the app being opened.
 *
 * TestTrack's process comes up without [MainActivity] more often than most apps: a reminder wakes
 * the worker, and the capture service is started from a round the tester has already walked away
 * from. Anything that has to be true for the whole process belongs here rather than on a screen.
 *
 * [AppUpdateService.init] is here for the same reason it is in the app this was ported from: it
 * reads the running build, and everything the gate decides is measured against that number.
 * [Session] is not, deliberately: it is loaded synchronously in `onCreate` so the first screen
 * resolves before anything is composed, and it needs to stay in the activity for that.
 */
class App : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLanguage.wrap(base))
        // The words go in here, ahead of everything that can ask for them: content providers,
        // services, workers and receivers are all made after this.
        AppLanguage.install(base)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The phone's language may have changed.
        AppLanguage.install(this)
    }

    override fun onCreate() {
        super.onCreate()
        AppLanguage.onChanged = { context ->
            Snacks.clear()
            AppLanguage.renameChannels(context)
            NightRound.languageChanged()
            FeedbackRun.languageChanged()
        }
        AppLanguage.handOver(this)
        AppUpdateService.init(this)
        Telemetry.init(this)
        EmulatorGate.init(this)
        ReviewMoment.onSessionStart(this)
        ThemeChoice.init(this)
        // Our own session, before any screen asks. Android brings a killed app back on the page it
        // was on, and a page reached that way (Ask for feedback, say) found nobody signed in.
        ApiSession.load(this)
        // Feedback pictures still unsent when the process last ended go again.
        runCatching { CrewFeedbackUploads.resume(this) }.onFailure { Telemetry.broke("feedback_resume", it) }
        // The friend's invite code Play kept from the install, read now so a late sign-in has it.
        InstallInvite.warm(this)
        // Screenshot copies a review no longer refers to, off the main thread. And what the how-to
        // video's popup and tiles remembered: they are gone, so the file goes too.
        Thread {
            // A language changed while the app was not running leaves the old channel names.
            runCatching { AppLanguage.renameChannels(this) }
            runCatching { ProofStore.sweep(this) }
            runCatching { deleteSharedPreferences(LEGACY_HOWTO) }
        }.start()
    }

    private companion object {
        /** Kept by the how-to video up to 2.8.1. */
        const val LEGACY_HOWTO = "testtrack.howto"
    }
}
