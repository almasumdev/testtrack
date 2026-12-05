package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.data.RoundStore
import com.eazyverse.testtrack.data.VisitCameraService
import com.eazyverse.testtrack.domain.RoundMachine
import com.eazyverse.testtrack.domain.StopEnd
import com.eazyverse.testtrack.domain.StopResult
import com.eazyverse.testtrack.ui.Snack
import com.eazyverse.testtrack.ui.SnackTone

/*
 * Whether a round ends after an app, and with what line. Beside [NightRound], which runs the
 * driver and only asks.
 */

/** How a round ends: what is said, and whether TestTrack is brought to the front. */
internal class RoundEnd(
    val line: Snack?,
    val back: Boolean,
)

/** Results after which a round without the control goes on when TestTrack comes back. */
private val GOES_ON_AFTER_RETURN = setOf(StopEnd.COUNTED, StopEnd.COUNTED_NO_PICTURE, StopEnd.REFUSED, StopEnd.NOT_SAVED)

/** Whether the round ends after [run], and with what; null when it goes on. */
internal fun NightRound.endAfter(
    run: StopRun,
    result: StopResult,
    after: RoundStore.Round,
    notOpened: Int,
    notSaved: Int,
    stopAfter: Boolean,
): RoundEnd? {
    // Stops still to run, the member's own app included (it is opened last, by the round itself).
    val left = after.stops.size - after.index - 1
    // Crew apps still to test: the own app is no test, so the words and the round's last word leave it out.
    val crewLeft = after.crewLeft
    // The round stops at this app: said as such, or as the round's last word when none is left.
    val stoppedHere = { if (crewLeft > 0) Snack(stoppedAtLine(run.stop.label)) else lastLine(after) }
    run.endLine?.let { return RoundEnd(it, back = !run.cut) }
    if (run.cut) {
        // Without the control, coming back is how the round moves on; with it, the round stops here.
        val goesOn = window == null && left > 0 && result.end in GOES_ON_AFTER_RETURN && !stopAfter
        if (!goesOn) {
            // Cancelled or backed out before the app opened: nothing was timed, so no "open 0s" line.
            val line = if (!run.seen && result.end == StopEnd.SHORT) stoppedHere() else cutLine(run.stop, result, after, crewLeft)
            return RoundEnd(line, back = false)
        }
        // Two apps in a row not saved ends the round even when coming back would have moved it on.
        if (RoundMachine.endsAfterNotSaved(notSaved)) return RoundEnd(Snack(OFFLINE_ROUND_LINE, SnackTone.ERROR), back = false)
        // Past midnight: the next app is another night's, so it is not opened.
        return if (newNightFor(after.stops[after.index + 1], after.startedAt)) RoundEnd(Snack(NEW_NIGHT_LINE), back = false) else null
    }
    if (run.leftAlone) return RoundEnd(stoppedHere(), back = false)
    // Without the control Android 10+ stops a background app from opening the next one.
    if (window == null && run.seen) return RoundEnd(stoppedHere(), back = false)
    if (RoundMachine.endsAfterNotOpened(notOpened)) return RoundEnd(Snack(NOT_OPENING_LINE, SnackTone.ERROR), back = true)
    if (RoundMachine.endsAfterNotSaved(notSaved)) return RoundEnd(Snack(OFFLINE_ROUND_LINE, SnackTone.ERROR), back = true)
    if (left == 0) return RoundEnd(lastLine(after), back = true)
    // The member's own app, if it is next, takes no picture, so it does not need the screen share.
    val needsShare = pictures && !after.stops[after.index + 1].own
    if (needsShare && !VisitCameraService.on.value) return RoundEnd(Snack(SCREEN_SHARING_STOPPED_LINE, SnackTone.ERROR), back = true)
    return null
}
