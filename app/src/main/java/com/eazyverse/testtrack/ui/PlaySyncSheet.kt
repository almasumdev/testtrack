package com.eazyverse.testtrack.ui

import android.content.res.Configuration
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.SyncChange
import com.eazyverse.testtrack.domain.SyncField
import com.eazyverse.testtrack.domain.SyncSheet
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.PlaySyncViewModel

/*
 * Sync with Play on an app's page: the icon in its bar, and the sheet of what Play shows
 * differently. See docs/design/play-sync/index.html.
 */

/** Asks Play what differs. A loader takes its place while this app is asked about; faded while another is. */
@Composable
internal fun PlaySyncAction(
    working: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val t = Tt.colors
    val tint = if (enabled || working) t.text2 else t.text2.copy(alpha = 0.38f)
    PageBarIcon(Lucide.RefreshCw, tr(R.string.sync_action), onClick, tint = tint, enabled = enabled && !working) {
        if (working) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = t.text2)
        } else {
            Icon(Lucide.RefreshCw, null, Modifier.size(24.dp), tint = tint)
        }
    }
}

/**
 * The sheet of [app]'s changes while [sync] has it open. Once the work is over it slides away on its
 * own, still showing what it had, and what is said about it waits until it has gone.
 */
@Composable
internal fun PlaySyncSheetHost(
    sync: PlaySyncViewModel,
    app: AppEntry,
) {
    val open = sync.sheet?.takeIf { it.appId == app.id && it.open }
    var last by remember { mutableStateOf<SyncSheet?>(null) }
    // The app as it was when the sheet opened: the new name must not flash through it on its way out.
    var about by remember { mutableStateOf(app) }
    LaunchedEffect(open) {
        if (open == null) return@LaunchedEffect
        if (last == null) about = app
        last = open
    }
    val shown = open ?: last ?: return
    DisposableEffect(Unit) {
        sync.sheetShown(true)
        onDispose { sync.sheetShown(false) }
    }
    PlaySyncSheet(
        if (last == null) app else about,
        shown,
        over = open == null,
        onToggle = sync::toggle,
        onSave = sync::save,
        onDismiss = {
            last = null
            sync.close()
        },
    )
}

/** What Play shows differently, each with a box: ticked is written, unticked stays the owner's own. */
@Composable
internal fun PlaySyncSheet(
    app: AppEntry,
    sheet: SyncSheet,
    /** Done with: it closes itself. */
    over: Boolean,
    onToggle: (SyncField) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    PickerSheet(title = tr(R.string.sync_sheet_title), onDismiss = onDismiss, skipHalf = true, headerGap = 6.dp) { close ->
        LaunchedEffect(over) { if (over) close {} }
        val scroll = rememberScrollState()
        Column(
            Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .softEdges(scroll)
                .verticalScroll(scroll),
        ) {
            Spacer(Modifier.height(6.dp))
            sheet.changes.forEach { change ->
                ChangeRow(app, change, change.field in sheet.ticked, enabled = !sheet.saving && !over) { onToggle(change.field) }
            }
        }
        Spacer(Modifier.height(6.dp))
        val problem = sheet.problem
        if (problem != null || sheet.renewed) {
            val t = Tt.colors
            IconLine(
                if (problem != null) Lucide.CircleAlert else Lucide.Info,
                if (problem != null) t.bad else t.text3,
                AnnotatedString(problem ?: tr(R.string.sync_has_changes)),
                ProblemLine,
                if (problem != null) t.bad else t.text2,
                Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                iconSize = 16.dp,
            )
            Spacer(Modifier.height(14.dp))
        }
        Primary(
            when {
                problem != null -> tr(R.string.common_try_again)
                sheet.keepsAll -> tr(R.string.sync_keep_mine)
                else -> tr(R.string.apps_update_button)
            },
            busy = sheet.saving,
            busyKeepsFill = true,
            loaderOnly = true,
            onClick = onSave,
        )
        Spacer(Modifier.height(16.dp))
    }
}

/** One field: its box and name, the app's own value struck out, and Play's under it. All of it ticks the box. */
@Composable
private fun ChangeRow(
    app: AppEntry,
    change: SyncChange,
    ticked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val label = tr(change.field.label)
    var all by rememberSaveable(change.play) { mutableStateOf(false) }
    var cut by remember(change.play) { mutableStateOf(false) }
    val folds = all || cut
    Column(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f)) {
        Row(
            Modifier
                .fillMaxWidth()
                // The ripple is the box's own round; the whole row takes the tap.
                .toggleable(ticked, source, indication = null, enabled = enabled, role = Role.Checkbox) { onToggle() }
                // 16 from one field to the next. Nearly all of it under the words, as much as the
                // fold's own touch room leaves under its words, so the gap is the same there.
                .padding(top = 2.dp, bottom = if (folds) 0.dp else 14.dp),
        ) {
            TickBox(ticked, label, source)
            Spacer(Modifier.width(BoxGap))
            Column(Modifier.weight(1f)) {
                Text(label, style = FieldLabel, color = Tt.colors.text3)
                when (change.field) {
                    SyncField.ICON -> IconChange(app, change)
                    SyncField.FULL -> LongValue(change.play, all) { cut = it }
                    else -> ShortValue(change)
                }
            }
        }
        // Under the row, not in it, so its tap and the box's never share a place.
        if (folds) {
            InlineAction(
                tr(if (all) R.string.apps_reports_show_less else R.string.sync_show_all),
                // Its own padding comes off at the start, so its words line up with the text.
                Modifier.padding(start = BoxSize + BoxGap).offset(x = (-8).dp),
            ) { all = !all }
        }
    }
}

private val SyncField.label: Int
    get() =
        when (this) {
            SyncField.ICON -> R.string.apps_app_icon
            SyncField.NAME -> R.string.apps_name
            SyncField.SHORT -> R.string.apps_short_description
            SyncField.FULL -> R.string.apps_full_description
            SyncField.DEVELOPER -> R.string.sync_developer
        }

/** 22 square, level with the field's name whatever the font size. */
@Composable
private fun TickBox(
    ticked: Boolean,
    label: String,
    source: MutableInteractionSource,
) {
    val t = Tt.colors
    val shape = RoundedCornerShape(6.dp)
    val line = with(LocalDensity.current) { FieldLabel.lineOf(label).toDp() }
    Box(
        Modifier
            .offset(y = (line - BoxSize) / 2)
            .size(BoxSize)
            .indication(source, ripple(bounded = false, radius = 20.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(BoxSize)
                .clip(shape)
                .then(if (ticked) Modifier.background(t.accent) else Modifier.border(1.5.dp, t.text4, shape)),
            contentAlignment = Alignment.Center,
        ) {
            if (ticked) Icon(Lucide.Check, null, Modifier.size(14.dp), tint = t.onAccent)
        }
    }
}

/** The icon now, and Play's, bigger. */
@Composable
private fun IconChange(
    app: AppEntry,
    change: SyncChange,
) {
    Row(Modifier.padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        AppMark(app.pkg, app.name, change.now, size = 44.dp, ownIcon = true)
        Spacer(Modifier.width(12.dp))
        Icon(Lucide.ArrowRight.mirrored(), null, Modifier.size(18.dp), tint = Tt.colors.text3)
        Spacer(Modifier.width(12.dp))
        AppMark(app.pkg, app.name, change.play, size = 64.dp, ownIcon = true)
    }
}

@Composable
private fun ShortValue(change: SyncChange) {
    val t = Tt.colors
    if (change.now.isNotBlank()) {
        val heard = tr(R.string.sync_heard_now, change.now)
        Text(
            change.now.isolated(),
            Modifier.padding(top = 2.dp).semantics { contentDescription = heard },
            style = FieldLabel,
            color = t.text3,
            textDecoration = TextDecoration.LineThrough,
        )
    }
    Text(
        change.play.isolated(),
        Modifier.padding(top = 2.dp),
        style = if (change.field == SyncField.NAME) NameValue else WordsValue,
        color = t.text,
    )
}

/** Play's full description on three lines, or [all] of it in its paragraphs. [onCut] says whether three lines hold it. */
@Composable
private fun LongValue(
    text: String,
    all: Boolean,
    onCut: (Boolean) -> Unit,
) {
    val t = Tt.colors
    if (all) {
        paragraphs(text).forEachIndexed { index, paragraph ->
            Text(paragraph, Modifier.padding(top = if (index == 0) 2.dp else 10.dp), style = WordsValue.typed(), color = t.text)
        }
    } else {
        Text(
            AnnotatedString(text.trim().replace(LineBreaks, " ")),
            Modifier.padding(top = 2.dp),
            style = WordsValue.typed(),
            color = t.text,
            maxLines = FOLDED_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { onCut(it.hasVisualOverflow) },
        )
    }
}

/** What runs under the top and the bottom of [scroll] goes soft over 16dp, only where there is more. */
private fun Modifier.softEdges(scroll: ScrollState): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val edge = SoftEdge.toPx()
        // Only how solid it is counts here, not its colour.
        val solid = Color.Transparent.copy(alpha = 1f)
        if (scroll.value > 0) {
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, solid), 0f, edge), blendMode = BlendMode.DstIn)
        }
        if (scroll.value < scroll.maxValue) {
            drawRect(Brush.verticalGradient(listOf(solid, Color.Transparent), size.height - edge, size.height), blendMode = BlendMode.DstIn)
        }
    }

private val LineBreaks = Regex("\\s*\\n\\s*")
private const val FOLDED_LINES = 3
private val BoxSize = 22.dp
private val BoxGap = 12.dp
private val SoftEdge = 16.dp
private val FieldLabel = tileStyle(12.5f, 17f, FontWeight.Medium)
private val NameValue = tileStyle(15f, 20f, FontWeight.SemiBold)
private val WordsValue = tileStyle(14f, 20f, FontWeight.Normal)
private val ProblemLine = tileStyle(13.5f, 19f, FontWeight.Normal)

@Composable
private fun PlaySyncPreview(dark: Boolean) {
    val app = AppEntry("1", "com.example.dailytasks", "Daily Tasks", verifiedBy = "play")
    val changes =
        listOf(
            SyncChange(SyncField.ICON, "", ""),
            SyncChange(SyncField.NAME, app.name, "Daily Tasks & Habits"),
            SyncChange(SyncField.DEVELOPER, "Example Studio", "Example Apps"),
        )
    TestTrackTheme(darkTheme = dark) {
        PlaySyncSheet(app, SyncSheet(app.id, changes, open = true), over = false, onToggle = {}, onSave = {}, onDismiss = {})
    }
}

@Preview(name = "Update from Play, 360dp", widthDp = 360)
@Composable
private fun PlaySyncLight() = PlaySyncPreview(dark = false)

@Preview(name = "Update from Play, font 1.5", widthDp = 360, fontScale = 1.5f)
@Composable
private fun PlaySyncBig() = PlaySyncPreview(dark = false)

@Preview(name = "Update from Play, dark", widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlaySyncDark() = PlaySyncPreview(dark = true)
