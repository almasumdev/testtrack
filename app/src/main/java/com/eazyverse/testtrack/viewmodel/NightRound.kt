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
import java.time.LocalDate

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
        if (stops.isEmpty()) return
        val app = context.applicationContext
        // A restore still recording the last round's app must not run beside this one.
        restoring?.cancel()
        end(app, camera = false)
        home = app
        this.pictures = pictures
        val at = System.currentTimeMillis()
        round = RoundStore.Round(stops, 0, at, pictures = pictures, startedAt = at)
        RoundStore.save(app, round)
        if (float && canFloat(app)) window = VisitDockWindow(app, onSkip = ::skip, onPlayPause = { playPause(app) })
        drive(app)
    }

    /** The driver: each app to its result, one after another, until the round ends. */
    private fun drive(context: Context) {
        driver?.cancel()
        driver =
            scope.launch {
                var streak = 0
                while (true) {
                    val now = round ?: return@launch
                    val stop = now.current ?: return@launch finish(context, lastLine(now), back = true)
                    // Past midnight the round's nights are the old one's: stop here, and open the round again.
                    if (newNightFor(stop, now.startedAt)) return@launch finish(context, Snack(NEW_NIGHT_LINE), back = true)
                    if (!UsageRepo.hasAccess(context)) return@launch finish(context, Snack(USAGE_OFF_LINE, SnackTone.ERROR), back = true)
                    val run = newRun(context, stop)
                    live = run
                    round = now.copy(since = run.entry.firstSince)
                    RoundStore.save(context, round)
                    dropWindowIfDenied(context)
                    window?.show()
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
                    val after = (round ?: return@launch).let { it.copy(ended = it.ended + RoundStore.Ended.of(result, it.index)) }
                    round = after
                    RoundStore.save(context, after)
                    if (holds(run) && result.end in HELD && run.endLine == null) hold(context, run)
                    streak = if (result.end == StopEnd.NOT_OPENED) streak + 1 else 0
                    endAfter(run, result, after, streak)?.let { return@launch finish(context, it.line, it.back) }
                    moveOn(context, after)
                }
            }
    }

    private class End(
        val line: Snack?,
        val back: Boolean,
    )

    /** Whether the round ends after [run], and with what; null when it goes on. */
    private fun endAfter(
        run: StopRun,
        result: StopResult,
        after: RoundStore.Round,
        streak: Int,
    ): End? {
        val left = after.stops.size - after.index - 1
        run.endLine?.let { return End(it, back = !run.cut) }
        if (run.cut) {
            // Without the control, coming back is how the round moves on; with it, the round stops here.
            val goesOn = window == null && left > 0 && result.end in GOES_ON_AFTER_RETURN
            if (!goesOn) return End(cutLine(run.stop, result, after, left), back = false)
            // Past midnight: the next app is another night's, so it is not opened.
            return if (newNightFor(after.stops[after.index + 1], after.startedAt)) End(Snack(NEW_NIGHT_LINE), back = false) else null
        }
        if (run.leftAlone) return End(if (left > 0) Snack(stoppedAtLine(run.stop.label)) else lastLine(after), back = false)
        if (RoundMachine.endsAfterNotOpened(streak)) return End(Snack(NOT_OPENING_LINE, SnackTone.ERROR), back = true)
        if (left == 0) return End(lastLine(after), back = true)
        if (pictures && !VisitCameraService.on.value) return End(Snack(SCREEN_SHARING_STOPPED_LINE, SnackTone.ERROR), back = true)
        return null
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

    /** The line for a round that stops because TestTrack came back during [stop]. */
    private fun cutLine(
        stop: RoundStore.Stop,
        result: StopResult,
        after: RoundStore.Round,
        left: Int,
    ): Snack? {
        if (result.end == StopEnd.SHORT) return shortLine(stop, Outcome.Short(result.ms))
        if (left == 0) return lastLine(after)
        val first = if (result.end == StopEnd.REFUSED) result.reason else stopLine(result)
        return Snack(listOfNotNull(first?.takeIf { it.isNotBlank() }, stoppedAtLine(stop.label)).joinToString(" "))
    }

    /** The round's last word, from how each app ended; a round saved by an older build adds what it kept. */
    private fun lastLine(round: RoundStore.Round): Snack? =
        lastSnack(
            round.ended.map { it.result() } +
                round.skipped.map { StopResult("", StopEnd.REFUSED, it) } +
                List(round.noPicture) { StopResult("", StopEnd.COUNTED_NO_PICTURE) },
        )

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

    internal fun publish() {
        val now = round ?: return
        val run = live ?: return
        val picture =
            when {
                run.shot != null -> true
                run.shotFailed -> false
                else -> null
            }
        val skippable = run.phase != DockPhase.SAVING && !run.holding
        window?.state(run.stop, now.index, now.stops.size, run.ranMs, run.paused, picture, single, run.running, run.phase, skippable)
        if (window == null) home?.let(::keepAwake)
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
            single && run.ranMs >= VISIT_MS -> {
                // A picture-only redo waits for its picture before it can be left.
                if (run.holding || !run.pictureOnly) bringBack(context)
                return
            }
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
            if (run.cut) return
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
     * that was on screen is recorded (unless it already was) and the round goes on, without its
     * control. Without its camera, or from an earlier day, it ends there instead.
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
        val endsHere = window != null || stale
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
                val left = after.stops.size - after.index - 1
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

    /**
     * The app found on screen after a restart, recorded from tonight's first open of it, and the
     * line the round ends with when no later app could be recorded either. Null when another round
     * took over meanwhile, so nothing is sent for this one.
     */
    private suspend fun restoredResult(
        app: Context,
        stop: RoundStore.Stop,
        saved: RoundStore.Round,
        today: Long,
    ): Pair<StopResult, Snack?>? {
        val entry = VisitProgress.get(app, progressKey(stop))
        // Its picture went with the process, so a counted crew app of a picture round has none.
        val counted = if (stop.privateTestId.isBlank() && saved.pictures) StopEnd.COUNTED_NO_PICTURE else StopEnd.COUNTED
        // Counted already tonight (an older build kept that as the held mark): the visit is not sent again.
        val already = entry?.recorded == true || stop.pictureOnly || saved.recordedIndex == saved.index
        if (already) return StopResult(stop.label, counted, ms = entry?.ranMs ?: 0L) to null
        val since = RoundRules.measureFrom(entry?.firstSince ?: saved.since, today)
        // Looked at again just before sending: a round started since then owns the apps now.
        if (round?.startedAt != saved.startedAt) return null
        return try {
            when (val out = record(app, stop, since, saved.startedAt)) {
                Outcome.Counted -> {
                    // Kept as recorded, with an entry made for a round from an older build, so it is never sent twice.
                    val sent = entry ?: VisitProgress.Entry(progressKey(stop), LocalDate.now().toString(), since)
                    VisitProgress.put(app, sent.copy(recorded = true))
                    StopResult(stop.label, counted) to null
                }
                is Outcome.Refused -> StopResult(stop.label, StopEnd.REFUSED, out.message) to null
                is Outcome.Failed ->
                    StopResult(stop.label, StopEnd.NOT_SAVED, out.message) to Snack(out.message, SnackTone.ERROR).takeIf { out.endsRound }
                is Outcome.Short -> StopResult(stop.label, StopEnd.SHORT, ms = out.ms) to null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Telemetry.broke("night_round_restore", e)
            StopResult(stop.label, StopEnd.BROKE) to null
        }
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

    /** Results after which a round without the control goes on when TestTrack comes back. */
    private val GOES_ON_AFTER_RETURN = setOf(StopEnd.COUNTED, StopEnd.COUNTED_NO_PICTURE, StopEnd.REFUSED, StopEnd.NOT_SAVED)
}
