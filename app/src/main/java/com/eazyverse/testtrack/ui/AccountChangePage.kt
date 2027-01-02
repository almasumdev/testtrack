package com.eazyverse.testtrack.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.UserPlus
import com.composables.icons.lucide.Users
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.FixedAccount
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.findActivity
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.AccountChangeUi
import com.eazyverse.testtrack.viewmodel.AccountChangeViewModel
import com.eazyverse.testtrack.viewmodel.AccountFace
import com.eazyverse.testtrack.viewmodel.AccountNote
import com.eazyverse.testtrack.viewmodel.ChangeFacts
import com.eazyverse.testtrack.viewmodel.MovedAccount
import com.eazyverse.testtrack.viewmodel.MovedUi
import mkit.ui.SectionHeading as KitHeading

/** Everything the page can do. */
internal class AccountChangeActions(
    val onBack: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onAddAccount: () -> Unit = {},
    val onCannotUse: () -> Unit = {},
    val onJoinGroup: (List<String>) -> Unit = {},
    val onSupport: () -> Unit = {},
    /** "Change it back", with until when it can be. */
    val onUndo: (Long) -> Unit = {},
    /** Later, OK and the X on the last page. */
    val onLeave: () -> Unit = {},
)

/**
 * Changing the Google account, from the You page: confirm the one in use, choose the new one, look,
 * change. Every step is the same page, with the two accounts at the top filling in.
 *
 * The view model belongs to this page's back stack entry, so leaving the page closes it and a rotation
 * does not.
 */
@Composable
fun AccountChangeScreen(
    onLeave: () -> Unit,
    vm: AccountChangeViewModel = viewModel(),
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val membership = rememberMembership()
    LaunchedEffect(vm) { vm.start(context) }
    LifecycleStartEffect(vm) {
        vm.shown(context)
        onStopOrDispose { vm.hidden() }
    }
    // Signed out by the change, or changed back in the sheet: this page is about neither any more.
    val over = vm.ui == AccountChangeUi.SignedOut || MovedAccount.ui is MovedUi.ChangedBack
    LaunchedEffect(over) { if (over) onLeave() }
    val askLock = rememberPhoneLock { vm.lockAnswered(activity, it) }

    // "I can't use this Google account": what it leads to is the same page as an account that can't be
    // changed, and Back from it is step one again.
    var cannot by rememberSaveable { mutableStateOf(false) }
    val working = vm.ui is AccountChangeUi.Working
    // One that is on its way cannot be left, by the system's Back either.
    BackHandler(enabled = working || cannot) { if (!working) cannot = false }

    AccountChangeBody(
        ui = if (cannot) AccountChangeUi.NotPossible() else vm.ui,
        actions =
            AccountChangeActions(
                onBack = { if (cannot) cannot = false else onLeave() },
                onNext = { vm.next(activity, askLock) },
                onAddAccount = { addGoogleAccount(context) },
                onCannotUse = { cannot = true },
                onJoinGroup = { membership.startJoin(it) },
                onSupport = { writeAboutAccount(context, vm.address) },
                onUndo = MovedAccount::ask,
                onLeave = onLeave,
            ),
    )
}

/** The page drawn from its state, so every one of them can be put in front of a test. */
@Composable
internal fun AccountChangeBody(
    ui: AccountChangeUi?,
    actions: AccountChangeActions = AccountChangeActions(),
) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            PageBar(
                tr(R.string.account_change_title),
                actions.onBack,
                close = ui is AccountChangeUi.Done,
                canLeave = ui !is AccountChangeUi.Working,
            )
        },
    ) { bar ->
        when (ui) {
            null, AccountChangeUi.SignedOut -> Unit
            is AccountChangeUi.Done -> {
                val join = ui.needsGroup
                FootedPage(bar, top = { DoneTop(ui) }, foot = { DoneFoot(ui, join, actions) })
            }
            is AccountChangeUi.TooSoon -> FootedPage(bar, top = { TooSoonTop(ui) }, foot = { TooSoonFoot(ui, actions) })
            is AccountChangeUi.NotPossible ->
                FootedPage(
                    bar,
                    top = {
                        AccountOutcome(
                            Prop.Lock,
                            tr(R.string.account_fixed_title),
                            listOf(AnnotatedString(tr(fixedLine(ui.whose)))),
                        )
                    },
                    foot = {
                        // Support can't change the main admin account either.
                        if (ui.whose != FixedAccount.SUPER_ADMIN) {
                            Primary(tr(R.string.account_support), onClick = actions.onSupport)
                            AccountLinkRoom()
                        }
                    },
                )
            else -> {
                val step = stepOf(ui)
                FootedPage(bar, top = { StepTop(step, actions.onSupport) }, foot = { StepFoot(step, actions) })
            }
        }
    }
}

private fun fixedLine(whose: FixedAccount): Int =
    when (whose) {
        FixedAccount.GENERAL -> R.string.account_fixed_line
        FixedAccount.TEAM -> R.string.account_fixed_team
        FixedAccount.SUPER_ADMIN -> R.string.account_fixed_super
    }

// ---- the steps -------------------------------------------------------------------------------

/** The main button of a step. */
private enum class StepButton(
    val label: Int,
    val busy: Boolean = false,
) {
    CONFIRM(R.string.account_confirm),
    CHOOSE(R.string.account_choose),
    CHANGE(R.string.account_change_title),
    AGAIN(R.string.common_try_again),
    ADD(R.string.sys_signin_add_account),
    OK(R.string.sys_ok),
    CHECKING(R.string.account_checking, busy = true),
    CHANGING(R.string.account_working, busy = true),
}

/** The quiet link under it. */
private enum class StepLink(
    val label: Int,
) {
    CANNOT_USE(R.string.account_cannot_use),
    AGAIN(R.string.common_try_again),
}

/** One look of the page while the accounts are being chosen, checked or changed. */
private class AccountStep(
    val from: AccountFace,
    val to: AccountFace?,
    val button: StepButton,
    val fromMark: SlotMark? = null,
    val toMark: SlotMark? = null,
    val facts: ChangeFacts? = null,
    val note: AccountNote? = null,
    /** Over the button while there is no note. */
    val hint: String? = null,
    val link: StepLink? = null,
)

private fun stepOf(ui: AccountChangeUi): AccountStep =
    when (ui) {
        is AccountChangeUi.Loading ->
            if (ui.to == null) {
                confirm(ui.from, null, null, busy = true)
            } else {
                choose(ui.from, ui.to, null, busy = true)
            }
        is AccountChangeUi.Confirm -> confirm(ui.from, ui.to, ui.note, ui.busy)
        is AccountChangeUi.Choose -> choose(ui.from, ui.to, ui.note, ui.busy)
        is AccountChangeUi.Review ->
            AccountStep(
                ui.from,
                ui.to,
                button(ui.note, busy = false, StepButton.CHANGE),
                SlotMark.OK,
                SlotMark.OK,
                ui.facts,
                ui.note,
            )
        is AccountChangeUi.Working ->
            AccountStep(
                ui.from,
                ui.to,
                StepButton.CHANGING,
                SlotMark.OK,
                SlotMark.OK,
                ui.facts,
                hint = tr(R.string.account_working_hint),
            )
        is AccountChangeUi.Done, is AccountChangeUi.TooSoon, is AccountChangeUi.NotPossible, AccountChangeUi.SignedOut ->
            error("not a step")
    }

private fun confirm(
    from: AccountFace,
    to: AccountFace?,
    note: AccountNote?,
    busy: Boolean,
) = AccountStep(
    from,
    to,
    button(note, busy, StepButton.CONFIRM),
    toMark = SlotMark.OK.takeIf { to != null },
    note = note,
    hint = tr(R.string.account_confirm_hint, from.email.isolated()),
    link =
        when {
            note == AccountNote.NoGoogleAccount -> StepLink.AGAIN
            // Confirmed once already, so it can be used.
            to != null -> null
            else -> StepLink.CANNOT_USE
        },
)

private fun choose(
    from: AccountFace,
    to: AccountFace?,
    note: AccountNote?,
    busy: Boolean,
) = AccountStep(
    from,
    to,
    button(note, busy, StepButton.CHOOSE),
    fromMark = SlotMark.OK,
    // Ticked only once it is checked.
    toMark = SlotMark.WARN.takeIf { note == AccountNote.AlreadyUsed },
    note = note,
    // Nothing about finding an account under one that was found.
    hint = if (to == null) tr(R.string.account_choose_hint) else null,
    link = StepLink.AGAIN.takeIf { note == AccountNote.NoGoogleAccount },
)

private fun button(
    note: AccountNote?,
    busy: Boolean,
    usual: StepButton,
): StepButton =
    when {
        busy -> StepButton.CHECKING
        note == AccountNote.NoGoogleAccount -> StepButton.ADD
        // Nothing more to try today.
        note is AccountNote.Limited -> StepButton.OK
        note == AccountNote.Offline || note is AccountNote.Failed || note == AccountNote.NoAnswer -> StepButton.AGAIN
        else -> usual
    }

@Composable
private fun StepTop(
    step: AccountStep,
    onSupport: () -> Unit,
) {
    AccountsCard {
        AccountSlot(tr(R.string.account_from), step.from, step.fromMark)
        AccountSlot(tr(R.string.account_to), step.to, step.toMark, joined = true)
    }
    AccountLine(Lucide.Check, tr(R.string.account_stays), Modifier.padding(start = 4.dp, top = 16.dp, end = 4.dp))
    if (step.facts != null && step.to != null) WhatChanges(step.facts, step.to, changing = step.button.busy, onSupport)
}

@Composable
private fun WhatChanges(
    facts: ChangeFacts,
    to: AccountFace,
    changing: Boolean,
    onSupport: () -> Unit,
) {
    KitHeading(tr(R.string.account_what_changes))
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AccountLine(Lucide.Smartphone, tr(R.string.account_phones_out))
        AccountLine(Lucide.Undo2.mirrored(), tr(R.string.account_undo_until, dayAndYear(facts.undoUntil)))
        AccountLine(Lucide.Calendar, tr(R.string.account_next_from, dayAndYear(facts.nextAt)))
    }
    Column(Modifier.fillMaxWidth().padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (facts.crewsRunning > 0) AccountNoteBox(Lucide.Users, Tone.WARN, tr(R.string.account_keep_old))
        if (facts.closesEmpty) AccountNoteBox(Lucide.Info, Tone.WARN, tr(R.string.account_closes_empty, to.email.isolated()))
        SharedAccountNote(facts.undoDays, enabled = !changing, onSupport)
    }
}

@Composable
private fun StepFoot(
    step: AccountStep,
    actions: AccountChangeActions,
) {
    if (step.note != null) {
        AccountNoteBox(step.note, noteWords(step.note))
        Spacer(Modifier.height(14.dp))
    } else if (step.hint != null) {
        Text(step.hint, Modifier.fillMaxWidth(), style = AccountWords, color = Tt.colors.text2, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
    }
    val add = step.button == StepButton.ADD
    Primary(
        tr(step.button.label),
        busy = step.button.busy,
        busyKeepsFill = true,
        mark = if (add) rememberVectorPainter(Lucide.UserPlus) else null,
        onClick =
            when (step.button) {
                StepButton.ADD -> actions.onAddAccount
                StepButton.OK -> actions.onLeave
                else -> actions.onNext
            },
    )
    if (step.link == null) {
        AccountLinkRoom()
    } else {
        val again = step.link == StepLink.AGAIN
        AccountLink(tr(step.link.label), enabled = !step.button.busy, onClick = if (again) actions.onNext else actions.onCannotUse)
    }
}

// ---- how it ended ----------------------------------------------------------------------------

@Composable
private fun DoneTop(done: AccountChangeUi.Done) {
    AccountOutcome(Prop.Seal, tr(R.string.account_done_title), listOfNotNull(done.undoUntil?.let(::undoHow)))
    AccountsCard(Modifier.padding(top = 24.dp)) {
        AccountSlot(tr(R.string.account_yours), done.account, SlotMark.OK)
    }
}

@Composable
private fun DoneFoot(
    done: AccountChangeUi.Done,
    join: Boolean,
    actions: AccountChangeActions,
) {
    if (!join) {
        Primary(tr(R.string.sys_ok), onClick = actions.onLeave)
        AccountLinkRoom()
        return
    }
    AccountNoteBox(Lucide.Users, Tone.WARN, tr(R.string.account_need_group))
    Spacer(Modifier.height(14.dp))
    Primary(tr(R.string.account_join_group), onClick = { actions.onJoinGroup(done.groupsToJoin) })
    AccountLink(tr(R.string.account_later), onClick = actions.onLeave)
}

@Composable
private fun TooSoonTop(ui: AccountChangeUi.TooSoon) {
    val next =
        ui.nextAt?.let { strong(R.string.account_soon_from, dayAndYear(it)) }
            ?: AnnotatedString(tr(R.string.account_soon_later))
    AccountOutcome(Prop.Clock, tr(R.string.account_soon_title), listOfNotNull(next, ui.undoUntil?.let(::undoHow)))
}

/** Changed back from here while it can be; after that there is only having read it. */
@Composable
private fun TooSoonFoot(
    ui: AccountChangeUi.TooSoon,
    actions: AccountChangeActions,
) {
    val until = ui.undoUntil
    if (until == null) {
        Primary(tr(R.string.sys_ok), onClick = actions.onLeave)
    } else {
        Primary(tr(R.string.account_undo), onClick = { actions.onUndo(until) })
    }
    AccountLinkRoom()
}

private fun undoHow(until: Long) = AnnotatedString(tr(R.string.account_undo_how, dayAndYear(until)))

// ---- previews --------------------------------------------------------------------------------

@Preview(name = "Light", widthDp = 360, heightDp = 800)
@Preview(name = "Dark", widthDp = 360, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Text 1.5", widthDp = 360, heightDp = 800, fontScale = 1.5f)
@Composable
private fun AccountChangePreview() =
    TestTrackTheme {
        AccountChangeBody(
            AccountChangeUi.Review(
                AccountFace("sam.taylor@example.com", "Sam Taylor"),
                AccountFace("sam.new@example.com", "Sam Taylor"),
                ChangeFacts(1, closesEmpty = false, closedTix = 0, undoUntil = 1_800_000_000_000, nextAt = 1_801_400_000_000),
            ),
        )
    }
