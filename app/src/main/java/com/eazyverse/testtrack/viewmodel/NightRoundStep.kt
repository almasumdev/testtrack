package com.eazyverse.testtrack.viewmodel

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import com.eazyverse.testtrack.data.InstalledApps
import com.eazyverse.testtrack.data.RoundStore
import com.eazyverse.testtrack.data.Telemetry
import com.eazyverse.testtrack.data.UsageRepo
import com.eazyverse.testtrack.data.VisitCameraService
import com.eazyverse.testtrack.data.VisitProgress
import com.eazyverse.testtrack.domain.DayUsage
import com.eazyverse.testtrack.domain.RoundMachine
import com.eazyverse.testtrack.domain.StopEnd
import com.eazyverse.testtrack.domain.StopResult
import com.eazyverse.testtrack.ui.DockPhase
import com.eazyverse.testtrack.ui.Snack
import com.eazyverse.testtrack.ui.SnackTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/*
 * One app of the round, from opening to result: OPENING, RUNNING, AWAY and SAVING, each time-limited,
 * so every app ends with one [StopResult]. Rules are in [RoundMachine] and RoundRules.
 */

/** One app of the round while it runs: its clock, its phase, its picture, and what the tester asked of it. */
internal class StopRun(
    val stop: RoundStore.Stop,
    /** Tonight's progress for this app, carried over from any earlier go. */
    var entry: VisitProgress.Entry,
    /** Counted already tonight: only its picture is owed, and the visit is never sent again. */
    var pictureOnly: Boolean,
    startMs: Long,
    /** Where on the clock its picture is taken, never sooner than 5s after the start. */
    val pictureAt: Long,
    /** Where on the clock its time is in: twenty seconds, or 5s after the start when it takes a picture and that is later. */
    val endMs: Long,
) {
    var phase = DockPhase.OPENING

    /** The clock, not capped, so a picture-only redo can wait past the visit's time. */
    var clockMs = startMs
    val ranMs get() = clockMs.coerceAtMost(NightRound.VISIT_MS)

    /** Its time is in: the clock reached [endMs]. */
    val timeUp get() = clockMs >= endMs

    /** What the control shows as time run, so its countdown ends at [endMs] and holds short of it while a picture is owed. */
    val shownMs
        get() =
            RoundMachine.shownMs(
                clockMs,
                endMs,
                NightRound.VISIT_MS,
                pictureOwed = pictures && stop.privateTestId.isBlank() && shot == null && !shotFailed,
            )

    /** Whether this round takes pictures, set by the round as the run is made. */
    var pictures = false

    /** The clock is moving: the app is in front and its time is not in yet. */
    var running = false
    var paused = false

    /** How far back the usage record is read for "in front": longer when the same app ran just before. */
    var lookBackMs = FRONT_LOOK_BACK_MS

    /** The latest launch, on the wall clock (usage records) and on the clock since boot. */
    var openedAt = 0L
    var launchedAt = 0L

    /** Seen in front this go, so TestTrack coming back is the tester leaving it. */
    var seen = false
    var shot: File? = null
    var shotFailed = false
    var shooting: Job? = null
    var shortTries = 0

    /** Asked from the control or TestTrack: skip it, open it again, or stop here (TestTrack came back). */
    var skipAsked = false
    var openAsked = false
    var cut = false

    /** Its time came in (not a skip, cut or giving up), so it may be held; [holding] once recorded and held until the tester moves on. */
    var timeIn = false
    var holding = false

    /** Left alone too long (held, away or opening with the screen off): the round ends quietly. */
    var leftAlone = false

    /** The round ends after this app, with this line: usage access went off, the session went, or a new night. */
    var endLine: Snack? = null
}

/** Why a phase ended. */
private enum class Left { OPENED, TIME_IN, CUT, SKIP, GAVE_UP, USAGE_OFF, NOT_OPENED, NOT_INSTALLED }

private const val TICK_MS = 1_000L
private const val OPEN_POLL_MS = 700L
private const val FRONT_LOOK_BACK_MS = 60_000L

/** The same app twice in a row (two crews) is looked for further back; a tick adds at most [MAX_TICK_GAP_MS] (deep sleep is no time). */
private const val SAME_APP_LOOK_BACK_MS = 30 * 60_000L
private const val MAX_TICK_GAP_MS = 3_000L

/** How long past its time an app waits for its picture before it is saved without one. */
private const val PICTURE_WAIT_MS = 20_000L

/** How long the picture waits on an app that is not in front, and how many pictures it throws away. */
private const val PICTURE_AWAY_MS = 15_000L
private const val PICTURE_TRIES = 4
private const val PICTURE_POLL_MS = 500L

/** The start of the phone's local day: the day [VisitProgress] keys its entries on, and a visit is dated by. */
internal fun startOfToday(): Long = DayUsage.startOfDay(System.currentTimeMillis(), ZoneId.systemDefault())

internal fun progressKey(stop: RoundStore.Stop) = VisitProgress.keyOf(stop.seatId, stop.day, stop.privateTestId)

/**
 * The run for [stop], its clock starting at what the app already has today: the larger of tonight's
 * earlier goes ([VisitProgress]) and the phone's usage record (the round's own time is in it too).
 */
internal suspend fun newRun(
    context: Context,
    stop: RoundStore.Stop,
    pictures: Boolean,
): StopRun {
    val key = progressKey(stop)
    val entry =
        VisitProgress.get(context, key)
            ?: VisitProgress.Entry(key, LocalDate.now().toString(), firstSince = System.currentTimeMillis()).also {
                VisitProgress.put(context, it)
            }
    val pictureOnly = stop.pictureOnly || entry.recorded
    val usedToday = UsageRepo.usedToday(context, stop.packageName, startOfToday())
    val start = RoundMachine.startMs(DayUsage.doneMs(entry.ranMs, usedToday), pictureOnly, NightRound.VISIT_MS)
    // An app with a picture to take stays in front at least 5s before it: a picture right after opening is blank.
    val minFront = if (pictures && stop.privateTestId.isBlank()) RoundMachine.PICTURE_MIN_FRONT_MS else 0L
    val pictureAt = RoundMachine.pictureAtMs(start, NightRound.COUNT_MS, NightRound.VISIT_MS, minFront)
    val endMs = RoundMachine.endMs(start, NightRound.VISIT_MS, minFront)
    val r = NightRound.round
    return StopRun(stop, entry, pictureOnly, start, pictureAt, endMs).also {
        it.pictures = pictures
        if (r?.stops?.getOrNull(r.index - 1)?.packageName == stop.packageName) it.lookBackMs = SAME_APP_LOOK_BACK_MS
    }
}

private fun StopRun.result(
    end: StopEnd,
    reason: String = "",
    ms: Long = ranMs,
) = StopResult(stop.label, end, reason, ms)

/** Runs one app through its phases to its result. */
internal suspend fun NightRound.runStop(
    context: Context,
    run: StopRun,
): StopResult {
    var left = opening(context, run)
    if (left == Left.NOT_INSTALLED) return run.result(StopEnd.NOT_INSTALLED)
    if (left == Left.NOT_OPENED) return run.result(StopEnd.NOT_OPENED)
    while (true) {
        if (left == Left.OPENED) left = clock(context, run)
        if (left == Left.USAGE_OFF) {
            run.endLine = Snack(USAGE_OFF_LINE, SnackTone.ERROR)
            return run.result(StopEnd.SHORT)
        }
        // Skipped before ten seconds: nothing is recorded. Past them, what is in hand is saved.
        if (left == Left.SKIP && run.ranMs < NightRound.COUNT_MS) return run.result(StopEnd.SKIPPED)
        run.timeIn = left == Left.TIME_IN
        // Cut, skipped or given up: a picture not taken yet can no longer be, so what is in hand goes.
        if (!run.timeIn) run.shooting?.cancel()
        run.phase = DockPhase.SAVING
        run.running = false
        publish()
        save(context, run)?.let { return it }
        // Short by the phone's own count, with the app still in front: back to the clock.
        left = Left.OPENED
    }
}

/** Opens the app; false when it is not on the phone or has nothing to open. */
private fun NightRound.launch(
    context: Context,
    run: StopRun,
): Boolean {
    run.openedAt = System.currentTimeMillis()
    run.launchedAt = SystemClock.elapsedRealtime()
    return when (val opened = InstalledApps.openForRound(context, run.stop.packageName)) {
        InstalledApps.Opened.Yes -> true
        InstalledApps.Opened.NotInstalled, InstalledApps.Opened.NoLauncher -> false
        // Counted as a try that did not open: the wait and the relaunch below cover it.
        is InstalledApps.Opened.Failed -> true.also { Telemetry.broke("night_round_open", IllegalStateException(opened.why)) }
    }
}

private suspend fun NightRound.inFront(
    context: Context,
    run: StopRun,
) = UsageRepo.inFront(context, run.stop.packageName, run.openedAt, run.lookBackMs)

/** The screen is on and unlocked: an app is never opened for the round otherwise. */
private fun screenOn(context: Context) =
    (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive &&
        !(context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked

/** OPENING: asked to open, then watched until it is in front; asked once more after the wait, then given up. */
private suspend fun NightRound.opening(
    context: Context,
    run: StopRun,
): Left {
    run.phase = DockPhase.OPENING
    publish()
    var tries = 1
    // Screen off at the start: it is not opened onto a locked phone; the loop below waits, then opens it.
    var offSince = if (screenOn(context)) 0L else SystemClock.elapsedRealtime().also { run.openedAt = System.currentTimeMillis() }
    if (offSince == 0L && !launch(context, run)) return Left.NOT_INSTALLED
    while (true) {
        if (run.cut) return Left.CUT
        if (run.skipAsked) return Left.SKIP
        if (!UsageRepo.hasAccess(context)) return Left.USAGE_OFF
        dropWindowIfDenied(context)
        if (run.openAsked) {
            run.openAsked = false
            if (!launch(context, run)) return Left.NOT_INSTALLED
        }
        if (inFront(context, run)) {
            run.seen = true
            return Left.OPENED
        }
        if (!screenOn(context)) {
            val off = SystemClock.elapsedRealtime()
            if (offSince == 0L) offSince = off
            if (off - offSince >= RoundMachine.AWAY_GIVE_UP_MS) {
                run.leftAlone = true
                return Left.NOT_OPENED
            }
            nap(OPEN_POLL_MS)
            continue
        }
        if (offSince != 0L) {
            offSince = 0L
            tries = 1
            if (!launch(context, run)) return Left.NOT_INSTALLED
        }
        if (SystemClock.elapsedRealtime() - run.launchedAt >= RoundMachine.OPEN_WAIT_MS) {
            if (tries >= RoundMachine.OPEN_TRIES) return Left.NOT_OPENED
            tries++
            if (!launch(context, run)) return Left.NOT_INSTALLED
        }
        nap(OPEN_POLL_MS)
    }
}

/**
 * RUNNING: the clock moves only while the app is in front, checked every second, and its time is
 * kept for tonight as it goes. Two misses in a row is AWAY. Its time in, it waits for its picture.
 */
private suspend fun NightRound.clock(
    context: Context,
    run: StopRun,
): Left {
    run.phase = DockPhase.RUNNING
    shoot(context, run)
    var last = SystemClock.elapsedRealtime()
    var wasFront = true
    var misses = 0
    var timeInAt = 0L
    while (true) {
        if (run.cut) return Left.CUT
        if (run.skipAsked) return Left.SKIP
        if (!UsageRepo.hasAccess(context)) return Left.USAGE_OFF
        dropWindowIfDenied(context)
        val front = inFront(context, run)
        val now = SystemClock.elapsedRealtime()
        if (front) {
            // Only a second with the app in front at both ends counts.
            if (wasFront) run.clockMs += (now - last).coerceAtMost(MAX_TICK_GAP_MS)
            misses = 0
        } else {
            misses++
        }
        wasFront = front
        last = now
        run.running = front && !run.timeUp
        run.entry = run.entry.copy(ranMs = run.ranMs)
        VisitProgress.put(context, run.entry)
        if (misses >= RoundMachine.AWAY_MISSES) {
            away(context, run)?.let { return it }
            run.phase = DockPhase.RUNNING
            shoot(context, run)
            last = SystemClock.elapsedRealtime()
            wasFront = true
            misses = 0
            timeInAt = 0L
            continue
        }
        publish()
        if (run.timeUp) {
            if (pictureSettled(run)) return Left.TIME_IN
            if (timeInAt == 0L) {
                timeInAt = now
            } else if (now - timeInAt >= PICTURE_WAIT_MS) {
                run.shooting?.cancel()
                run.shotFailed = true
                return Left.TIME_IN
            }
        }
        nap(TICK_MS)
    }
}

/**
 * AWAY: the clock stops; its button opens the app again. Left alone, it is opened once more after
 * [RoundMachine.AWAY_GIVE_UP_MS], then the round saves what it has. Never reopened with the screen
 * off. Null when the app is back in front.
 */
private suspend fun NightRound.away(
    context: Context,
    run: StopRun,
): Left? {
    run.phase = DockPhase.AWAY
    run.running = false
    publish()
    var awayAt = SystemClock.elapsedRealtime()
    var relaunchedAt = 0L
    while (true) {
        nap(TICK_MS)
        if (run.cut) return Left.CUT
        if (run.skipAsked) return Left.SKIP
        if (!UsageRepo.hasAccess(context)) return Left.USAGE_OFF
        dropWindowIfDenied(context)
        if (run.openAsked) {
            run.openAsked = false
            launch(context, run)
            awayAt = SystemClock.elapsedRealtime()
            relaunchedAt = 0L
        }
        if (inFront(context, run)) return null
        val now = SystemClock.elapsedRealtime()
        if (!screenOn(context)) {
            if (now - awayAt >= RoundMachine.AWAY_GIVE_UP_MS) {
                run.leftAlone = true
                return Left.GAVE_UP
            }
            relaunchedAt = 0L
            continue
        }
        if (relaunchedAt == 0L && now - awayAt >= RoundMachine.AWAY_GIVE_UP_MS) {
            launch(context, run)
            relaunchedAt = now
        } else if (relaunchedAt > 0L && now - relaunchedAt >= RoundMachine.OPEN_WAIT_MS) {
            return Left.GAVE_UP
        }
    }
}

/**
 * SAVING. An app already counted tonight only has its picture queued; the visit is never sent
 * again, since the server would check its ten-second floor first and refuse it. Otherwise the
 * visit is measured from tonight's first open and sent. Null when it was short and goes back to
 * the clock.
 */
private suspend fun NightRound.save(
    context: Context,
    run: StopRun,
): StopResult? {
    val stop = run.stop
    val crew = stop.privateTestId.isBlank()
    if (run.pictureOnly) return pictureResult(context, run, crew)
    // The whole day's use of the app, the tester's own included, as the visit's seconds.
    val since = startOfToday()
    return when (val out = record(context, stop, since, round?.startedAt ?: 0L)) {
        Outcome.Counted -> {
            run.entry = run.entry.copy(ranMs = run.ranMs, recorded = true)
            VisitProgress.put(context, run.entry)
            run.pictureOnly = true
            pictureResult(context, run, crew)
        }
        is Outcome.Refused -> run.result(StopEnd.REFUSED, out.message)
        is Outcome.Failed -> {
            if (out.endsRound) run.endLine = Snack(out.message, SnackTone.ERROR)
            run.result(StopEnd.NOT_SAVED, out.message)
        }
        is Outcome.Short -> {
            val again = !run.cut && !run.skipAsked && run.shortTries < RoundMachine.SHORT_TRIES && inFront(context, run)
            if (!again) return run.result(StopEnd.SHORT, ms = out.ms)
            run.shortTries++
            run.clockMs = out.ms.coerceAtMost(NightRound.COUNT_MS)
            run.entry = run.entry.copy(ranMs = run.ranMs)
            VisitProgress.put(context, run.entry)
            null
        }
    }
}

/** A counted app's picture, onto the send queue when there is one. */
private fun NightRound.pictureResult(
    context: Context,
    run: StopRun,
    crew: Boolean,
): StopResult {
    val file = run.shot
    if (!crew || !pictures) return run.result(StopEnd.COUNTED)
    if (file == null) return run.result(StopEnd.COUNTED_NO_PICTURE)
    queuePicture(context, run.stop, file)
    return run.result(StopEnd.COUNTED)
}

private fun NightRound.pictureSettled(run: StopRun) = !pictures || run.stop.privateTestId.isNotBlank() || run.shot != null || run.shotFailed

/**
 * The app's picture, at its moment on the clock and while it is in front. The phone's usage record
 * is asked just before and just after, so it is never a picture of TestTrack; a picture taken as
 * the app left is thrown away and taken again, a few times at most, and an app away for long is
 * left without one.
 */
private fun NightRound.shoot(
    context: Context,
    run: StopRun,
) {
    if (!pictures || run.stop.privateTestId.isNotBlank() || run.shot != null || run.shooting?.isActive == true) return
    run.shotFailed = false
    run.shooting =
        scope.launch {
            var file: File? = null
            try {
                while (run.clockMs < run.pictureAt) delay(200)
                val name = "${run.stop.seatId.take(8)}_${System.currentTimeMillis()}"
                var awayMs = 0L
                var tries = 0
                while (awayMs < PICTURE_AWAY_MS && tries < PICTURE_TRIES) {
                    if (inFront(context, run)) {
                        tries++
                        file = VisitCameraService.take(context, name) ?: break
                        if (inFront(context, run)) break
                        file.delete()
                        file = null
                    } else {
                        awayMs += PICTURE_POLL_MS
                    }
                    delay(PICTURE_POLL_MS)
                }
            } catch (e: CancellationException) {
                file?.delete()
                throw e
            } catch (e: Exception) {
                Telemetry.broke("night_round_picture", e)
                file?.delete()
                file = null
            }
            run.shot = file
            run.shotFailed = file == null
            if (live === run) publish()
            poke()
        }
}

/** Whether an app whose time came in is held on screen once recorded: paused, a lone app, or a round without the control. */
internal fun NightRound.holds(run: StopRun) = run.timeIn && (window == null || single || run.paused)

/** Held: recorded and on screen until Play, Skip or TestTrack coming back moves on; left alone for [RoundMachine.AWAY_GIVE_UP_MS] ends the round. */
internal suspend fun NightRound.hold(
    context: Context,
    run: StopRun,
) {
    run.holding = true
    run.running = false
    run.phase = DockPhase.RUNNING
    publish()
    var awayFor = 0L
    var last = SystemClock.elapsedRealtime()
    while (true) {
        if (run.cut || run.skipAsked) return
        if (window != null && !single && !run.paused) return
        if (!UsageRepo.hasAccess(context)) {
            run.leftAlone = true
            return
        }
        dropWindowIfDenied(context)
        val front = inFront(context, run)
        val now = SystemClock.elapsedRealtime()
        awayFor = if (front) 0L else awayFor + now - last
        last = now
        if (awayFor >= RoundMachine.AWAY_GIVE_UP_MS) {
            run.leftAlone = true
            return
        }
        publish()
        nap(TICK_MS)
    }
}
