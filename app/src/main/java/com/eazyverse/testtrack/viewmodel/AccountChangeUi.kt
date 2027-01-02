package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.domain.FixedAccount

/** A Google account as a row shows it. [name] is empty where the phone does not know it. */
data class AccountFace(
    val email: String,
    val name: String = "",
    val photo: String? = null,
)

/** What the server's check found, for the last look before the change. Times are epoch milliseconds. */
data class ChangeFacts(
    val crewsRunning: Int,
    /** The new Google account has an empty TestTrack account, which is closed with [closedTix]. */
    val closesEmpty: Boolean,
    val closedTix: Int,
    val undoUntil: Long,
    val nextAt: Long,
    /** How long the old account can take the change back. */
    val undoDays: Int = 14,
)

/** The one line that says what went wrong, over a step that can be tried again. */
sealed interface AccountNote {
    /** Not the account that had to be confirmed. */
    data class WrongAccount(
        val chosen: String,
        val current: String,
    ) : AccountNote

    /** The new account chosen is the one already in use. */
    data object SameAccount : AccountNote

    /** The new account has its own TestTrack account with something in it. */
    data object AlreadyUsed : AccountNote

    /** Changing back: the account chosen is not the one that was changed. */
    data object NotTheOldAccount : AccountNote

    data object ChooserClosed : AccountNote

    data object NoGoogleAccount : AccountNote

    data object TookTooLong : AccountNote

    data object Offline : AccountNote

    /** Nothing was changed. [message] is the server's own sentence, or null for the screen's usual one. */
    data class Failed(
        val message: String? = null,
    ) : AccountNote

    /** Too many tries today, in the server's own [message]: nothing to press until tomorrow. */
    data class Limited(
        val message: String,
    ) : AccountNote

    /** No answer came, so it is not known whether it was changed. Trying again finds out. */
    data object NoAnswer : AccountNote
}

/** Everything the "Change Google account" page can be showing. */
sealed interface AccountChangeUi {
    /** The From row is known; with [to], both are chosen and the server is checking them. */
    data class Loading(
        val from: AccountFace,
        val to: AccountFace? = null,
    ) : AccountChangeUi

    /** Step one: confirm the account in use. [to] stays after a "took too long". */
    data class Confirm(
        val from: AccountFace,
        val to: AccountFace? = null,
        val note: AccountNote? = null,
        /** Google is open or being waited on. */
        val busy: Boolean = false,
    ) : AccountChangeUi

    /** Step two: From is ticked, choose the new account. */
    data class Choose(
        val from: AccountFace,
        val to: AccountFace? = null,
        val note: AccountNote? = null,
        val busy: Boolean = false,
    ) : AccountChangeUi

    data class Review(
        val from: AccountFace,
        val to: AccountFace,
        val facts: ChangeFacts,
        val note: AccountNote? = null,
    ) : AccountChangeUi

    /** The change is on its way: the page cannot be closed. */
    data class Working(
        val from: AccountFace,
        val to: AccountFace,
        val facts: ChangeFacts,
    ) : AccountChangeUi

    data class Done(
        val account: AccountFace,
        val undoUntil: Long?,
        /** The keys of the testers groups the new address was not on. */
        val groupsToJoin: List<String>,
    ) : AccountChangeUi {
        /** Read as drawn, so it goes once they are joined. */
        val needsGroup: Boolean get() = groupsToJoin.any { !Session.isGroupMember(it) }
    }

    data class TooSoon(
        val nextAt: Long?,
        /** Set while the last change can still be undone. */
        val undoUntil: Long?,
    ) : AccountChangeUi

    data class NotPossible(
        val whose: FixedAccount = FixedAccount.GENERAL,
    ) : AccountChangeUi

    /** It was changed, and this phone was signed out with the rest: the sign-in sheet says so, over a page that leaves. */
    data object SignedOut : AccountChangeUi
}

/** What signing in with a changed account shows. */
sealed interface MovedUi {
    /** The Google account that was changed away from. */
    val account: AccountFace

    /** [account] has no address where it was asked for on a phone still signed in: see [MovedAccount.ask]. */
    data class CanChangeBack(
        override val account: AccountFace,
        /** The new address, partly hidden. May be empty. */
        val movedTo: String,
        val undoUntil: Long,
        val busy: Boolean = false,
        val note: AccountNote? = null,
        /** The new address in full, where the change was made on this phone: signing in with it comes first. */
        val signInWith: String = "",
    ) : MovedUi

    /** Too late, or never possible from this account: write to support. */
    data class Over(
        override val account: AccountFace,
        val movedTo: String,
        /** Null where there is no date to name. */
        val undoUntil: Long?,
        val signInWith: String = "",
        /** Only about signing in with [signInWith]. */
        val note: AccountNote? = null,
    ) : MovedUi

    /** [account] is the one a change went to, and it was taken back from there to [backTo], partly hidden. */
    data class Undone(
        override val account: AccountFace,
        val backTo: String,
    ) : MovedUi

    data class ChangedBack(
        override val account: AccountFace,
    ) : MovedUi
}
