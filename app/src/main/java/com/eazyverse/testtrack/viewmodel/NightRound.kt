package com.eazyverse.testtrack.viewmodel

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import com.eazyverse.testtrack.data.RoundStore
import com.eazyverse.testtrack.data.Telemetry
import com.eazyverse.testtrack.data.UsageRepo
import com.eazyverse.testtrack.data.VisitCameraService
import com.eazyverse.testtrack.data.VisitProgress
import com.eazyverse.testtrack.domain.RoundMachine
import com.eazyverse.testtrack.domain.RoundRules
import com.eazyverse.testtrack.domain.StopEnd
import com.eazyverse.testtrack.domain.StopResult
import com.eazyverse.testtrack.ui.DockPhase
import com.eazyverse.testtrack.ui.Snack
import com.eazyverse.testtrack.ui.SnackTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tonight's round: the apps to open, the one on screen now, and how each ended.
 *
 * App-wide rather than the Crew screen's, because most of a round happens with TestTrack behind
 * somebody else's app. With "display over other apps" allowed, the testing control floats over
 * each app with its twenty seconds, its sign-in and one button; a counted app is recorded and the
 * next opens by itself, without a trip back to TestTrack. One app opened on its own does not leave
 * by itself: its button goes back to TestTrack. Without the control, a round is the old one: open,
 * come back, and the next opens on its own.
 *
 * One driver runs the apps one after another ([runStop]), each through phases with time limits,
 * so every app ends with a [StopResult] and the round always moves on. Something that breaks in
 * one app ends that app, not the round. Each app's time is kept for tonight ([VisitProgress]), so
 * a second go carries on where the first stopped.
 *
 * Every step is written to [RoundStore], so Android closing TestTrack mid-visit loses nothing: the
 * next time TestTrack comes to the front, the app that was on screen is measured and recorded.
 *
 * The proof is two things. The phone's own usage record of the app in front for ten seconds, which
 * the server holds to its floor; and a picture of the app taken by [VisitCameraService] while it is
 * on screen. The visit is recorded first and the picture follows through the picture queue.
 */
object NightRound {
    /**
     * Each app is open for twenty seconds. It counts with ten of them really in front, the
     * server's floor, and its picture is taken at a moment picked at random between the two.
     */
    const val VISIT_MS = 20_000L
    const val COUNT_MS = 10_000L

    /** What started the round, kept so a failure the driver did not catch can still end it. */
    private var home: Context? = null

    private val broke =
        CoroutineExceptionHandler { _, e ->
            Telemetry.broke("night_round", e)
            val app = home ?: return@CoroutineExceptionHandler
            val label = live?.stop?.label
            finish(app, label?.let { Snack(stopLine(StopResult(it, StopEnd.BROKE)).orEmpty(), SnackTone.ERROR) }, back = true)
        }

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + broke)
    internal var round: RoundStore.Round? = null
    internal var window: VisitDockWindow? = null
        private set

    /** The app running now. */
    internal var live: StopRun? = null
        private set
    private var driver: Job? = null
    private var restoring: Job? = null

    /** Whether this round takes pictures. */
    internal var pictures = false
        private set

    /** Said on the Crew page the next time it is in front: the round's last word. */
    private var pendingSay: Snack? = null

    /** TestTrack came back during an app: where the line goes once that app is done. */
    private var cutSay: ((Snack?) -> Unit)? = null

    /** The round stops after the app in hand, even without the control: Cancel run, or TestTrack closed. */
    private var stopAfter = false

    /** Wakes the driver at once when the tester asks something, rather than at its next tick. */
    private val wake = Channel<Unit>(Channel.CONFLATED)

    /**
     * Without the control there is no window over the app to keep the screen on, so the round holds
     * the screen itself while it runs, and lets go when it ends.
     */
    private var awake: PowerManager.WakeLock? = null

    /** One app opened on its own (not Open all): once it counts it stays up till the tester goes back. */
    internal val single get() = round?.stops?.size == 1

    fun canFloat(context: Context): Boolean = Settings.canDrawOverlays(context)

    /** A round under way, or one still being recorded: the feedback run does not start over it. */
    internal val busy: Boolean get() = driver?.isActive == true || restoring?.isActive == true

    /**
     * Starts a round. [float] puts the testing control over each app; [pictures] is a round whose
     * camera is on, started by the Crew page with tonight's screen-share consent.
     */
    fun start(
        context: Context,
        stops: List<RoundStore.Stop>,
        float: Boolean,
        pictures: Boolean = false,
    ) {
        // The feedback run has the camera and the screen: never both.
        if (stops.isEmpty() || FeedbackRun.running) return
        val app = context.applicationContext
        // A restore still recording the last round's app must not run beside this one.
        restoring?.cancel()
        end(app, camera = !pictures)
        home = app
        NightRoundSignIn.clear()
        this.pictures = pictures
        val at = System.currentTimeMillis()
        round = RoundStore.Round(stops, 0, at, pictures = pictures, startedAt = at)
        RoundStore.save(app, round)
        if (float && canFloat(app)) window = VisitDockWindow(app, onCancelRun = { cancelRun(app) }, onPlayPause = { playPause(app) })
        // Told when TestTrack is closed (swiped away), so the round does not outlive it.
        RoundGuardService.start(app)
        // The guard service may be stopped by Android while TestTrack idles; the camera one is foreground.
        VisitCameraService.onTaskRemovedHook = { onAppClosed(it) }
        drive(app)
    }

    /** The driver: each app to its result, one after another, until the round ends. */
    private fun drive(context: Context) {
        driver?.cancel()
        driver =
            scope.launch {
                var streak = 0
                var notSaved = 0
                // What the last app's result says if the round is cancelled before the next one opens.
                var between: Snack? = null
                while (true) {
                    val now = round ?: return@launch
                    // Cancel run or a closed TestTrack between two apps: nothing more is opened.
                    if (stopAfter) return@launch finish(context, between, back = false)
                    val stop = now.current ?: return@launch finish(context, lastLine(now), back = true)
                    // Past midnight the round's nights are the old one's: stop here, and open the round again.
                    if (newNightFor(stop, now.startedAt)) return@launch finish(context, Snack(NEW_NIGHT_LINE), back = true)
                    if (stop.own) return@launch finishWithOwn(context, now, stop)
                    if (!UsageRepo.hasAccess(context)) return@launch finish(context, Snack(USAGE_OFF_LINE, SnackTone.ERROR), back = true)
                    val run = newRun(context, stop, pictures)
                    // Asked to stop while the usage was read: `live` was still the last app, which was already recorded.
                    if (stopAfter) return@launch finish(context, between, back = false)
                    live = run
                    round = now.copy(since = run.entry.firstSince)
                    RoundStore.save(context, round)
                    dropWindowIfDenied(context)
                    window?.show()
                    if (window != null) NightRoundSignIn.read(scope, stop, ::publish)
                    val result =
                        try {
                            runStop(context, run)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Telemetry.broke("night_round_stop", e)
                            StopResult(stop.label, StopEnd.BROKE, ms = run.ranMs)
                        } finally {
                            run.shooting?.cancel()
                        }
                    if (result.end != StopEnd.COUNTED) run.shot?.delete()
                    val after = (round ?: return@launch).let { it.copy(ended = it.ended + RoundStore.Ended.of(result, it.index)) }
                    round = after
                    RoundStore.save(context, after)
                    if (holds(run) && result.end in HELD && run.endLine == null) hold(context, run)
                    streak = if (result.end == StopEnd.NOT_OPENED) streak + 1 else 0
                    notSaved = if (result.end == StopEnd.NOT_SAVED) notSaved + 1 else 0
                    endAfter(run, result, after, streak, notSaved, stopAfter)?.let { return@launch finish(context, it.line, it.back) }
                    between = cutLine(stop, result, after, after.crewLeft)
                    moveOn(context, after)
                }
            }
    }

    /**
     * The round's last stop is the member's own app: the control goes, TestTrack only opens the app
     * (counted on the phone, nothing sent) and the round ends with its closing line. TestTrack is
     * not brought forward, so the app stays up for the member to come back from on their own.
     */
    private fun finishWithOwn(
        context: Context,
        now: RoundStore.Round,
        stop: RoundStore.Stop,
    ) {
        window?.hide()
        val result = openOwn(context, stop)
        val after = now.copy(ended = now.ended + RoundStore.Ended.of(result, now.index))
        round = after
        RoundStore.save(context, after)
        finish(context, lastLine(after), back = false)
    }

    /** On to the next app. A page TestTrack came back to hears nothing, and reloads. */
    private fun moveOn(
        context: Context,
        after: RoundStore.Round,
    ) {
        cutSay?.let {
            cutSay = null
            it(null)
        }
        round = after.copy(index = after.index + 1)
        RoundStore.save(context, round)
    }

    /** Ends the round and says [line]: to the page TestTrack came back to, or the next time it is in front. */
    private fun finish(
        context: Context,
        line: Snack?,
        back: Boolean,
    ) {
        val say = cutSay
        end(context)
        if (say != null) {
            say(line)
            return
        }
        pendingSay = line
        if (back) bringBack(context)
    }

    /** The control over the app being tested speaks the app's language too. */
    fun languageChanged() {
        window?.languageChanged()
    }

    internal fun publish() {
        val now = round ?: return
        val run = live ?: return
        val picture =
            when {
                run.shot != null -> true
                run.shotFailed -> false
                else -> null
            }
        val takesPicture = pictures && run.stop.pictured
        window?.state(
            NightRoundSignIn.on(run.stop),
            now.crewIndex,
            now.crewTotal,
            run.shownMs,
            run.paused,
            picture,
            single,
            run.running,
            run.phase,
            held = run.holding,
            takesPicture = takesPicture,
        )
        window?.keepScreenOn(!run.holding)
        if (window == null) {
            // Held with no window to keep the screen on: let go, so the phone can sleep.
            if (run.holding) awake?.takeIf { it.isHeld }?.release() else home?.let(::keepAwake)
        }
    }

    internal fun poke() {
        wake.trySend(Unit)
    }

    /** Waits [ms], or less when the tester asks something. */
    internal suspend fun nap(ms: Long) {
        withTimeoutOrNull(ms) { wake.receive() }
    }

    /** Display over other apps was turned off mid-round: the control goes, and the round goes on without it. */
    internal fun dropWindowIfDenied(context: Context) {
        if (window == null || canFloat(context)) return
        window?.hide()
        window = null
    }

    /**
     * The control's one button. Away, it opens the app again. A lone app that has counted goes back
     * to TestTrack. Otherwise it holds or releases the move to the next app; the clock goes on.
     */
    private fun playPause(context: Context) {
        val run = live ?: return
        when {
            run.phase == DockPhase.AWAY -> run.openAsked = true
            single && run.timeUp -> {
                // A picture-only redo waits for its picture before it can be left.
                if (run.holding || !run.pictureOnly) bringBack(context)
                return
            }
            run.holding && !single -> run.paused = false
            else -> run.paused = !run.paused
        }
        publish()
        poke()
    }

    private fun skip() {
        val run = live ?: return
        if (run.phase == DockPhase.SAVING || run.holding) return
        run.skipAsked = true
        poke()
    }

    /**
     * The control's Cancel run: the same as coming back to TestTrack. A visit past ten seconds is
     * saved, tonight's progress is kept, the control goes and the round ends there; the closing
     * line reaches the Crew page as soon as TestTrack is in front.
     */
    private fun cancelRun(context: Context) {
        val run = live
        if (driver?.isActive != true || run == null) return finish(context, null, back = true)
        stopAfter = true
        run.cut = true
        window?.hide()
        poke()
        bringBack(context)
    }

    /**
     * TestTrack was closed (swiped from recents, its task removed). The round stops by itself: the
     * control and the camera go now, a visit past ten seconds is saved as in [cancelRun], and the
     * round's service stops once that is done. TestTrack is not brought forward.
     */
    fun onAppClosed(context: Context) {
        val app = context.applicationContext
        // Both the guard and the camera service report a swipe: the round ends once.
        if (stopAfter || (round == null && driver == null && restoring == null)) return
        val run = live
        if (driver?.isActive != true || run == null) return end(app)
        stopAfter = true
        run.cut = true
        window?.hide()
        if (pictures) VisitCameraService.stop(app)
        poke()
    }

    /**
     * TestTrack is in front again. A running app is cut where it is: what is in hand is recorded and
     * [say] gets the line for the page. A floating round ends there, since its control is not over
     * an app any more; the old round carries on to the next app by itself.
     */
    fun onTestTrackInFront(
        context: Context,
        say: (Snack?) -> Unit,
    ) {
        val app = context.applicationContext
        // Asked first, so the yes is used up by the first resume after it, whatever that resume does.
        val own = OwnResume.take()
        pendingSay?.let {
            pendingSay = null
            say(it)
            return
        }
        // TestTrack's own resume just after the screen-share yes: nobody came back from the app.
        if (own) return
        if (driver?.isActive == true) {
            // A second call for the same resume (two pages listening): the first already cut it.
            val run = live ?: return
            if (run.cut) {
                // Cancel run (or a first call): the line goes to this page as soon as the app is saved.
                if (cutSay == null) cutSay = say
                return
            }
            // TestTrack settling while the app starts is not the tester coming back.
            if (!RoundMachine.resumeIsReturn(run.seen, SystemClock.elapsedRealtime() - run.launchedAt)) return
            cutSay = say
            run.cut = true
            window?.hide()
            poke()
            return
        }
        if (restoring?.isActive == true) return
        val restored = round == null
        val saved = round ?: RoundStore.load(app) ?: return
        restore(app, saved, restored, say)
    }

    /**
     * A round with no driver: the process was closed mid-visit, so it is only on disk now. The app
     * that was on screen is recorded (unless it already was) and the round ends there, saying how
     * it went. Only a round whose driver was lost with the control still up is carried on.
     */
    private fun restore(
        app: Context,
        saved: RoundStore.Round,
        restored: Boolean,
        say: (Snack?) -> Unit,
    ) {
        home = app
        round = saved
        pictures = saved.pictures
        val stop = saved.current ?: return end(app)
        val today = startOfToday()
        val stale = restored && !RoundRules.resumes(saved.pictures, VisitCameraService.on.value, saved.startedAt, today)
        // A round found after the process went is over: what was on screen is recorded, nothing is opened after it.
        val endsHere = window != null || stale || restored
        window?.hide()
        restoring =
            scope.launch {
                // Its result was kept before the process went (it was held on screen): not recorded twice.
                val kept = saved.ended.lastOrNull { it.index == saved.index }
                val (result, endLine) =
                    if (kept != null) {
                        kept.result() to null
                    } else {
                        restoredResult(app, stop, saved, today) ?: return@launch
                    }
                val after = if (kept != null) saved else saved.copy(ended = saved.ended + RoundStore.Ended.of(result, saved.index))
                val current = round
                if (current == null || current.startedAt != saved.startedAt) return@launch
                round = after
                RoundStore.save(app, after)
                val left = after.crewLeft
                val next = after.stops.getOrNull(after.index + 1)
                when {
                    endLine != null -> finishRestore(app, say, endLine)
                    result.end == StopEnd.SHORT -> finishRestore(app, say, shortLine(stop, Outcome.Short(result.ms)))
                    left == 0 -> finishRestore(app, say, lastLine(after))
                    endsHere -> finishRestore(app, say, cutLine(stop, result, after, left))
                    next != null && newNightFor(next, after.startedAt) -> finishRestore(app, say, Snack(NEW_NIGHT_LINE))
                    else -> {
                        round = after.copy(index = after.index + 1)
                        RoundStore.save(app, round)
                        say(null)
                        drive(app)
                    }
                }
            }
    }

    private fun finishRestore(
        app: Context,
        say: (Snack?) -> Unit,
        line: Snack?,
    ) {
        end(app)
        say(line)
    }

    private fun end(
        context: Context,
        camera: Boolean = true,
    ) {
        driver?.cancel()
        driver = null
        restoring?.cancel()
        restoring = null
        live?.shooting?.cancel()
        live = null
        window?.hide()
        window = null
        cutSay = null
        stopAfter = false
        VisitCameraService.onTaskRemovedHook = null
        RoundGuardService.stop(context)
        awake?.takeIf { it.isHeld }?.release()
        round = null
        RoundStore.save(context, null)
        // Off with the round, so Android's sharing chip goes with it.
        if (camera && pictures) VisitCameraService.stop(context)
        if (camera) pictures = false
    }

    /**
     * Holds the screen on for a visit and a little over, timed, so a round that never ends properly
     * cannot keep it on for good. Taken again each time the round publishes.
     */
    @Suppress("DEPRECATION") // The screen-on locks are deprecated for windows, and this round has none.
    private fun keepAwake(context: Context) {
        val lock =
            awake ?: (context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK, "TestTrack:round")
                .apply { setReferenceCounted(false) }
                .also { awake = it }
        lock.acquire(VISIT_MS + AWAKE_SLACK_MS)
    }

    /** Past a visit's twenty seconds: the recording and the next app's opening. */
    private const val AWAKE_SLACK_MS = 15_000L

    /** Results that may be held on screen once recorded. */
    private val HELD = setOf(StopEnd.COUNTED, StopEnd.COUNTED_NO_PICTURE, StopEnd.REFUSED)
}
