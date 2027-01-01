package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * The sheet a crew row opens: what does not fit on the row itself. See CrewPageRows.kt.
 */

/** What a row's sheet is about, which decides its main button and its last option. */
enum class SheetKind { INSTALL, ASKED, TONIGHT, DONE }

/** The app a row's sheet is open for. */
data class RowSheet(
    val seat: CrewSeat,
    val kind: SheetKind,
    val app: CrewApp? = null,
)

/**
 * One app's sheet: who brought it, its sign-in for testers, the main thing to do with it, and the
 * rarer one, Report (or It won't install, for an app members are asked about). In the one
 * [PickerSheet] frame, with the app's icon before its name.
 */
@Composable
internal fun CrewRowSheet(
    sheet: RowSheet,
    crewName: String,
    actions: CrewActions,
    /** Report and Withdraw show: false for a volunteer the server does not let report. */
    canReport: Boolean = true,
    /** A volunteer's night is every app, so a report is said to let off this one only. */
    volunteer: Boolean = false,
    /** The crew the app is in, kept with its feedback. */
    crewId: String = "",
    onDismiss: () -> Unit,
) {
    val seat = sheet.seat
    val installed = actions.isInstalled(seat.packageName)

    val app = sheet.app
    // An update out: getting it is the main thing, opening the old copy the second.
    val update = app.takeIf { installed && app != null && olderHere(app, actions) }
    val notPlay = installed && actions.sideloaded(seat.packageName)

    PickerSheet(
        title = seat.appName,
        onDismiss = onDismiss,
        subtitle = tr(R.string.run_sheet_by, seat.owner, crewShown(crewName)),
        leading = { AppMark(seat.packageName, seat.appName, seat.icon, size = AppIconSize.Head) },
        footer = { then ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                update?.let {
                    ActionNote(updateLine(it, seat.owner))
                    Primary(tr(R.string.run_sheet_update_play), Modifier.fillMaxWidth()) { then { actions.onUpdateApp(it) } }
                }
                if (notPlay) ActionNote(tr(R.string.run_sheet_not_from_play))
                when {
                    !installed || notPlay ->
                        Primary(tr(R.string.run_sheet_install_play), Modifier.fillMaxWidth()) { then { actions.onInstall(seat) } }
                    // An open of it is refused until its feedback is in, so Open is not offered.
                    app?.feedbackLate == true -> LateFeedback(app, actions, second = update != null, then)
                    app != null && sheet.kind == SheetKind.TONIGHT ->
                        Primary(tr(R.string.run_open_app, seat.appName), Modifier.fillMaxWidth()) { then { actions.onOpen(app) } }
                    app != null && sheet.kind == SheetKind.DONE ->
                        Secondary(tr(R.string.run_sheet_open_again, seat.appName), Modifier.fillMaxWidth()) {
                            then { actions.onOpen(app) }
                        }
                    else -> Secondary(tr(R.string.run_sheet_open_page), Modifier.fillMaxWidth()) { then { actions.onInstall(seat) } }
                }
                if (app != null && !volunteer && installed && !notPlay && owesFeedback(app, actions)) {
                    InlineAction(tr(R.string.night_sheet_no_box), weight = FontWeight.SemiBold, fullWidth = true) {
                        then { actions.onFeedbackRun(listOf(feedbackStopOf(app, crewId, seat.icon, noBox = true))) }
                    }
                }
            }
        },
    ) { then ->
        Column(Modifier.fillMaxWidth()) {
            Text(
                tr(R.string.run_sheet_sign_in),
                Modifier.padding(top = 4.dp, bottom = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Tt.colors.text4,
            )
            TintBox {
                if (seat.notes.isNotBlank()) {
                    SignInDetails(seat.notes)
                } else {
                    Text(
                        tr(R.string.run_sheet_no_sign_in),
                        Modifier.padding(vertical = 6.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Tt.colors.text4,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            when {
                sheet.kind == SheetKind.ASKED && seat.myVote == null ->
                    SheetOption(
                        tr(R.string.run_sheet_wont_install),
                        trn(R.plurals.run_sheet_say_why, CrewRules.VOTES_TO_DECIDE, CrewRules.VOTES_TO_DECIDE, seat.owner),
                        Tone.BAD,
                    ) { then { actions.onVote(seat, false) } }
                sheet.kind == SheetKind.ASKED || !canReport -> Unit
                // During the run a report lets off only the night it is sent on; tomorrow the row
                // is owed again, and Report is back here if it is still broken.
                seat.reported ->
                    SheetOption(
                        tr(R.string.run_sheet_reported),
                        if (sheet.kind == SheetKind.INSTALL) {
                            tr(R.string.run_sheet_reported_before_run)
                        } else {
                            tr(
                                R.string.common_join_sentences,
                                tr(R.string.run_sheet_owner_has),
                                tr(if (volunteer) R.string.run_no_need_tonight else R.string.run_sheet_not_against),
                            )
                        },
                        Tone.WARN,
                        action = tr(R.string.run_action_withdraw),
                        onAction = { then { actions.onWithdrawReport(seat) } },
                        onClick = null,
                    )
                else ->
                    SheetOption(
                        tr(if (app?.reportedEarlier == true) R.string.run_action_report_again else R.string.run_sheet_report_problem),
                        if (sheet.kind == SheetKind.INSTALL) {
                            tr(R.string.run_sheet_problem_install)
                        } else {
                            tr(
                                R.string.common_join_sentences,
                                tr(R.string.run_sheet_problem_run),
                                tr(if (volunteer) R.string.run_no_need_tonight else R.string.run_sheet_stops_counting),
                            )
                        },
                        Tone.BAD,
                    ) { then { actions.onReport(seat) } }
            }
        }
    }
}

/** Its feedback is not in and no picture of it is on the way. */
private fun owesFeedback(
    app: CrewApp,
    actions: CrewActions,
): Boolean = !app.feedbackSent && !app.reported && !feedbackGoing(app, actions)

/** The main button of an app whose feedback has to go first; [second] under an update, which comes before it. */
@Composable
private fun LateFeedback(
    app: CrewApp,
    actions: CrewActions,
    second: Boolean,
    then: (() -> Unit) -> Unit,
) {
    val upload = actions.feedbackUpload(app.id)
    if (upload != null && !upload.failed) {
        Primary(tr(R.string.night_feedback_going), busy = true, busyKeepsFill = true) {}
        return
    }
    ActionNote(tr(R.string.night_ask_late))
    val words = tr(if (upload == null) R.string.night_ask_write else R.string.night_unsent_button)
    val act = { then { if (upload == null) actions.onFeedback(app) else actions.onRetryFeedback(app) } }
    if (second) Secondary(words, Modifier.fillMaxWidth(), onClick = act) else Primary(words, onClick = act)
}

/** Why the button under it is what it is. */
@Composable
private fun ActionNote(text: String) =
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = Tt.colors.text2,
    )

/** The sheet of the app in [seatId], as its row would open it; none where that row is not on the page. */
@Composable
internal fun NamedSeatSheet(
    crew: Crew,
    seatId: String,
    actions: CrewActions,
    onDismiss: () -> Unit,
) {
    val sheet = rowSheetOf(crew, seatId)
    if (sheet == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    CrewRowSheet(sheet, crew.name, actions, canReport = crew.canReport, volunteer = crew.volunteer != null, crew.id, onDismiss)
}

/** What the row of somebody else's app opens, while the reader still has that app to install or open. */
internal fun rowSheetOf(
    crew: Crew,
    seatId: String,
): RowSheet? {
    val seat = crew.seats.firstOrNull { it.id == seatId && !it.mine } ?: return null
    if (crew.out || crew.nightsDone) return null
    if (crew.phase == CrewPhase.LOBBY || crew.volunteerWaiting) {
        return when (seat.state) {
            SeatState.CHECKING -> RowSheet(seat, if (crew.mayVote) SheetKind.ASKED else SheetKind.INSTALL)
            SeatState.CONFIRMED -> RowSheet(seat, SheetKind.INSTALL)
            else -> null
        }
    }
    if (crew.phase != CrewPhase.RUN) return null
    val app = (crew.apps + crew.optional).firstOrNull { it.id == seatId } ?: return null
    return RowSheet(seat, if (app.done || app.reported) SheetKind.DONE else SheetKind.TONIGHT, app)
}

/** The rarer thing a sheet offers, as one row with its icon and what it does. */
@Composable
private fun SheetOption(
    title: String,
    line: String,
    tone: Tone,
    /** A small button at the end of the title row, such as Withdraw on a report. */
    action: String? = null,
    onAction: () -> Unit = {},
    onClick: (() -> Unit)?,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .tileFrame(onClick = onClick, fill = Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Lucide.Flag, null, Modifier.size(17.dp), tint = tone.ink())
            Text(
                title,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                fontWeight = FontWeight.SemiBold,
                color = tone.ink(),
            )
            action?.let { InlineAction(it, onClick = onAction) }
        }
        Spacer(Modifier.height(3.dp))
        Text(line, style = MaterialTheme.typography.bodySmall, color = Tt.colors.text4)
    }
}
