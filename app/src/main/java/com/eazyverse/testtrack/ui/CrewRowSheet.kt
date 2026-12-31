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
    onDismiss: () -> Unit,
) {
    val seat = sheet.seat
    val installed = actions.isInstalled(seat.packageName)

    PickerSheet(
        title = seat.appName,
        onDismiss = onDismiss,
        subtitle = tr(R.string.run_sheet_by, seat.owner, crewShown(crewName)),
        skipHalf = true,
        leading = { AppMark(seat.packageName, seat.appName, seat.icon, size = AppIconSize.Head) },
    ) { then ->
        Column(Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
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
            val app = sheet.app
            // An update out: getting it is the main thing, opening the old copy the second.
            if (installed && app != null && olderHere(app, actions)) {
                Text(
                    updateLine(app, seat.owner),
                    Modifier.padding(bottom = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Tt.colors.text2,
                )
                Primary(tr(R.string.run_sheet_update_play), Modifier.fillMaxWidth()) { then { actions.onUpdateApp(app) } }
                Spacer(Modifier.height(10.dp))
            }
            val notPlay = installed && actions.sideloaded(seat.packageName)
            if (notPlay) {
                Text(
                    tr(R.string.run_sheet_not_from_play),
                    Modifier.padding(bottom = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Tt.colors.text2,
                )
            }
            when {
                !installed || notPlay ->
                    Primary(tr(R.string.run_sheet_install_play), Modifier.fillMaxWidth()) { then { actions.onInstall(seat) } }
                app != null && sheet.kind == SheetKind.TONIGHT ->
                    Primary(
                        tr(R.string.run_open_app, seat.appName),
                        Modifier.fillMaxWidth(),
                    ) { then { actions.onOpen(app) } }
                app != null && sheet.kind == SheetKind.DONE ->
                    Secondary(tr(R.string.run_sheet_open_again, seat.appName), Modifier.fillMaxWidth()) {
                        then { actions.onOpen(app) }
                    }
                else -> Secondary(tr(R.string.run_sheet_open_page), Modifier.fillMaxWidth()) { then { actions.onInstall(seat) } }
            }
            Spacer(Modifier.height(12.dp))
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
                        tr(R.string.run_sheet_report_problem),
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
    CrewRowSheet(sheet, crew.name, actions, canReport = crew.canReport, volunteer = crew.volunteer != null, onDismiss)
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
