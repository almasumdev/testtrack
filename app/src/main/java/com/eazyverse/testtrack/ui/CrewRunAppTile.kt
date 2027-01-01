package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CloudUpload
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageCircle
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.FeedbackTime
import com.eazyverse.testtrack.domain.feedbackTime
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt

internal enum class CrewRunAppKind { REQUIRED, OPTIONAL, LEFT }

internal data class CrewRunAppEntry(
    val app: CrewApp,
    val kind: CrewRunAppKind,
)

/**
 * One list, including optional apps and installed apps that left, with no repeated seats: what still
 * needs opening, then the optional ones, the ones reported, the ones done, and the ones that left.
 * The page takes this order when it is entered and keeps it, see [KeptOrder].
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
    /** The run's last night: feedback due on it is never late. */
    lastNight: Int = CrewRules.RUN_DAYS,
) {
    val left = kind == CrewRunAppKind.LEFT
    val reports = !left && !app.reported && canReport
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
                if (reports) {
                    AppEnd.Own(moves = true) { ReportAction(app, seat, actions) }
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
        Spacer(Modifier.height(10.dp))
        val band = if (status.does == RunAction.ADD_SCREENSHOT) status.copy(run = { screenshotChoice = true }) else status
        val busy = actions.busySeat == app.id || status.busy
        if (band.note != null) {
            NeedBand(band, band.note, busy)
        } else {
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
        }
        if (feedbackLine) FeedbackAction(app, actions, lastNight)
    }
    if (screenshotChoice) {
        CrewScreenshotChoice(app, actions) { screenshotChoice = false }
    }
}

/** What this app needs before it counts, on the warm band with the one filled button; under the words at large text. */
@Composable
private fun NeedBand(
    state: CrewRunAppState,
    note: String,
    busy: Boolean,
) {
    val t = Tt.colors
    val large = LocalDensity.current.fontScale > 1.3f
    val pill = @Composable { state.action?.let { RowPill(it, PillKind.PRIMARY, busy = busy, onClick = state.run) } }
    Column(
        Modifier
            .fillMaxWidth()
            .background(t.warnBg, RoundedCornerShape(10.dp))
            .padding(start = 10.dp, end = 9.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(state.icon, null, Modifier.size(15.dp), tint = state.tone.ink())
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(state.text, style = NeedTitle, color = t.text)
                Text(note, style = TextStyles.RowLine, color = t.text2)
            }
            if (!large) {
                Spacer(Modifier.width(8.dp))
                pill()
            }
        }
        if (large) Box(Modifier.align(Alignment.End)) { pill() }
    }
}

private val NeedTitle = tileStyle(14f, 18f, FontWeight.SemiBold)

@Composable
private fun ReportAction(
    app: CrewApp,
    seat: CrewSeat,
    actions: CrewActions,
) = InlineAction(
    tr(if (app.reportedEarlier) R.string.run_action_report_again else R.string.run_action_report),
    leading = Lucide.Flag,
    enabled = !app.reported,
) { actions.onReport(seat) }

/** The feedback this app still owes while its test is a matter of its own: by when, and Write. */
@Composable
private fun FeedbackAction(
    app: CrewApp,
    actions: CrewActions,
    lastNight: Int,
) {
    val line = feedbackLineOf(app, actions, lastNight)
    if (LocalDensity.current.fontScale > 1.3f) {
        Column(Modifier.fillMaxWidth()) {
            FeedbackLabel(line, Modifier.fillMaxWidth().padding(top = 8.dp))
            Box(Modifier.align(Alignment.End)) { FeedbackButton(line, app, actions) }
        }
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FeedbackLabel(line, Modifier.weight(1f))
        FeedbackButton(line, app, actions)
    }
}

private enum class LineButton { WRITE, BUSY, RETRY, NONE }

private class FeedbackLine(
    val text: AnnotatedString,
    val icon: ImageVector,
    val ink: Color,
    val button: LineButton,
    /** Due tonight or tomorrow, or late: bold, with a soft pill in place of the plain button. */
    val urgent: Boolean = false,
)

@Composable
private fun feedbackLineOf(
    app: CrewApp,
    actions: CrewActions,
    lastNight: Int,
): FeedbackLine {
    val t = Tt.colors
    val upload = actions.feedbackUpload(app.id)

    fun line(
        text: Int,
        icon: ImageVector,
        ink: Color,
        button: LineButton,
        urgent: Boolean = false,
    ) = FeedbackLine(AnnotatedString(tr(text)), icon, ink, button, urgent)
    val quiet = SpanStyle(color = t.text3)
    val time = if (app.feedbackLate) FeedbackTime.LATE else feedbackTime(app.day, app.feedbackDueDay, lastNight)
    return when {
        upload?.failed == true -> line(R.string.run_tile_picture_not_sent, Lucide.TriangleAlert, t.warn, LineButton.RETRY)
        // Nothing to tap, but the line keeps the height the button gave it, so the tile never jumps.
        upload?.sent == true -> line(R.string.run_tile_feedback_sent, Lucide.CircleCheck, t.ok, LineButton.NONE)
        upload != null -> line(R.string.run_tile_uploading_picture, Lucide.CloudUpload, t.text2, LineButton.BUSY)
        feedbackAfterInstall(app, actions) -> line(R.string.night_tile_after_install, Lucide.MessageCircle, t.text3, LineButton.NONE)
        time == FeedbackTime.LATE -> line(R.string.night_tile_late, Lucide.MessageCircle, t.warn, LineButton.WRITE, urgent = true)
        time == FeedbackTime.TONIGHT ->
            line(R.string.night_tile_due_tonight, Lucide.MessageCircle, t.warn, LineButton.WRITE, urgent = true)
        time == FeedbackTime.TOMORROW ->
            line(R.string.night_tile_due_tomorrow, Lucide.MessageCircle, t.warn, LineButton.WRITE, urgent = true)
        time == FeedbackTime.RUN_END ->
            FeedbackLine(styled(R.string.night_tile_before_end, b = quiet), Lucide.MessageCircle, t.text2, LineButton.WRITE)
        else -> {
            val words = styled(R.string.run_tile_private_by, app.feedbackDueDay, b = quiet)
            FeedbackLine(words, Lucide.MessageCircle, t.text2, LineButton.WRITE)
        }
    }
}

@Composable
private fun FeedbackButton(
    line: FeedbackLine,
    app: CrewApp,
    actions: CrewActions,
) {
    val write = tr(R.string.run_action_write)
    val free = actions.busySeat != app.id
    when (line.button) {
        LineButton.WRITE ->
            if (line.urgent) {
                RowPill(write, PillKind.SOFT, enabled = free) { actions.onFeedback(app) }
            } else {
                InlineAction(write, enabled = free) { actions.onFeedback(app) }
            }
        LineButton.BUSY -> InlineAction(write, busy = true) {}
        LineButton.RETRY -> InlineAction(tr(R.string.common_retry)) { actions.onRetryFeedback(app) }
        LineButton.NONE -> Spacer(Modifier.height(48.dp))
    }
}

@Composable
private fun FeedbackLabel(
    line: FeedbackLine,
    modifier: Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(line.icon, null, Modifier.size(14.dp), tint = line.ink)
        Spacer(Modifier.width(7.dp))
        Text(
            line.text,
            style = TextStyles.SmallNote,
            fontWeight = if (line.urgent) FontWeight.SemiBold else null,
            color = line.ink,
        )
    }
}
