package com.eazyverse.testtrack.domain

import java.time.Duration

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
 * (404) is an answer, from a server without this feature, and so is a refused proof (401).
 */
fun answerLost(
    status: Int,
    code: String,
): Boolean = status >= 500 || status == 408 || (code == "unknown" && status != 404 && status != 401)

/** Why the server said no. */
enum class ChangeRefusal {
    TOO_SOON,
    NOT_POSSIBLE,
    SAME_ACCOUNT,
    IN_USE,
    WRONG_ACCOUNT,
    TOOK_TOO_LONG,
    UNDO_OVER,

    /** No more tries today. */
    LIMITED,
    OTHER,
}

/**
 * The refusal behind [status] and [code], for a failure that is not [answerLost]. [key] is its sentence's wording
 * key, which tells the day's limit from a short one.
 */
fun changeRefusal(
    status: Int,
    code: String,
    key: String = "",
): ChangeRefusal =
    when (code) {
        "account_change_wait" -> ChangeRefusal.TOO_SOON
        "account_fixed", "account_change_off" -> ChangeRefusal.NOT_POSSIBLE
        "same_account" -> ChangeRefusal.SAME_ACCOUNT
        "account_in_use" -> ChangeRefusal.IN_USE
        "wrong_account" -> ChangeRefusal.WRONG_ACCOUNT
        "fresh_sign_in_needed" -> ChangeRefusal.TOOK_TOO_LONG
        "rate_limited" -> if (key.isEmpty() || key == "limit.account_change") ChangeRefusal.LIMITED else ChangeRefusal.OTHER
        "undo_over" -> ChangeRefusal.UNDO_OVER
        else ->
            when (status) {
                404 -> ChangeRefusal.NOT_POSSIBLE
                // These calls send no session, so what the server did not take is a Google sign-in, too old by now.
                401 -> ChangeRefusal.TOOK_TOO_LONG
                else -> ChangeRefusal.OTHER
            }
    }

/** The refusals the server only gives to a change that it has not made. */
val NOT_CHANGED_CODES = setOf("account_in_use", "account_change_wait", "account_fixed")

/** The server's reason for an account that can't be changed here because it is a team one. */
const val FIXED_STAFF = "staff"

/** The same for the main admin account, which nobody can change. */
const val FIXED_SUPER_ADMIN = "super_admin"

/** Whose account it is that can't be changed here, for what the page says of it. */
enum class FixedAccount {
    /** Anyone's, for any other reason: support helps. */
    GENERAL,

    /** A team account, which a super admin changes. */
    TEAM,

    /** The main admin account, which always keeps its Google account. */
    SUPER_ADMIN,
}

/** The [FixedAccount] behind the server's [reason]. */
fun fixedAccount(reason: String?): FixedAccount =
    when (reason) {
        FIXED_STAFF -> FixedAccount.TEAM
        FIXED_SUPER_ADMIN -> FixedAccount.SUPER_ADMIN
        else -> FixedAccount.GENERAL
    }

/** How long a change can be changed back, as the server counts it. */
private const val UNDO_DAYS = 14L

/** The time the server names in [iso] as this phone's clock will read then, epoch milliseconds: see [ServerClock]. */
fun onPhoneMillis(
    iso: String?,
    ahead: Duration = ServerClock.ahead,
): Long? = instantOf(iso)?.let { ServerClock.onPhone(it, ahead).toEpochMilli() }

/**
 * When the last change was made, epoch milliseconds: [changedAt] as the profile says it, or counted
 * from its [undoUntil] where an older server does not. Null once that time is over at [now], or with
 * nothing to change back.
 */
fun accountChangedAt(
    undoUntil: String?,
    now: Long,
    changedAt: String? = null,
    ahead: Duration = ServerClock.ahead,
): Long? {
    val until = onPhoneMillis(undoUntil, ahead)?.takeIf { it > now } ?: return null
    return onPhoneMillis(changedAt, ahead) ?: (until - Duration.ofDays(UNDO_DAYS).toMillis())
}

/** What a refused sign-in of a changed account says. */
data class MovedFacts(
    /** The account it was changed to, partly hidden by the server; empty where not said. */
    val movedTo: String,
    /** Until when it could be changed back, epoch milliseconds; null where this account never could. */
    val undoUntil: Long?,
    val canChangeBack: Boolean,
    /** This is the account a change went to and was taken back from; [movedTo] is where it went back to. */
    val undone: Boolean = false,
)

/** The [details] of account_moved, read at [now]. Changing back is offered only up to the named time. */
fun movedFacts(
    details: Map<String, String>,
    now: Long,
    ahead: Duration = ServerClock.ahead,
): MovedFacts {
    val until = onPhoneMillis(details["undo_until"], ahead)
    val open = until != null && until > now
    return MovedFacts(details["email"].orEmpty(), until, open, undone = !open && details["undone"] == "true")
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
