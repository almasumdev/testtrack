package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.UserPlus
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.AccountNote
import com.eazyverse.testtrack.viewmodel.MovedAccount
import com.eazyverse.testtrack.viewmodel.MovedUi

/*
 * Signing in with a Google account that was changed to another one. It is a state of the sign-in sheet
 * (SignInSheet.kt), which draws these in its own frame.
 */

/** Everything the sheet can do about a changed account. */
internal class MovedActions(
    val onChangeBack: () -> Unit = {},
    val onAddAccount: () -> Unit = {},
    val onAnother: () -> Unit = {},
    /** Signs in with this address and no other. */
    val onSignInWith: (String) -> Unit = {},
    val onSupport: () -> Unit = {},
    val onOk: () -> Unit = {},
)

/**
 * Opens the sign-in sheet by itself when the account on this phone turns out to be changed, which
 * another phone can do with nothing tapped here. A sign-in sheet that is already up says it instead.
 * Not while [free] is false, such as under the update screen.
 */
@Composable
internal fun MovedAccountHost(free: Boolean) {
    var open by remember { mutableStateOf(false) }
    val due = free && MovedAccount.ui != null && SignInPlace.open == 0
    LaunchedEffect(due) { if (due) open = true }
    if (open) SignInSheet(reason = StartReason, onDismiss = { open = false }, onSignedIn = { open = false })
}

internal fun movedTitle(ui: MovedUi): String =
    tr(
        when {
            ui is MovedUi.ChangedBack -> R.string.account_back_title
            ui is MovedUi.Undone -> R.string.account_undone_title
            ui.unnamed -> if (ui is MovedUi.Over) R.string.account_over_title else R.string.account_undo_title
            else -> R.string.account_moved_title
        },
    )

/** Asked for from the You page, on a phone that does not know which account the old one is. */
private val MovedUi.unnamed: Boolean get() = account.email.isEmpty()

@Composable
internal fun MovedLead(ui: MovedUi) {
    val t = Tt.colors
    when (ui) {
        is MovedUi.CanChangeBack, is MovedUi.Undone -> IconTile(Lucide.ArrowLeftRight)
        is MovedUi.Over -> IconTile(Lucide.Hourglass, tone = Tone.WARN, ground = t.warnBg)
        is MovedUi.ChangedBack -> IconTile(Lucide.Check, tone = Tone.OK, ground = t.okBg)
    }
}

/** What is under the title: what can be done, the account, and doing it. */
@Composable
internal fun MovedBody(
    ui: MovedUi,
    actions: MovedActions,
) {
    val back = ui is MovedUi.ChangedBack
    Text(movedLine(ui), style = AccountWords, color = Tt.colors.text2)
    if (!ui.unnamed) {
        Spacer(Modifier.height(16.dp))
        AccountRow(
            name = ui.account.email,
            email = movedUnder(ui),
            photo = ui.account.photo,
            lineColor = if (back) Tt.colors.ok else Tt.colors.text3,
            whole = true,
        )
    }
    when (ui) {
        is MovedUi.CanChangeBack -> ChangeBack(ui, actions)
        is MovedUi.Over -> {
            NoteOrGap(ui.note, ui.unnamed)
            when {
                ui.signInWith.isNotEmpty() -> {
                    Primary(signInWith(ui.signInWith), onClick = { actions.onSignInWith(ui.signInWith) })
                    AccountLink(tr(R.string.account_support), onClick = actions.onSupport)
                }
                // Still signed in here, so no other account is offered.
                ui.unnamed -> {
                    Primary(tr(R.string.account_support), onClick = actions.onSupport)
                    AccountLink(tr(R.string.sys_ok), onClick = actions.onOk)
                }
                else -> {
                    Primary(tr(R.string.account_support), onClick = actions.onSupport)
                    AccountLink(tr(R.string.account_moved_another), onClick = actions.onAnother)
                }
            }
        }
        is MovedUi.Undone -> {
            Spacer(Modifier.height(20.dp))
            Primary(tr(R.string.account_moved_another), onClick = actions.onAnother)
            AccountLink(tr(R.string.account_support), onClick = actions.onSupport)
        }
        is MovedUi.ChangedBack -> {
            Spacer(Modifier.height(20.dp))
            Primary(tr(R.string.sys_ok), onClick = actions.onOk)
        }
    }
}

/** What is between the account and the button: [note] where there is one. */
@Composable
private fun NoteOrGap(
    note: AccountNote?,
    unnamed: Boolean,
) {
    if (note == null) return Spacer(Modifier.height(20.dp))
    Spacer(Modifier.height(12.dp))
    AccountNoteBox(note, movedNote(note, unnamed))
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun ChangeBack(
    ui: MovedUi.CanChangeBack,
    actions: MovedActions,
) {
    val note = ui.note
    NoteOrGap(note, ui.unnamed)
    val limited = note is AccountNote.Limited
    // Another account was picked for signing in, which leaves that as the thing to do.
    val otherPicked = note is AccountNote.WrongAccount && note.current == ui.signInWith
    if (ui.signInWith.isNotEmpty() && (limited || note == null || otherPicked) && !ui.busy) {
        // It was changed on this phone and only the answer was lost, so going on is the likely wish.
        Primary(signInWith(ui.signInWith), onClick = { actions.onSignInWith(ui.signInWith) })
        if (limited) AccountLink(tr(R.string.account_support), onClick = actions.onSupport)
        if (!limited) AccountLink(tr(R.string.account_moved_back), onClick = actions.onChangeBack)
        return
    }
    if (limited) {
        // Nothing more to try today.
        Primary(tr(R.string.sys_ok), onClick = actions.onOk)
        AccountLink(tr(R.string.account_support), onClick = actions.onSupport)
        return
    }
    val add = note == AccountNote.NoGoogleAccount
    // Another account was picked, or none: the button is still what it was.
    val same =
        when (note) {
            null, is AccountNote.WrongAccount, AccountNote.ChooserClosed, AccountNote.SameAccount, AccountNote.NotTheOldAccount -> true
            else -> false
        }
    Primary(
        tr(
            when {
                ui.busy -> if (ui.unnamed) R.string.account_working else R.string.account_moved_busy
                add -> R.string.sys_signin_add_account
                same -> if (ui.unnamed) R.string.account_undo else R.string.account_moved_back
                else -> R.string.common_try_again
            },
        ),
        busy = ui.busy,
        busyKeepsFill = true,
        mark = if (add) rememberVectorPainter(Lucide.UserPlus) else null,
        onClick = if (add) actions.onAddAccount else actions.onChangeBack,
    )
    if (add) {
        AccountLink(tr(R.string.common_try_again), onClick = actions.onChangeBack)
    } else if (ui.unnamed) {
        // Still signed in here, so no other account is offered: only help, for an old one that is lost.
        AccountLink(tr(R.string.account_support), enabled = !ui.busy, onClick = actions.onSupport)
    } else {
        AccountLink(tr(R.string.account_moved_another), enabled = !ui.busy, onClick = actions.onAnother)
    }
}

private fun movedLine(ui: MovedUi): String =
    when (ui) {
        is MovedUi.CanChangeBack ->
            tr(if (ui.unnamed) R.string.account_undo_line else R.string.account_moved_line, dayAndYear(ui.undoUntil))
        is MovedUi.Over ->
            ui.undoUntil?.let { tr(R.string.account_moved_over, dayAndYear(it)) } ?: tr(R.string.account_moved_over_undated)
        is MovedUi.Undone ->
            if (ui.backTo.isBlank()) tr(R.string.account_undone_plain) else tr(R.string.account_undone_line, ui.backTo.isolated())
        is MovedUi.ChangedBack -> tr(R.string.account_back_line)
    }

/** The line under the address: where it went, unless the server did not say. */
private fun movedUnder(ui: MovedUi): String =
    when (ui) {
        is MovedUi.CanChangeBack -> changedTo(ui.signInWith.ifEmpty { ui.movedTo })
        is MovedUi.Over -> changedTo(ui.signInWith.ifEmpty { ui.movedTo })
        is MovedUi.Undone -> ""
        is MovedUi.ChangedBack -> tr(R.string.account_yours)
    }

private fun signInWith(address: String) = tr(R.string.account_sign_in_with, address.isolated())

private fun changedTo(address: String) = if (address.isBlank()) "" else tr(R.string.account_moved_to, address.isolated())

/** A note in the words of changing back; the rest are said as on the page. */
private fun movedNote(
    note: AccountNote,
    unnamed: Boolean,
): String =
    when {
        note == AccountNote.TookTooLong -> tr(R.string.account_moved_slow)
        // The rest speak of "this account", which is not on the sheet then.
        unnamed -> noteWords(note)
        note == AccountNote.NoAnswer -> tr(R.string.account_moved_no_answer)
        note is AccountNote.Failed -> note.message ?: tr(R.string.account_moved_failed)
        else -> noteWords(note)
    }
