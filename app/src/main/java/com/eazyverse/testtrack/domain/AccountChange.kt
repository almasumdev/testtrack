package com.eazyverse.testtrack.domain

import java.time.temporal.ChronoUnit

/*
 * The rules of changing the Google account that need no phone: what an answer to a change, a check
 * or an undo means, and what a sign-in refused with account_moved may still offer.
 */

/** Two addresses are one account however they are typed. */
fun sameEmail(
    a: String?,
    b: String?,
): Boolean = !a.isNullOrBlank() && a.trim().equals(b?.trim(), ignoreCase = true)

/**
 * Whether a call that failed with [status] and [code] may still have been carried out: no usable
 * word from our server, so nothing can be said about it and it is asked again. A missing route
 * (404) is an answer, from a server without this feature.
 */
fun answerLost(
    status: Int,
    code: String,
): Boolean = status >= 500 || status == 408 || (code == "unknown" && status != 404)

/** Why the server said no. */
enum class ChangeRefusal { TOO_SOON, NOT_POSSIBLE, SAME_ACCOUNT, IN_USE, TOOK_TOO_LONG, UNDO_OVER, OTHER }

/** The refusal behind [status] and [code], for a failure that is not [answerLost]. */
fun changeRefusal(
    status: Int,
    code: String,
): ChangeRefusal =
    when (code) {
        "account_change_wait" -> ChangeRefusal.TOO_SOON
        "account_fixed", "account_change_off" -> ChangeRefusal.NOT_POSSIBLE
        "same_account" -> ChangeRefusal.SAME_ACCOUNT
        "account_in_use" -> ChangeRefusal.IN_USE
        "fresh_sign_in_needed" -> ChangeRefusal.TOOK_TOO_LONG
        "undo_over" -> ChangeRefusal.UNDO_OVER
        else -> if (status == 404) ChangeRefusal.NOT_POSSIBLE else ChangeRefusal.OTHER
    }

/** The server's reason for an account that can't be changed here because it is a team one. */
const val FIXED_STAFF = "staff"

/** How long a change can be changed back, as the server counts it. */
private const val UNDO_DAYS = 14L

/**
 * When the last change was made, epoch milliseconds, from the profile's [undoUntil], which is all it
 * says. Null once that time is over at [now], or with nothing to change back.
 */
fun accountChangedAt(
    undoUntil: String?,
    now: Long,
): Long? =
    instantOf(undoUntil)
        ?.takeIf { it.toEpochMilli() > now }
        ?.minus(UNDO_DAYS, ChronoUnit.DAYS)
        ?.toEpochMilli()

/** What a refused sign-in of a changed account says. */
data class MovedFacts(
    /** The account it was changed to, partly hidden by the server; empty where not said. */
    val movedTo: String,
    /** Until when it could be changed back, epoch milliseconds; null where this account never could. */
    val undoUntil: Long?,
    val canChangeBack: Boolean,
)

/** The [details] of account_moved, read at [now]. Changing back is offered only up to the named time. */
fun movedFacts(
    details: Map<String, String>,
    now: Long,
): MovedFacts {
    val until = instantOf(details["undo_until"])?.toEpochMilli()
    return MovedFacts(details["email"].orEmpty(), until, until != null && until > now)
}

/**
 * The old addresses this phone knows and what each is called now, after [from] became [to].
 * Whatever pointed at [from] follows, and [to] stops being an old one, so an undo makes no loop.
 */
fun renamedAccounts(
    former: Map<String, String>,
    from: String,
    to: String,
): Map<String, String> = former.mapValues { if (it.value == from) to else it.value } - to + (from to to)
