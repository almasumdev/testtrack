package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Users
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.GroupCheck
import com.eazyverse.testtrack.domain.SetupApp
import com.eazyverse.testtrack.domain.SetupRow
import com.eazyverse.testtrack.domain.SetupRowState
import com.eazyverse.testtrack.domain.SetupStep
import com.eazyverse.testtrack.domain.SetupView
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant

/*
 * The parts of a volunteer setup's page: its clock, how far it is, the testers group and the apps,
 * and the one button. All drawn from plain values.
 */

/** The widest a page of rows or words is drawn, centred on a tablet. */
internal val SetupPageMax: Dp = 600.dp

/** Fills a phone and stops at [SetupPageMax] in the middle of anything wider. */
internal fun Modifier.setupWidth(): Modifier = fillMaxWidth().wrapContentWidth().widthIn(max = SetupPageMax).fillMaxWidth()

/**
 * What is left on a setup's clock. It keeps its own minute, so only these few words are drawn again
 * as time passes, never the page around them.
 */
@Composable
internal fun SetupClock(
    endsAt: Instant?,
    paused: Boolean,
    /** The words without the chip, for the end of a card's heading. */
    plain: Boolean = false,
    clock: () -> Instant = Instant::now,
) {
    var now by remember { mutableStateOf(clock()) }
    LaunchedEffect(endsAt, paused) {
        now = clock()
        while (!paused && endsAt != null && now.isBefore(endsAt)) {
            // To the next whole minute of what is left, so the figure turns when it is due.
            val left = Duration.between(now, endsAt).toMillis()
            delay((left % 60_000).coerceAtLeast(1_000))
            now = clock()
        }
    }
    val left = endsAt?.let { Duration.between(now, it) } ?: Duration.ZERO
    val (words, tone) =
        when {
            paused -> tr(R.string.vset_paused) to Tone.ACCENT
            left.toMillis() <= 0 -> tr(R.string.vset_time_up) to Tone.WARN
            else -> tr(R.string.common_time_left, setupTime(left)) to if (left < SetupHurry) Tone.WARN else Tone.ACCENT
        }
    if (plain) {
        Text(words, style = TextStyles.SmallNote, color = if (tone == Tone.WARN) tone.ink() else Tt.colors.text3)
    } else {
        StatusChip(words, tone, if (paused) Lucide.Pause else Lucide.Clock)
    }
}

private val MeterFigure = SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold)

/** "9 of 14 installed" with the clock at the end, a segment for each app, and one line under them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SetupHead(
    view: SetupView,
    now: Instant,
    clock: () -> Instant = Instant::now,
) {
    val t = Tt.colors
    Column(Modifier.fillMaxWidth()) {
        // At big text the clock goes under the count, so neither is squeezed.
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            val strong = MeterFigure.copy(color = t.text)
            Text(
                if (view.reported > 0) {
                    styledN(R.plurals.vset_meter_reported, view.reported, view.installed, view.total, view.reported, b = strong)
                } else {
                    styled(R.string.vset_meter, view.installed, view.total, b = strong)
                },
                Modifier.padding(end = 8.dp),
                style = tileStyle(14f, 25f, FontWeight.Medium),
                color = t.text2,
            )
            SetupClock(view.setup.endsAt, view.setup.paused, clock = clock)
        }
        Spacer(Modifier.height(10.dp))
        val all = view.installed == view.total
        val counted = view.total - view.reported
        SegmentMeter(view.total, edge = { if (it >= counted) Status.short else null }) { i ->
            when {
                all -> Status.posted
                i < view.installed -> t.accent
                i >= counted -> t.bg
                else -> t.track
            }
        }
        Spacer(Modifier.height(8.dp))
        val line = setupLine(view, now, phoneHour24())
        val ink = if (line.warn) t.warn else t.text2
        val style = if (line.warn) TextStyles.HintStyle else TextStyles.NoteLine
        Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            if (line.icon == null) {
                Text(line.text, style = style, color = ink)
            } else {
                IconLine(
                    line.icon,
                    if (line.warn) t.warn else t.accentInk,
                    AnnotatedString(line.text),
                    style,
                    ink,
                    iconSize = 13.dp,
                    gap = 5.dp,
                )
            }
        }
    }
}

/** The first row: the testers group, which every install waits for. */
@Composable
internal fun SetupGroupRow(
    view: SetupView,
    onJoin: () -> Unit,
) {
    val setup = view.setup
    if (setup.groupCheck == GroupCheck.NOT_NEEDED) return
    val away = setup.groupCheck == GroupCheck.UNREACHABLE && setup.missingGroups.isNotEmpty()
    AppRow(
        name = tr(R.string.vset_group),
        pkg = "",
        icon = "",
        mark = Lucide.Users,
        // Before the first look a plain Join; after one that did not find them, that it did not.
        note =
            when {
                away -> AnnotatedString(tr(R.string.vset_group_no_answer))
                view.groupMissing && view.groupTried -> AnnotatedString(tr(R.string.vset_group_not_yet))
                else -> null
            },
        noteTone = Tone.WARN,
        end =
            when {
                away -> AppEnd.Waiting()
                view.groupMissing && !view.otherPhone -> AppEnd.Pill(tr(R.string.vset_group_join), onClick = onJoin)
                view.groupMissing -> AppEnd.None
                else -> AppEnd.Tick(tr(R.string.you_group_joined))
            },
    )
}

/** What a tap on one of the setup's rows does. */
internal class SetupRowActions(
    val onInstall: (SetupApp) -> Unit = {},
    val onRemove: (SetupApp) -> Unit = {},
    /** It won't install, or is never counted: the sheet that reports it. */
    val onReport: (SetupApp) -> Unit = {},
)

/** One app: the same row as in a member's lobby, with Install, then a tick once it is on the phone. */
@Composable
internal fun SetupAppRow(
    row: SetupRow,
    view: SetupView,
    actions: SetupRowActions,
) {
    val app = row.app
    val locked = view.appsLocked
    val stuck = row.state == SetupRowState.NOT_COUNTED && view.answers >= 2 && !locked
    val wont = row.state == SetupRowState.TO_INSTALL && row.tried && !locked
    val (note, tone) =
        when {
            row.state == SetupRowState.IN -> null to null
            row.state == SetupRowState.NOT_FROM_PLAY -> tr(R.string.vset_row_not_play) to Tone.WARN
            stuck -> tr(R.string.vset_row_report) to Tone.WARN
            row.state == SetupRowState.NOT_COUNTED -> tr(R.string.vset_row_not_counted) to Tone.WARN
            row.state == SetupRowState.REPORTED -> tr(R.string.lobby_chip_reported) to Tone.WARN
            wont -> tr(R.string.vset_row_wont) to Tone.ACCENT
            app.added -> tr(R.string.vset_row_new) to null
            else -> null to null
        }
    AppRow(
        name = app.name,
        pkg = app.packageName,
        icon = app.icon,
        note = note?.let(::AnnotatedString),
        noteTone = tone,
        dimmed = locked && row.state != SetupRowState.IN,
        end =
            when (row.state) {
                SetupRowState.IN -> AppEnd.Tick(tr(R.string.lobby_chip_installed))
                SetupRowState.NOT_FROM_PLAY -> AppEnd.Pill(tr(R.string.common_remove)) { actions.onRemove(app) }
                SetupRowState.NOT_COUNTED -> AppEnd.Waiting()
                SetupRowState.TO_INSTALL, SetupRowState.REPORTED -> AppEnd.Pill(tr(R.string.common_install)) { actions.onInstall(app) }
            },
        // The whole row is the way to say it: the few words under the name are too small to aim at.
        onClick = if (stuck || wont) ({ actions.onReport(app) }) else null,
        onClickLabel = tr(R.string.apps_report_title, app.name),
        opens = false,
    )
}

/** The one button at the foot of a setup's pages, on the page's own ground with a hairline over it. */
@Composable
internal fun SetupDock(content: @Composable () -> Unit) {
    val t = Tt.colors
    Column(Modifier.fillMaxWidth().snackFloor().background(t.bg)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(t.cardLine))
        Column(
            Modifier.setupWidth().padding(start = Gutter, end = Gutter, top = 10.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { content() }
    }
}

/** What to do next, in one button. */
@Composable
internal fun SetupStepButton(
    step: SetupStep,
    checking: Boolean,
    actions: SetupRowActions,
    onJoin: () -> Unit,
    onCheck: () -> Unit,
    /** Bringing it over from another phone, and whether that is on its way. */
    onContinueHere: () -> Unit = {},
    starting: Boolean = false,
) {
    when (step) {
        SetupStep.JoinGroup -> Primary(tr(R.string.vset_dock_group), mark = rememberVectorPainter(Lucide.Users), onClick = onJoin)
        is SetupStep.Install ->
            Primary(tr(R.string.vset_dock_install, step.app.name), mark = rememberVectorPainter(Lucide.Download)) {
                actions.onInstall(step.app)
            }
        is SetupStep.Remove ->
            Primary(tr(R.string.vset_dock_remove, step.app.name), mark = rememberVectorPainter(Lucide.Trash2)) {
                actions.onRemove(step.app)
            }
        SetupStep.TryAgain -> AgainButton(tr(R.string.common_try_again), checking, onCheck)
        SetupStep.CheckAgain -> AgainButton(tr(R.string.sys_group_check_again), checking, onCheck)
        SetupStep.Checking -> Primary(tr(R.string.sys_group_button_checking), busy = true) {}
        SetupStep.ContinueHere ->
            Primary(
                tr(R.string.vset_continue_here),
                busy = starting,
                mark = rememberVectorPainter(Lucide.Smartphone),
                onClick = onContinueHere,
            )
    }
}

@Composable
private fun AgainButton(
    label: String,
    checking: Boolean,
    onCheck: () -> Unit,
) = Primary(
    if (checking) tr(R.string.sys_group_button_checking) else label,
    busy = checking,
    mark = rememberVectorPainter(Lucide.RefreshCw),
    onClick = onCheck,
)
