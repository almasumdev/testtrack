package com.eazyverse.testtrack.viewmodel

import android.content.Context
import com.eazyverse.testtrack.MainActivity
import com.eazyverse.testtrack.data.RoundStore
import com.eazyverse.testtrack.domain.RoundRules
import com.eazyverse.testtrack.domain.StopEnd
import com.eazyverse.testtrack.domain.StopResult
import com.eazyverse.testtrack.ui.Snack
import com.eazyverse.testtrack.ui.SnackTone
import java.time.Instant
import java.time.ZoneId

/*
 * What [NightRound] says and the midnight rule it follows: the lines for the Crew page, whether a
 * round has crossed into another night, and the way back to TestTrack. Beside the round, so the
 * object itself stays the part that holds its state and runs the clock.
 */

internal fun shortLine(
    stop: RoundStore.Stop,
    result: Outcome.Short,
) = Snack("${stop.label} was open ${result.ms / 1000}s. It needs ${NightRound.COUNT_MS / 1000}s to count.")

/**
 * The line for a round that ends after [stop] was recorded: its last word, or a refusal. A counted
 * visit says nothing, since its row already shows it.
 */
internal fun endedLine(
    stop: RoundStore.Stop,
    moved: RoundStore.Round,
    result: Outcome,
): Snack? {
    val left = moved.stops.size - moved.index - 1
    return when {
        left == 0 -> lastSnack(moved)
        result is Outcome.Refused -> Snack(result.message)
        else -> null
    }
}

/** The round's last word: how many were left out and why, or which pictures are missing. Nothing when all is in. */
internal fun lastSnack(round: RoundStore.Round): Snack? {
    if (round.skipped.isEmpty() && round.noPicture == 0) return null
    return Snack(roundLastWord(round.skipped, round.noPicture), SnackTone.INFO)
}

/**
 * The round's last word from how each app ended. What the server refused and the pictures that are
 * missing are said as they always were; the first app that did not open, was not saved, was
 * skipped or broke is said before them. Nothing when every app counted with its picture.
 */
internal fun lastSnack(results: List<StopResult>): Snack? {
    val refused = results.filter { it.end == StopEnd.REFUSED }.map { it.reason }
    val noPicture = results.count { it.end == StopEnd.COUNTED_NO_PICTURE }
    val problem = results.firstNotNullOfOrNull(::stopLine)
    val word = if (refused.isEmpty() && noPicture == 0) null else roundLastWord(refused, noPicture)
    val text = listOfNotNull(problem, word).joinToString(" ").ifEmpty { return null }
    return Snack(text, SnackTone.INFO)
}

/** What is said about one app that did not count, or null when it needs no line of its own (counted, refused, short). */
internal fun stopLine(result: StopResult): String? =
    when (result.end) {
        StopEnd.NOT_INSTALLED -> "${result.label} isn't on this phone."
        StopEnd.NOT_OPENED -> "${result.label} didn't open."
        StopEnd.NOT_SAVED -> "${result.label} wasn't saved. Open it again when you're online."
        StopEnd.SKIPPED -> "You skipped ${result.label}."
        StopEnd.BROKE -> "Something went wrong with ${result.label}. It was skipped."
        StopEnd.COUNTED, StopEnd.COUNTED_NO_PICTURE, StopEnd.REFUSED, StopEnd.SHORT -> null
    }

/** Said when the tester leaves an app that has more apps after it. */
internal fun stoppedAtLine(label: String) = "Stopped at $label. Tap Open all to go on."

/** Said when screen sharing ends mid-round, after the app in hand was finished. */
internal const val SCREEN_SHARING_STOPPED_LINE = "Screen sharing stopped. Tap Open all to go on."

/** Said when Android's usage access is turned off mid-round, so nothing can be measured. */
internal const val USAGE_OFF_LINE = "Usage access is off. Turn it on, then tap Open all."

/** Said when apps in a row do not open from the timer. */
internal const val NOT_OPENING_LINE = "Apps aren't opening from the timer. Tap Open all to try again."

/** Said when apps in a row cannot be saved, which means the phone is offline. */
internal const val OFFLINE_ROUND_LINE = "Couldn't reach TestTrack, so the round stopped. Tap Open all when you're online."

/** A crew app's visit is dated by its night, so a round that has crossed midnight must not go on. */
internal fun newNightFor(
    stop: RoundStore.Stop,
    startedAt: Long,
) = stop.privateTestId.isBlank() && isNewNight(startedAt)

/** TestTrack to the front, on the Crew tab, once a floating round is over. */
internal fun bringBack(context: Context) = MainActivity.bringForward(context, openCrew = true)

/** Said when a round is found to have crossed midnight: its stops belong to the night it began. */
internal const val NEW_NIGHT_LINE = "It's a new night. Tap Open all again."

/**
 * Whether the phone's local date has changed since the round began, so a visit would be dated a
 * different night from the one its stop was set up for. 0 (a round from a build that did not keep
 * its start) is never a new night.
 */
internal fun isNewNight(
    startedAt: Long,
    nowMs: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): Boolean =
    startedAt > 0 &&
        Instant.ofEpochMilli(startedAt).atZone(zone).toLocalDate() != Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()

/** The round's last line: how many were left out and why, and how many counted apps have no picture. */
internal fun roundLastWord(
    skipped: List<String>,
    noPicture: Int = 0,
): String {
    if (noPicture <= 0) return RoundRules.lastWord(skipped)
    val missing =
        if (noPicture == 1) {
            "1 picture is missing. Add it from its row."
        } else {
            "$noPicture pictures are missing. Add them from their rows."
        }
    return if (skipped.isEmpty()) "Counted, but $missing" else "${RoundRules.lastWord(skipped)} $missing"
}

/** The line for a round that stops because TestTrack came back during [stop]. */
internal fun cutLine(
    stop: RoundStore.Stop,
    result: StopResult,
    after: RoundStore.Round,
    left: Int,
): Snack? {
    if (result.end == StopEnd.SHORT && !stop.own) return shortLine(stop, Outcome.Short(result.ms))
    if (left == 0) return lastLine(after)
    // The member's own app is no test: nothing is said of how it went.
    val first =
        when {
            stop.own -> null
            result.end == StopEnd.REFUSED -> result.reason
            else -> stopLine(result)
        }
    return Snack(listOfNotNull(first?.takeIf { it.isNotBlank() }, stoppedAtLine(stop.label)).joinToString(" "))
}

/**
 * The round's last word, from how each app ended; a round saved by an older build adds what it kept.
 * The member's own app is left out: it is not a tested app, so it adds no count and no line.
 */
internal fun lastLine(round: RoundStore.Round): Snack? =
    lastSnack(
        round.ended.filterNot { round.stops.getOrNull(it.index)?.own == true }.map { it.result() } +
            round.skipped.map { StopResult("", StopEnd.REFUSED, it) } +
            List(round.noPicture) { StopResult("", StopEnd.COUNTED_NO_PICTURE) },
    )
