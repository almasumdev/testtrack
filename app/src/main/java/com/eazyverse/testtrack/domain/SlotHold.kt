package com.eazyverse.testtrack.domain

import java.time.Duration
import java.time.Instant

/*
 * Where the one hour hold on a review slot has got to, for a review taken and not yet installed.
 * The server decides everything; this only reads its answer against the clock.
 */

/** What the page says about the hold. Every time here is on this phone's clock. */
sealed interface SlotHold {
    /** No hold to speak of: an older server, a review never held, or one past the install. */
    data object None : SlotHold

    /** The slot is held: install the app by [until]. */
    data class Held(
        val until: Instant,
    ) : SlotHold

    /** The hour is up and it can be started again. */
    data object Over : SlotHold

    /** The hour is up and every slot has been taken. */
    data object NoSlots : SlotHold

    /** Started twice without installing: not again until [at]. */
    data class WaitUntil(
        val at: Instant?,
    ) : SlotHold
}

/**
 * [slotHold], [installBy], [canRestart] and [restartAt] are the server's words on a claimed review.
 *
 * Between the end of the shown hour and the server's quiet grace it still says "held": that reads
 * as [SlotHold.Over], and starting again then takes a new hold. With the app already [onPhone] the
 * wait after two starts does not apply, since installing is not another hold.
 */
fun slotHoldOf(
    slotHold: String?,
    installBy: String?,
    canRestart: String?,
    restartAt: String?,
    onPhone: Boolean,
    now: Instant,
    ahead: Duration = ServerClock.ahead,
): SlotHold {
    fun onPhoneClock(iso: String?) = instantOf(iso)?.let { ServerClock.onPhone(it, ahead) }
    return when (slotHold) {
        "held" -> {
            val until = onPhoneClock(installBy)
            when {
                until == null -> SlotHold.None
                now.isBefore(until) -> SlotHold.Held(until)
                else -> SlotHold.Over
            }
        }
        "ended" -> {
            val again = onPhoneClock(restartAt)
            when {
                canRestart == "full" -> SlotHold.NoSlots
                canRestart == "wait" && !onPhone && (again == null || now.isBefore(again)) -> SlotHold.WaitUntil(again)
                else -> SlotHold.Over
            }
        }
        else -> SlotHold.None
    }
}
