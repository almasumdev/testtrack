package com.eazyverse.testtrack.domain

import kotlin.random.Random

/**
 * How a round moves through one app, apart from the phone: how each app ended, the time limits of
 * its phases (opening, running, away, saving) and the few pure choices the driver makes.
 *
 * Every app ends with exactly one [StopResult], so the round always moves on to the next.
 */
enum class StopEnd {
    /** Recorded, with its picture when the round takes pictures. */
    COUNTED,

    /** Recorded, but its picture is missing. */
    COUNTED_NO_PICTURE,

    /** The server refused this app's open on purpose; skipped. */
    REFUSED,

    /** The app is not on this phone, or has nothing to open. */
    NOT_INSTALLED,

    /** The app was asked to open and never came to the front. */
    NOT_OPENED,

    /** Too little time on the clock to count. */
    SHORT,

    /** The visit could not be sent, even after the retries. */
    NOT_SAVED,

    /** The tester skipped it. Nothing is recorded. */
    SKIPPED,

    /** Something threw while running it; skipped. */
    BROKE,
}

/** How one app of the round ended: its [label], the [end], the server's [reason] when it refused, and the time [ms] it ran. */
data class StopResult(
    val label: String,
    val end: StopEnd,
    val reason: String = "",
    val ms: Long = 0L,
)

object RoundMachine {
    /** How long an opened app has to come to the front before it is asked again. */
    const val OPEN_WAIT_MS = 10_000L

    /** How many times an app is asked to open: the first and one relaunch. */
    const val OPEN_TRIES = 2

    /** Misses in a row (one a second) before the app counts as not on screen. */
    const val AWAY_MISSES = 2

    /** How long the round waits on an away app before it relaunches once and then saves what it has. */
    const val AWAY_GIVE_UP_MS = 30_000L

    /** How many times a visit is sent. */
    const val RECORD_TRIES = 3

    /** The pause before the second and the third try. */
    val RECORD_BACKOFF_MS = longArrayOf(2_000L, 5_000L)

    /** How long one try may take before it counts as failed. */
    const val RECORD_TIMEOUT_MS = 20_000L

    /** How many times a short visit goes back to running before it ends as SHORT. */
    const val SHORT_TRIES = 2

    /** When an app already counted has only its picture taken, it waits this long first, at least and at most. */
    const val PICTURE_ONLY_DELAY_MIN_MS = 1_500L
    const val PICTURE_ONLY_DELAY_MAX_MS = 4_000L

    /** How long after launch a return to TestTrack is the tester's, even if the app was never seen in front. */
    const val RETURN_GRACE_MS = 5_000L

    /** Apps in a row that did not open before the round ends: something is wrong with the timer. */
    const val NOT_OPENED_STREAK = 2

    /** The picture of a running visit comes at least this long after its start, and this long before its end. */
    private const val PICTURE_LEAD_MS = 1_500L
    private const val PICTURE_TAIL_MS = 500L

    /**
     * Where the clock starts for an app: what tonight already ran ([carried]), capped at [visitMs].
     * An app already counted, with only its picture to take ([pictureOnly]), starts at [visitMs].
     */
    fun startMs(
        carried: Long,
        pictureOnly: Boolean,
        visitMs: Long,
    ): Long = if (pictureOnly) visitMs else carried.coerceIn(0L, visitMs)

    /**
     * When on the clock the picture is taken. From a start at or past [visitMs] (a picture-only
     * redo) it comes right away, a moment after the start. Otherwise at random between the later of
     * [startMs] plus 1.5s and [countMs], and half a second before [visitMs].
     */
    fun pictureAtMs(
        startMs: Long,
        countMs: Long,
        visitMs: Long,
        random: Random = Random.Default,
    ): Long {
        if (startMs >= visitMs) return startMs + random.nextLong(PICTURE_ONLY_DELAY_MIN_MS, PICTURE_ONLY_DELAY_MAX_MS + 1)
        val low = maxOf(startMs + PICTURE_LEAD_MS, countMs)
        val high = visitMs - PICTURE_TAIL_MS
        // Too little left for the lead: take it at the end, or at once when even that has passed.
        return if (low >= high) maxOf(startMs, high) else random.nextLong(low, high + 1)
    }

    /**
     * Whether TestTrack coming to the front is the tester coming back, which cuts the app's phase.
     * It is when the app was seen in front (they left it), or when it has had [RETURN_GRACE_MS]
     * since launch (it never opened, or Back was pressed). Sooner than that, with the app not yet
     * seen, it is TestTrack settling while the app starts.
     */
    fun resumeIsReturn(
        seenInFront: Boolean,
        sinceLaunchMs: Long,
    ): Boolean = seenInFront || sinceLaunchMs >= RETURN_GRACE_MS

    /** Whether the round ends because [streak] apps in a row did not open. */
    fun endsAfterNotOpened(streak: Int): Boolean = streak >= NOT_OPENED_STREAK

    /** The pause before the try after [attempt] tries have failed; the last backoff for any later one. */
    fun backoffMs(attempt: Int): Long = RECORD_BACKOFF_MS[(attempt - 1).coerceIn(0, RECORD_BACKOFF_MS.size - 1)]
}
