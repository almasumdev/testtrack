package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.eazyverse.testtrack.MainActivity
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.FeedbackStore
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.Telemetry
import com.eazyverse.testtrack.data.UsageRepo
import com.eazyverse.testtrack.data.VisitCameraService
import com.eazyverse.testtrack.domain.FeedbackPage
import com.eazyverse.testtrack.domain.FeedbackPageSigns
import com.eazyverse.testtrack.domain.RoundMachine
import com.eazyverse.testtrack.domain.feedbackPage
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The crew's private feedback in one run: each app's Play page in turn, with a camera floating over
 * it. The member writes and posts on Play, taps the camera, and the next page opens by itself. One
 * screen-share yes covers the whole run, and one app on its own is a run with one stop.
 *
 * Only a picture moves the run on; there is no skip. It ends after the last app, on Stop, when the
 * screen goes off or sharing stops, and when TestTrack is in front again; [end] then says how it
 * went. App-wide, like the night's round, since TestTrack is behind Play nearly all the time.
 */
object FeedbackRun {
    /** What the control over Play shows; null with no run. */
    var state by mutableStateOf<FeedbackDockState?>(null)
        private set

    /** How the last run ended, for the closing page, until [clearEnd]. */
    var end by mutableStateOf<FeedbackEnd?>(null)
        private set

    /** Up, from Android's yes to its end. A night's round does not start meanwhile, nor the other way. */
    val running: Boolean get() = run != null

    private const val PLAY = "com.android.vending"
    private const val POLL_MS = 600L

    private const val CAMERA_WAIT_MS = 6_000L

    /** From hiding the control to taking the frame. */
    private const val SETTLE_MS = 350L
    private const val SAVED_MS = 5_000L

    /** How far before a page was opened the phone's record is read, for Play already in front. */
    private const val LOOK_BACK_MS = 10 * 60_000L

    private class Run(
        val app: Context,
        val stops: List<FeedbackStop>,
    ) {
        /** The next app still to be taken. */
        var index = 0

        /** The one on screen: [index], or an earlier one being taken again. */
        var shown = 0
        var again = false
        var lastSaved = -1
        val taken = LinkedHashSet<String>()

        /** When the page on screen was opened: since boot, and by the clock for the phone's record. */
        var openedAt = SystemClock.elapsedRealtime()
        var openedClock = System.currentTimeMillis()

        /** Whether the page on screen has been seen in front. */
        var seen = false

        /** For the page on screen, see [FeedbackPageSigns]. */
        var first = true
        var secondTry = false

        var window: FeedbackDockWindow? = null
        var front: Job? = null
        var camera: Job? = null
        var shot: Job? = null
        var strip: Job? = null
    }

    private var run: Run? = null

    /** Something that breaks ends the run, rather than leaving a camera that does nothing. */
    private val broke =
        CoroutineExceptionHandler { _, e ->
            Telemetry.broke("feedback_run", e)
            finish()
        }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + broke)

    /**
     * Starts a run with the screen-share yes, [code] and [data]. Not while a night's round runs, and
     * never without "Display over other apps", which is where the camera is.
     */
    fun start(
        context: Context,
        stops: List<FeedbackStop>,
        code: Int,
        data: Intent,
    ) {
        val app = context.applicationContext
        if (run != null || stops.isEmpty()) return
        if (NightRound.busy || !Settings.canDrawOverlays(app)) {
            end = ended(stops, emptySet(), failed = true)
            return
        }
        // Each crew's last stopped-on app goes to the very end: a run over two crews must not stop
        // at the first one's on its way to the second.
        val account = Session.emailOn(app)
        val ordered = stops.distinctBy { it.seatId }.sortedBy { FeedbackStore.stopped(app, account, it.crewId) == it.seatId }
        val now = Run(app, ordered)
        run = now
        end = null
        state = FeedbackDockState(now.stops.first(), 1, now.stops.size, FeedbackDockPhase.OPENING)
        // Only the resume that follows this yes is TestTrack's own; a later one is a way back.
        OwnResume.yes()
        listen(app)
        // After that resume, as the night's round starts.
        Handler(Looper.getMainLooper()).post { begin(now, code, data) }
    }

    private fun begin(
        now: Run,
        code: Int,
        data: Intent,
    ) {
        if (run !== now) return
        VisitCameraService.onTaskRemovedHook = { closed() }
        // The control first: a camera service stopped before it is in the foreground crashes.
        val window = FeedbackDockWindow(now.app)
        if (!window.show()) return finish(failed = true)
        now.window = window
        val up =
            runCatching { VisitCameraService.start(now.app, code, data, R.string.sys_feedback_camera_notification) }
                .onFailure { Telemetry.broke("feedback_camera_start", it) }
                .isSuccess
        if (!up) return finish(failed = true)
        now.camera =
            scope.launch {
                val came = withTimeoutOrNull(CAMERA_WAIT_MS) { VisitCameraService.on.first { it } } != null
                // Then until sharing is stopped (from the status bar, or by a lock).
                if (came) VisitCameraService.on.first { !it }
                finish(failed = !came)
            }
        open(now, 0)
    }

    /** The app on screen now, on its Play page. */
    private fun open(
        now: Run,
        index: Int,
        secondTry: Boolean = false,
    ) {
        val stop = now.stops[index]
        // No watcher yet: the run's first page.
        now.first = now.front == null
        now.secondTry = secondTry
        now.shown = index
        now.seen = false
        now.openedAt = SystemClock.elapsedRealtime()
        now.openedClock = System.currentTimeMillis()
        state =
            FeedbackDockState(
                stop,
                index + 1,
                now.stops.size,
                FeedbackDockPhase.OPENING,
                saved = state?.saved,
                again = now.again,
            )
        openPage(now.app, stop.packageName)
        now.front?.cancel()
        now.front = scope.launch { watch(now) }
    }

    private fun openPage(
        context: Context,
        packageName: String,
    ) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName"))
                    .setPackage(PLAY)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { Telemetry.broke("feedback_open_play", it) }
    }

    /** Whether the page asked for is on screen, over and over: the camera works only then. */
    private suspend fun watch(now: Run) {
        while (run === now) {
            delay(POLL_MS)
            if (state?.phase == FeedbackDockPhase.TAKING) continue
            val page = look(now)
            val on = VisitCameraService.on.value
            if (page == FeedbackPage.READY && on && !now.seen) {
                now.seen = true
                // On screen now: if the run is stopped here, this app comes last next time.
                if (!now.again) keepStopped(now, now.stops[now.shown].crewId, now.stops[now.shown].seatId)
            }
            val phase =
                when (page) {
                    FeedbackPage.READY -> if (on) FeedbackDockPhase.READY else FeedbackDockPhase.OPENING
                    FeedbackPage.OPENING -> FeedbackDockPhase.OPENING
                    FeedbackPage.AWAY -> FeedbackDockPhase.AWAY
                }
            state?.let { if (it.phase != FeedbackDockPhase.TAKING && it.phase != phase) state = it.copy(phase = phase) }
        }
    }

    private suspend fun look(now: Run): FeedbackPage {
        val play = UsageRepo.front(now.app, PLAY, now.openedClock, LOOK_BACK_MS)
        return feedbackPage(
            FeedbackPageSigns(
                access = play.access,
                playInFront = play.front,
                resumedAt = play.resumedAt,
                askedAt = now.openedClock,
                now = System.currentTimeMillis(),
                sinceAskedMs = SystemClock.elapsedRealtime() - now.openedAt,
                seen = now.seen,
                first = now.first,
                secondTry = now.secondTry,
            ),
        )
    }

    /** The camera was tapped. Only when it is ready, so a second tap does nothing. */
    fun take() {
        val now = run ?: return
        val shown = state?.takeIf { it.phase == FeedbackDockPhase.READY } ?: return
        now.strip?.cancel()
        state = shown.copy(phase = FeedbackDockPhase.TAKING, saved = null, noPicture = false)
        now.shot =
            scope.launch {
                if (look(now) != FeedbackPage.READY) {
                    state = state?.copy(phase = FeedbackDockPhase.AWAY)
                    return@launch
                }
                val file =
                    try {
                        VisitCameraService.shoot(SETTLE_MS, hide = { now.window?.hideForPicture(true) }) {
                            FeedbackStore.save(now.app, it)
                        }
                    } finally {
                        now.window?.hideForPicture(false)
                    }
                if (run !== now) return@launch
                if (file == null) {
                    // Stays on this app.
                    state = state?.copy(phase = FeedbackDockPhase.READY, noPicture = true)
                    return@launch
                }
                saved(now, Uri.fromFile(file))
            }
    }

    /** [picture] is the app on screen's: it goes to the queue, and the run moves on. */
    private fun saved(
        now: Run,
        picture: Uri,
    ) {
        val stop = now.stops[now.shown]
        CrewFeedbackUploads.replace(now.app, stop.seatId, stop.label, picture)
        now.taken += stop.seatId
        now.lastSaved = now.shown
        if (now.again) {
            // Back to where the run was.
            now.again = false
        } else {
            now.index = now.shown + 1
            if (now.index >= now.stops.size) return finish()
        }
        state = state?.copy(saved = FeedbackSaved(stop.label, picture))
        now.strip =
            scope.launch {
                delay(SAVED_MS)
                state = state?.copy(saved = null)
            }
        open(now, now.index)
    }

    /** Take the last picture again: back to its page, then on from where the run was. */
    fun takeAgain() {
        val now = run ?: return
        val shown = state ?: return
        if (shown.phase == FeedbackDockPhase.TAKING || shown.saved == null || now.again || now.lastSaved < 0) return
        now.strip?.cancel()
        now.again = true
        state = shown.copy(saved = null)
        open(now, now.lastSaved)
    }

    /** The first picture is kept after all. */
    fun leaveAgain() {
        val now = run ?: return
        if (!now.again || state?.phase == FeedbackDockPhase.TAKING) return
        now.again = false
        open(now, now.index)
    }

    /** Away from Play: the page on screen is opened again. */
    fun reopen() {
        val now = run ?: return
        val phase = state?.phase
        if (phase == FeedbackDockPhase.TAKING) return
        open(now, now.shown, secondTry = !now.seen && phase == FeedbackDockPhase.AWAY)
    }

    fun stop() = finish()

    fun clearEnd() {
        end = null
    }

    /** The account went: the run goes with it, with nothing to show. */
    internal fun signedOut() {
        finish(toFront = false)
        end = null
    }

    /** TestTrack was swiped away: the control and the camera go with it. */
    private fun closed() {
        finish(toFront = false)
        end = null
    }

    fun languageChanged() {
        run?.window?.languageChanged()
    }

    /**
     * Ends the run, once. TestTrack comes to the front unless it is there already, or gone. [failed]
     * is a run that never got going, which the member is told.
     */
    private fun finish(
        toFront: Boolean = true,
        failed: Boolean = false,
    ) {
        val now = run ?: return
        run = null
        now.front?.cancel()
        now.camera?.cancel()
        now.shot?.cancel()
        now.strip?.cancel()
        now.window?.hide()
        state = null
        unlisten(now.app)
        VisitCameraService.onTaskRemovedHook = null
        VisitCameraService.stop(now.app)
        val cut = now.taken.size < now.stops.size
        if (!cut) {
            now.stops
                .map { it.crewId }
                .distinct()
                .forEach { keepStopped(now, it, null) }
        }
        end = ended(now.stops, now.taken.toSet(), failed)
        if (toFront) MainActivity.bringForward(now.app)
    }

    private fun ended(
        stops: List<FeedbackStop>,
        taken: Set<String>,
        failed: Boolean,
    ) = FeedbackEnd(stops.first().crewId, stops, taken, cut = taken.size < stops.size, failed = failed)

    private fun keepStopped(
        now: Run,
        crewId: String,
        seatId: String?,
    ) = FeedbackStore.keepStopped(now.app, Session.emailOn(now.app), crewId, seatId)

    /** TestTrack's own screen resumed: after the run's start, that is the member coming back. */
    private fun returned() {
        val now = run ?: return
        // Always asked, so the yes is used up by the first resume after it.
        if (OwnResume.take() && !now.seen) return
        // TestTrack settling while Play starts is not the member coming back.
        if (!RoundMachine.resumeIsReturn(now.seen, SystemClock.elapsedRealtime() - now.openedAt)) return
        finish(toFront = false)
    }

    private val resumes =
        object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                if (activity is MainActivity) returned()
            }

            override fun onActivityCreated(
                activity: Activity,
                savedInstanceState: Bundle?,
            ) = Unit

            override fun onActivityStarted(activity: Activity) = Unit

            override fun onActivityPaused(activity: Activity) = Unit

            override fun onActivityStopped(activity: Activity) = Unit

            override fun onActivitySaveInstanceState(
                activity: Activity,
                outState: Bundle,
            ) = Unit

            override fun onActivityDestroyed(activity: Activity) = Unit
        }

    /** A screen that goes off is a phone about to lock, which sharing does not survive. */
    private val screenOff =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) = finish()
        }

    private fun listen(app: Context) {
        (app as? Application)?.registerActivityLifecycleCallbacks(resumes)
        ContextCompat.registerReceiver(app, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun unlisten(app: Context) {
        (app as? Application)?.unregisterActivityLifecycleCallbacks(resumes)
        runCatching { app.unregisterReceiver(screenOff) }
    }
}
