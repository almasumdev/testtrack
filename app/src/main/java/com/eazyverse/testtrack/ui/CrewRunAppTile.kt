package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CloudUpload
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageCircle
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.FeedbackUpload

internal enum class CrewRunAppKind { REQUIRED, OPTIONAL, LEFT }

internal data class CrewRunAppEntry(
    val app: CrewApp,
    val kind: CrewRunAppKind,
)

/**
 * One list, including optional apps and installed apps that left, with no repeated seats: what still
 * needs opening, then the optional ones, the ones reported, the ones done, and the ones that left.
 */
internal fun crewRunAppEntries(
    crew: Crew,
    installed: (String) -> Boolean,
): List<CrewRunAppEntry> =
    (
        crew.apps.map { CrewRunAppEntry(it, CrewRunAppKind.REQUIRED) } +
            crew.optional.map { CrewRunAppEntry(it, CrewRunAppKind.OPTIONAL) } +
            crew.left.filter { installed(it.packageName) }.map { CrewRunAppEntry(it, CrewRunAppKind.LEFT) }
    ).distinctBy { it.app.id }.sortedBy { it.place }

/** Where an entry stands in the list; the crew's own order holds within each place. */
private val CrewRunAppEntry.place: Int
    get() =
        when {
            kind == CrewRunAppKind.LEFT -> 4
            app.done -> 3
            app.reported -> 2
            kind == CrewRunAppKind.OPTIONAL -> 1
            else -> 0
        }

/** The least screen width, in dp of plain-size text, that has room for Report beside the app's name. */
private const val REPORT_BESIDE_WIDTH = 300f

/** Testing and feedback share one app tile; its header still opens the sign-in sheet. */
@Composable
internal fun CrewRunAppTile(
    app: CrewApp,
    seat: CrewSeat,
    actions: CrewActions,
    onSheet: (RowSheet) -> Unit,
    kind: CrewRunAppKind = CrewRunAppKind.REQUIRED,
    /** The reader volunteers here: Play feedback stays with members. */
    volunteer: Boolean = false,
    /** Report and Withdraw show: a volunteer has them only when the server says so. */
    canReport: Boolean = !volunteer,
) {
    val left = kind == CrewRunAppKind.LEFT
    val reports = !left && !app.reported && canReport
    // On a narrow phone at big text Report beside the name leaves the name a few letters a line.
    val tight = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < REPORT_BESIDE_WIDTH
    val status = crewRunAppState(app, seat, kind, actions, canReport)
    var screenshotChoice by remember(app.id) { mutableStateOf(false) }
    val feedbackLine = !volunteer && !app.feedbackSent && !app.reported && kind == CrewRunAppKind.REQUIRED && !status.feedbackAction
    // The feedback line's button keeps its 48dp touch target, which already leaves about 15dp under the
    // words, so the card adds no bottom padding of its own there: the gap stays about the tile's own.
    val padding =
        PaddingValues(start = AppRowPadding, top = AppRowPadding, end = AppRowPadding, bottom = if (feedbackLine) 0.dp else AppRowPadding)
    CrewCard(modifier = Modifier.testTag("crew-run-app-${app.id}"), padding = padding) {
        AppRow(
            app.label,
            app.packageName,
            seat.icon,
            note = AnnotatedString(app.packageName.isolated()),
            noteCuts = true,
            end =
                if (reports && !tight) {
                    AppEnd.Own { ReportAction(app, seat, actions) }
                } else {
                    AppEnd.None
                },
            onClick =
                if (left) {
                    null
                } else {
                    { onSheet(RowSheet(seat, if (app.done || app.reported) SheetKind.DONE else SheetKind.TONIGHT, app)) }
                },
            framed = false,
            iconTag = "crew-app-icon-${app.id}",
            textTag = "crew-app-text-${app.id}",
        )
        if (reports && tight) {
            // Its 48dp touch target is already the gap to the line under it.
            ReportAction(app, seat, actions, Modifier.align(Alignment.End))
        } else {
            Spacer(Modifier.height(10.dp))
        }
        val band = if (status.does == RunAction.ADD_SCREENSHOT) status.copy(run = { screenshotChoice = true }) else status
        val busy = actions.busySeat == app.id || status.busy
        StatusLine(
            band.icon,
            band.text,
            tone = band.tone,
            info = band.explanation,
            band = true,
            actions =
                if (band.action != null || band.alternate != null) {
                    {
                        band.action?.let { InlineAction(it, busy = busy, onClick = band.run) }
                        band.alternate?.let { InlineAction(it, enabled = !busy, onClick = band.runAlternate) }
                    }
                } else {
                    null
                },
        )
        if (feedbackLine) FeedbackAction(app, actions)
    }
    if (screenshotChoice) {
        CrewScreenshotChoice(app, actions) { screenshotChoice = false }
    }
}

@Composable
private fun ReportAction(
    app: CrewApp,
    seat: CrewSeat,
    actions: CrewActions,
    modifier: Modifier = Modifier,
) = InlineAction(tr(R.string.run_action_report), modifier, leading = Lucide.Flag, enabled = !app.reported) { actions.onReport(seat) }

@Composable
private fun FeedbackAction(
    app: CrewApp,
    actions: CrewActions,
) {
    val upload = actions.feedbackUpload(app.id)
    if (LocalDensity.current.fontScale > 1.3f) {
        Column(Modifier.fillMaxWidth()) {
            FeedbackLabel(app, upload, Modifier.fillMaxWidth())
            Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FeedbackButton(app, upload, actions)
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FeedbackLabel(app, upload, Modifier.weight(1f))
        FeedbackButton(app, upload, actions)
    }
}

/** Write, busy while the picture goes up (nothing to tap), Retry when it did not go, or nothing once sent. */
@Composable
private fun FeedbackButton(
    app: CrewApp,
    upload: FeedbackUpload?,
    actions: CrewActions,
) {
    when {
        upload == null -> InlineAction(tr(R.string.run_action_write), enabled = actions.busySeat != app.id) { actions.onFeedback(app) }
        upload.failed -> InlineAction(tr(R.string.common_retry)) { actions.onRetryFeedback(app) }
        // Nothing to tap, but the line keeps the height the button gave it, so the tile never jumps.
        upload.sent -> Spacer(Modifier.height(48.dp))
        else -> InlineAction(tr(R.string.run_action_write), busy = true) {}
    }
}

@Composable
private fun FeedbackLabel(
    app: CrewApp,
    upload: FeedbackUpload?,
    modifier: Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val failed = upload?.failed == true
        val sent = upload?.sent == true
        val ink =
            when {
                sent -> Tt.colors.ok
                app.feedbackLate || failed -> Tt.colors.warn
                else -> Tt.colors.text2
            }
        val icon =
            when {
                failed -> Lucide.TriangleAlert
                sent -> Lucide.CircleCheck
                upload != null -> Lucide.CloudUpload
                else -> Lucide.MessageCircle
            }
        Icon(icon, null, Modifier.size(14.dp), tint = ink)
        Spacer(Modifier.width(7.dp))
        val quiet = SpanStyle(color = Tt.colors.text3)
        Text(
            when {
                failed -> AnnotatedString(tr(R.string.run_tile_picture_not_sent))
                sent -> AnnotatedString(tr(R.string.run_tile_feedback_sent))
                upload != null -> AnnotatedString(tr(R.string.run_tile_uploading_picture))
                app.feedbackLate -> AnnotatedString(tr(R.string.run_tile_private_overdue))
                else -> styled(R.string.run_tile_private_by, app.feedbackDueDay, b = quiet)
            },
            style = TextStyles.SmallNote,
            color = ink,
        )
    }
}
