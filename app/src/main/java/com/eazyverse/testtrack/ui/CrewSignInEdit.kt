package com.eazyverse.testtrack.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.AskFailure
import com.eazyverse.testtrack.viewmodel.CrewExtrasViewModel
import com.eazyverse.testtrack.viewmodel.SeatSignInEdit
import com.eazyverse.testtrack.viewmodel.signInChanged

/*
 * The owner's sign-in for testers after the seat is taken: what the crew sees now and the way to
 * change it, on the crew's page and on the app's own. The questions are the seat page's.
 */

/** The owner's own app, while its crew fills, waits to start or runs: the server refuses it otherwise. */
internal fun canEditSignIn(
    crew: Crew,
    seat: CrewSeat,
): Boolean =
    seat.mine &&
        crew.volunteer == null &&
        (seat.state == SeatState.CHECKING || seat.state == SeatState.CONFIRMED) &&
        (crew.phase == CrewPhase.LOBBY || crew.phase == CrewPhase.RUN)

/** An open row's sheet with the sign-in as [crew] has it now: its owner may change it while the sheet is open. */
internal fun RowSheet.withSignInOf(crew: Crew): RowSheet =
    crew.seats.firstOrNull { it.id == seat.id }?.let { copy(seat = seat.copy(notes = it.notes)) } ?: this

/** The app's sign-in as its testers see it, with Edit, or that none is needed, with Add. */
@Composable
internal fun SeatSignInCard(
    notes: String,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit,
) {
    val none = notes.isBlank()
    CrewCard(modifier) {
        ToolRow(
            Lucide.KeyRound,
            tr(R.string.seat_signin_edit_title),
            tr(if (none) R.string.seat_signin_edit_none else R.string.seat_signin_edit_seen),
        ) {
            RowPill(tr(if (none) R.string.seat_signin_edit_add else R.string.seat_signin_edit_change), PillKind.SOFT, onClick = onEdit)
        }
        if (!none) {
            Spacer(Modifier.height(8.dp))
            SignInDetails(notes)
        }
    }
}

/** The sheet for the sign-in being changed, wherever [SeatSignInCard] is shown. */
@Composable
internal fun SeatSignInHost(
    extras: CrewExtrasViewModel,
    vm: CrewViewModel,
) {
    val context = LocalContext.current.applicationContext
    val edit = extras.signIn ?: return
    SeatSignInSheet(
        edit = edit,
        busy = extras.busy,
        running = vm.crews.any { crew -> crew.phase == CrewPhase.RUN && crew.seats.any { it.id == edit.seat.id } },
        onSave = { extras.saveSignIn(changed = { id, notes -> vm.signInChanged(id, notes) }, reload = { vm.load(context) }) },
        onDismiss = extras::closeSignIn,
    )
}

/** The seat page's question and fields, filled in with what the crew has, and Save once something changed. */
@Composable
internal fun SeatSignInSheet(
    edit: SeatSignInEdit,
    busy: Boolean,
    /** The crew is testing now, so the change is said to reach them at once. */
    running: Boolean,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val seat = edit.seat
    PickerSheet(
        title = tr(R.string.seat_signin_edit_title),
        subtitle = seat.appName,
        onDismiss = onDismiss,
        skipHalf = true,
        fitMax = 0.92f,
        leading = { AppMark(seat.packageName, seat.appName, seat.icon, size = 44.dp) },
    ) { close ->
        // From here rather than the save itself: a save can end after the phone was turned.
        LaunchedEffect(edit.saved) { if (edit.saved) close {} }
        SeatSignInForm(edit, busy, running, onSave)
    }
}

@Composable
private fun ColumnScope.SeatSignInForm(
    edit: SeatSignInEdit,
    busy: Boolean,
    running: Boolean,
    onSave: () -> Unit,
) {
    val draft = edit.draft
    Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())) {
        edit.oldNote?.let { old ->
            TintBox { SignInDetails(old) }
            Spacer(Modifier.height(8.dp))
            Text(tr(R.string.seat_signin_edit_old), style = TextStyles.SmallBody, color = Tt.colors.text2)
            Spacer(Modifier.height(16.dp))
        }
        SignInFields(
            needed = draft.needed,
            onNeeded = { edit.type(edit.draft.copy(needed = it)) },
            username = draft.username,
            onUsername = { edit.type(edit.draft.copy(username = it)) },
            password = draft.password,
            onPassword = { edit.type(edit.draft.copy(password = it)) },
            also = draft.also,
            onAlso = { edit.type(edit.draft.copy(also = it)) },
            enabled = !busy,
        )
        if (running) {
            Spacer(Modifier.height(12.dp))
            Text(tr(R.string.seat_signin_edit_now), style = TextStyles.SmallBody, color = Tt.colors.text2)
        }
        edit.error?.let {
            Spacer(Modifier.height(12.dp))
            FailureLine(AskFailure(tr(R.string.apps_edit_failed), it))
        }
    }
    Spacer(Modifier.height(18.dp))
    Primary(tr(R.string.apps_save), Modifier.fillMaxWidth(), busy = busy, enabled = edit.canSave, onClick = onSave)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun SignInEditPreview(dark: Boolean) =
    TestTrackTheme(darkTheme = dark) {
        val seat =
            CrewSeat("s1", "Pocket Budget", "", "com.example.budget", notes = signInNotes("test@example.com", "budget-demo", ""))
        Surface {
            Column {
                SeatSignInCard(seat.notes) {}
                SeatSignInForm(SeatSignInEdit(seat), busy = false, running = true) {}
            }
        }
    }

@Preview(name = "Sign-in, 360dp", widthDp = 360)
@Composable
private fun SignInEditLight() = SignInEditPreview(dark = false)

@Preview(name = "Sign-in, font 1.5", widthDp = 360, fontScale = 1.5f)
@Composable
private fun SignInEditBig() = SignInEditPreview(dark = false)

@Preview(name = "Sign-in, dark", widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SignInEditDark() = SignInEditPreview(dark = true)
