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

    /**
     * The least an app with a picture to take stays in front, from the moment it is seen there,
     * before the picture. A screenshot right after the app opens comes out white or black.
     */
    const val PICTURE_MIN_FRONT_MS = 5_000L

    /** How long after launch a return to TestTrack is the tester's, even if the app was never seen in front. */
    const val RETURN_GRACE_MS = 5_000L

    /** Apps in a row that did not open before the round ends: something is wrong with the timer. */
    const val NOT_OPENED_STREAK = 2

    /** Apps in a row that could not be saved before the round ends: the phone is probably offline. */
    const val NOT_SAVED_STREAK = 2

    /** A picture comes at the latest this long before the visit's end. */
    private const val PICTURE_TAIL_MS = 500L

    /**
     * Where the clock starts for an app: what the app already has today ([carried], see [DayUsage.doneMs]),
     * capped at [visitMs]. An app already counted, with only its picture to take ([pictureOnly]),
     * starts at [visitMs].
     */
    fun startMs(
        carried: Long,
        pictureOnly: Boolean,
        visitMs: Long,
    ): Long = if (pictureOnly) visitMs else carried.coerceIn(0L, visitMs)

    /**
     * When on the clock the app's time is in: [visitMs], or [minFrontMs] after [startMs] when that is
     * later. So an app with 8s left and a picture to take still stays 8s, and one with 2s left
     * or with its twenty seconds done already stays [minFrontMs]. [minFrontMs] is 0 for an app that
     * takes no picture.
     */
    fun endMs(
        startMs: Long,
        visitMs: Long,
        minFrontMs: Long,
    ): Long = maxOf(visitMs, startMs + minFrontMs)

    /**
     * When on the clock the picture is taken: at random between the later of [countMs] and
     * [minFrontMs] after [startMs], and half a second before [visitMs]; never sooner than
     * [minFrontMs] after the start, and never later than [endMs].
     */
    fun pictureAtMs(
        startMs: Long,
        countMs: Long,
        visitMs: Long,
        minFrontMs: Long = PICTURE_MIN_FRONT_MS,
        random: Random = Random.Default,
    ): Long {
        val low = maxOf(startMs + minFrontMs, countMs)
        val high = visitMs - PICTURE_TAIL_MS
        return if (low >= high) low else random.nextLong(low, high + 1)
    }

    /**
     * The time the control shows, so that the visit's [visitMs] minus it is what is left on the
     * clock before [endMs]. While a picture is still owed ([pictureOwed]) it stops one millisecond
     * short, so the control counts down and does not show a check before the picture is taken.
     */
    fun shownMs(
        clockMs: Long,
        endMs: Long,
        visitMs: Long,
        pictureOwed: Boolean,
    ): Long {
        val shown = (clockMs - (endMs - visitMs)).coerceAtLeast(0L)
        return if (pictureOwed) shown.coerceAtMost(visitMs - 1) else shown.coerceAtMost(visitMs)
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

    /** Whether the round ends because [streak] apps in a row could not be saved. */
    fun endsAfterNotSaved(streak: Int): Boolean = streak >= NOT_SAVED_STREAK

    /** The pause before the try after [attempt] tries have failed; the last backoff for any later one. */
    fun backoffMs(attempt: Int): Long = RECORD_BACKOFF_MS[(attempt - 1).coerceIn(0, RECORD_BACKOFF_MS.size - 1)]
}
