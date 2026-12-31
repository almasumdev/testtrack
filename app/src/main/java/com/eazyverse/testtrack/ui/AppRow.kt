package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * The one row an app stands in, wherever apps are listed: its icon, its name, one quiet line and
 * what is at the end. A lobby's apps to install, a run's, the seat sheet, My apps, a finished crew's
 * apps to remove and a volunteer's first setup are all this row, so they read as one app.
 *
 *  - Rows stand [AppRowGap] apart, each in its own hairline frame, with no lines between them.
 *  - What still needs doing comes first, what is waiting next, what is done after.
 *  - The words are never taller than the icon: a name of two lines over a line of one, or the other
 *    way round. Where the end would squeeze them past that, it goes under the words, on that row alone.
 *  - A chevron only where a tap opens something, never where it only does what the pill does.
 */

/** Between two rows of a list. */
internal val AppRowGap = 8.dp

/** How strongly an app that is out, full or not up yet is drawn: its icon, its button, its strip icon. */
internal const val APP_DIM = 0.45f

internal val AppRowPadding = 12.dp
internal val AppRowMinHeight = 76.dp
private val IconGap = 12.dp
private val EndGap = 8.dp
private val ChevronSize = 18.dp
private val MarkSize = 22.dp

/** The words under a name: quiet, or in a tone's own ink and a little bolder. */
internal val AppRowNote = tileStyle(12.5f, 14f, FontWeight.Normal)
internal val AppRowNoteStrong = tileStyle(12.5f, 14f, FontWeight.SemiBold)

/** Below this much room (width over text size) a name asks for its own line before the end does. */
private const val ROOMY = 340f

/** What stands at the end of an [AppRow]. */
internal sealed interface AppEnd {
    /** Nothing. */
    data object None : AppEnd

    /** The one thing to do now, such as Install. Under the words when it would squeeze them. */
    class Pill(
        val label: String,
        val kind: PillKind = PillKind.SOFT,
        val busy: Boolean = false,
        val enabled: Boolean = true,
        val onClick: () -> Unit,
    ) : AppEnd

    /** Done, in a word: a green chip with a tick. */
    class Done(
        val word: String,
    ) : AppEnd

    /** Done, where the line under the name says it already: the tick alone. [said] is for a screen reader where it does not. */
    class Tick(
        val said: String? = null,
    ) : AppEnd

    /** Something is being looked at or waited for: an hourglass alone. [said] as for [Tick]. */
    class Waiting(
        val said: String? = null,
        val tone: Tone = Tone.WARN,
    ) : AppEnd

    /** How it stands, in a word or two, such as Reported. */
    class Chip(
        val text: String,
        val tone: Tone,
        val icon: ImageVector? = null,
        /** What a screen reader says for a chip that is only a number. */
        val said: String? = null,
    ) : AppEnd

    /** Anything else no wider than about 90dp, such as My apps' count. It always stays at the end. */
    class Own(
        val content: @Composable () -> Unit,
    ) : AppEnd
}

@Composable
internal fun AppRow(
    name: String,
    pkg: String,
    icon: String,
    modifier: Modifier = Modifier,
    /** Drawn on a neutral tile in place of the icon, for a row in the list that is not an app. */
    mark: ImageVector? = null,
    /** The one line under the name. It may take two where the name takes one. */
    note: AnnotatedString? = null,
    /** Null is the quiet grey. A tone draws the line in its ink, such as the small amber line. */
    noteTone: Tone? = null,
    /** A small icon before the line, in the line's own ink. */
    noteMark: ImageVector? = null,
    /** The line is data, such as a package: one line, cut at the end where it does not fit. */
    noteCuts: Boolean = false,
    /** Drawn in place of [note], for a line with parts of its own. One line. */
    noteRow: (@Composable () -> Unit)? = null,
    end: AppEnd = AppEnd.None,
    onClick: (() -> Unit)? = null,
    /** What a screen reader says a tap does. */
    onClickLabel: String? = null,
    /**
     * A tap opens something, so a chevron ends the row. False where it only does what the pill does,
     * and true in a card whose own tap opens something.
     */
    opens: Boolean = onClick != null,
    /** Not in it now: the icon and the pill faded, the name quiet, nothing to tap. The line stays readable. */
    dimmed: Boolean = false,
    /** The one a list is about now: picked in a sheet, or being worked on. The soft accent ground, no line. */
    lit: Boolean = false,
    /** False inside a card, which has the frame and the padding already. */
    framed: Boolean = true,
    /** Where people find it, on the icon's corner; null draws none. See [SourcedAppMark]. */
    live: Boolean? = null,
    /** The owner's own screens, where the icon they chose wins over the copy on this phone. */
    ownIcon: Boolean = false,
    /** The app's own name for its lettered tile, where the row's title says something else. */
    iconName: String = name,
    iconTag: String? = null,
    textTag: String? = null,
) {
    val t = Tt.colors
    val size = rowIconSize()
    val tap = onClick.takeUnless { dimmed }
    val chevron = opens && !dimmed
    val nameText = name.isolated()
    val noteStyle = if (noteTone == null || noteTone == Tone.QUIET) AppRowNote else AppRowNoteStrong
    val shape = RoundedCornerShape(TileRadius)
    val frame =
        when {
            framed ->
                Modifier
                    .heightIn(min = AppRowMinHeight)
                    .clip(shape)
                    .background(if (lit) t.leafAccentSoft else t.bg)
                    .then(if (lit) Modifier else Modifier.border(1.dp, t.cardLine, shape))
                    .appRowTap(tap, onClickLabel)
                    .padding(start = AppRowPadding, end = if (chevron) 8.dp else AppRowPadding, top = AppRowPadding, bottom = AppRowPadding)
            // The source mark hangs under the icon, so the press shape keeps room for it.
            tap != null ->
                Modifier.clip(shape).appRowTap(tap, onClickLabel).padding(bottom = if (live != null) AppHeadMarkRoom else 0.dp)
            else -> Modifier
        }
    AppRowLayout(
        nameText,
        note.takeIf { noteRow == null && !noteCuts },
        noteStyle,
        marked = noteMark != null,
        // A bare mark is small enough to stay where it is.
        moves = end is AppEnd.Pill || end is AppEnd.Done || end is AppEnd.Chip,
        touches = end is AppEnd.Pill,
        modifier.fillMaxWidth().then(frame),
    ) {
        val iconPart = Modifier.layoutId(RowPart.ICON).then(if (iconTag != null) Modifier.testTag(iconTag) else Modifier)
        if (mark != null) {
            RowMarkTile(mark, size, iconPart)
        } else {
            SourcedAppMark(pkg, iconName, icon, live, size = size, ownIcon = ownIcon, modifier = iconPart, dimmed = dimmed)
        }
        Column(Modifier.layoutId(RowPart.WORDS).then(if (textTag != null) Modifier.testTag(textTag) else Modifier)) {
            Text(
                nameText,
                style = AppTileName,
                color =
                    when {
                        dimmed -> t.text3
                        lit -> t.tabSelected
                        else -> t.text
                    },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (noteRow != null) {
                noteRow()
            } else if (note != null) {
                val ink = if (noteTone == null || noteTone == Tone.QUIET) t.text3 else noteTone.ink()
                AppRowNoteLine(note, noteMark, ink, noteStyle, if (noteCuts) 1 else Int.MAX_VALUE)
            }
        }
        if (end != AppEnd.None) {
            Box(Modifier.layoutId(RowPart.END), contentAlignment = Alignment.Center) { AppRowEnd(end, dimmed, lit) }
        }
        if (chevron) {
            Icon(Lucide.ChevronRight.mirrored(), null, Modifier.layoutId(RowPart.CHEVRON).size(ChevronSize), tint = t.text4)
        }
    }
}

private fun Modifier.appRowTap(
    onClick: (() -> Unit)?,
    label: String?,
): Modifier = if (onClick == null) this else clickable(onClickLabel = label, onClick = onClick)

/** The line under a name, its icon standing in the line like a letter. */
@Composable
internal fun AppRowNoteLine(
    note: AnnotatedString,
    mark: ImageVector?,
    ink: Color,
    style: TextStyle = AppRowNote,
    maxLines: Int = Int.MAX_VALUE,
) {
    if (mark == null) {
        Text(note, style = style, color = ink, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    } else {
        IconLine(mark, ink, note, style, ink, iconSize = NoteMark, gap = NoteMarkGap, maxLines = maxLines)
    }
}

private val NoteMark = 12.dp
private val NoteMarkGap = 4.dp

@Composable
private fun AppRowEnd(
    end: AppEnd,
    dimmed: Boolean,
    lit: Boolean,
) {
    when (end) {
        AppEnd.None -> Unit
        is AppEnd.Pill ->
            RowPill(
                end.label,
                end.kind,
                busy = end.busy,
                modifier = if (dimmed) Modifier.alpha(APP_DIM) else Modifier,
                enabled = end.enabled && !dimmed,
                onClick = end.onClick,
            )
        is AppEnd.Done -> StatusChip(end.word, Tone.OK, Lucide.Check)
        is AppEnd.Chip -> StatusChip(end.text, end.tone, end.icon, description = end.said)
        is AppEnd.Tick -> RoundMark(Lucide.Check, Tone.OK, end.said, lit)
        is AppEnd.Waiting -> RoundMark(Lucide.Hourglass, end.tone, end.said, lit)
        is AppEnd.Own -> end.content()
    }
}

/** A tick or an hourglass on its own soft disc: the one mark for done and for waiting in a list of apps. */
@Composable
internal fun RoundMark(
    icon: ImageVector,
    tone: Tone,
    said: String?,
    /** On a row with the accent ground, where a soft disc would not show. */
    lit: Boolean = false,
) {
    Box(
        Modifier
            .size(MarkSize)
            .clip(CircleShape)
            .background(if (lit) Tt.colors.bg else tone.soft())
            .then(if (said != null) Modifier.semantics { contentDescription = said } else Modifier),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(13.dp), tint = tone.ink()) }
}

/** What stands over part of a list of apps, such as the ones that cannot go in now. */
@Composable
internal fun AppGroupLabel(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text,
    modifier.padding(start = 2.dp, top = 16.dp - AppRowGap, bottom = 8.dp - AppRowGap / 2).semantics { heading() },
    style = AppRowGroup,
    color = Tt.colors.text3,
)

private val AppRowGroup = tileStyle(13f, 16f, FontWeight.SemiBold)

/** An app's row still on its way, in the row's own shape. [end] is the width of the pill or chip to come. */
@Composable
internal fun AppRowLoading(
    modifier: Modifier = Modifier,
    name: Dp = 140.dp,
    note: Dp = 90.dp,
    end: Dp? = null,
    framed: Boolean = true,
) {
    val t = Tt.colors
    val shape = RoundedCornerShape(TileRadius)
    val size = rowIconSize()
    Row(
        modifier.fillMaxWidth().then(
            if (framed) {
                Modifier
                    .heightIn(min = AppRowMinHeight)
                    .clip(shape)
                    .background(t.bg)
                    .border(1.dp, t.cardLine, shape)
                    .padding(AppRowPadding)
            } else {
                Modifier
            },
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Skeleton(size, size, appIconCorner(size))
        Spacer(Modifier.width(IconGap))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Skeleton(name, 15.dp)
            Skeleton(note, 11.dp)
        }
        if (end != null) {
            Spacer(Modifier.width(EndGap))
            Skeleton(end, 34.dp, 17.dp)
        }
    }
}

// ------------------------------------------------------------------ the layout

private enum class RowPart { ICON, WORDS, END, CHEVRON }

/**
 * The icon, the words and the end, side by side. Where the end would leave the words more than the
 * icon's height (three lines), or a name on a narrow row less than it needs, the end goes under the
 * words instead. The words are measured here first, so it is right from the first frame.
 */
@Composable
private fun AppRowLayout(
    name: String,
    note: AnnotatedString?,
    noteStyle: TextStyle,
    marked: Boolean,
    moves: Boolean,
    touches: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val measurer = rememberTextMeasurer(cacheSize = 4)
    Layout(content, modifier) { measurables, constraints ->
        val loose = Constraints(maxWidth = constraints.maxWidth)

        fun part(id: RowPart) = measurables.firstOrNull { it.layoutId == id }
        val icon = requireNotNull(part(RowPart.ICON)).measure(loose)
        val chevron = part(RowPart.CHEVRON)?.measure(loose)
        val start = icon.width + IconGap.roundToPx()
        val chevronRoom = chevron?.let { it.width + ChevronGap.roundToPx() } ?: 0
        val full = (constraints.maxWidth - start - chevronRoom).coerceAtLeast(0)
        val end = part(RowPart.END)?.measure(Constraints(maxWidth = full))
        val beside = end?.let { (full - it.width - EndGap.roundToPx()).coerceAtLeast(0) } ?: full

        fun lines(
            text: AnnotatedString,
            style: TextStyle,
            width: Int,
        ) = measurer.measure(text, style, maxLines = 4, constraints = Constraints(maxWidth = width.coerceAtLeast(1))).lineCount

        fun squeezed(): Boolean {
            val nameLines = lines(AnnotatedString(name), AppTileName, beside)
            val noteLines = note?.let { lines(it, noteStyle, beside - if (marked) (NoteMark + NoteMarkGap).roundToPx() else 0) } ?: 1
            val roomy = constraints.maxWidth / (density * fontScale) >= ROOMY - ROW_SIDES
            return minOf(nameLines, 2) + noteLines > 3 || (!roomy && nameLines > 2)
        }
        val under = end != null && moves && squeezed()
        val words = requireNotNull(part(RowPart.WORDS)).measure(Constraints(maxWidth = if (under) full else beside))

        // A pill's touch area is taller than it is drawn: its own room is part of the gap.
        val touch = if (touches) PillTouch.roundToPx() else 0
        val top = maxOf(icon.height, words.height)
        val tail = if (under) UnderGap.roundToPx() - touch + requireNotNull(end).height - touch else 0
        val height = maxOf(top + tail, if (under) 0 else end?.height ?: 0, chevron?.height ?: 0, constraints.minHeight)
        val lead = if (under) top else height
        layout(constraints.maxWidth, height) {
            icon.placeRelative(0, (lead - icon.height) / 2)
            words.placeRelative(start, (lead - words.height) / 2)
            chevron?.placeRelative(constraints.maxWidth - chevron.width, (height - chevron.height) / 2)
            if (end != null) {
                if (under) {
                    end.placeRelative(start, top + UnderGap.roundToPx() - touch)
                } else {
                    end.placeRelative(constraints.maxWidth - chevronRoom - end.width, (height - end.height) / 2)
                }
            }
        }
    }
}

private val ChevronGap = 4.dp
private val UnderGap = 10.dp

/** A row's pill is drawn 34 and touched 48: this much of it, above and below, is not drawn. */
private val PillTouch = 7.dp

/** The gutters and padding round a row, so [ROOMY] can be read as the whole screen's. */
private const val ROW_SIDES = 56f

// ------------------------------------------------------------------ previews

@Composable
private fun AppRowSamples() {
    Column(Modifier.padding(Gutter), verticalArrangement = Arrangement.spacedBy(AppRowGap)) {
        val by = AnnotatedString("by Nadia Karim")
        AppRow("Pocket Recipes", "a", "", note = by, end = AppEnd.Pill("Install") {}, onClick = {})
        AppRow("Neighbourhood Recycling and Bin Day", "b", "", note = by, end = AppEnd.Pill("Install") {}, onClick = {})
        AppRow("Habit Garden", "c", "", note = AnnotatedString("Checking the install"), noteTone = Tone.WARN, end = AppEnd.Waiting())
        AppRow(
            "Lift Log",
            "d",
            "",
            note = AnnotatedString("Not from Google Play"),
            noteTone = Tone.WARN,
            noteMark = Lucide.TriangleAlert,
            end = AppEnd.Pill("Install") {},
            onClick = {},
        )
        AppRow("Steps Daily", "e", "", note = by, end = AppEnd.Done("Installed"), onClick = {})
        AppRow("Quiet Timer", "f", "", note = AnnotatedString("Removed"), end = AppEnd.Tick(), dimmed = true)
        AppRow("Chess Clock", "g", "", note = by, end = AppEnd.Pill("Install") {}, dimmed = true)
        AppRowLoading(end = 70.dp)
    }
}

@Preview(name = "App rows, 360dp", widthDp = 360)
@Preview(name = "App rows, font 1.5", widthDp = 360, fontScale = 1.5f)
@Composable
private fun AppRowPreview() = TestTrackTheme(darkTheme = false) { AppRowSamples() }

@Preview(name = "App rows, dark", widthDp = 360)
@Composable
private fun AppRowDarkPreview() = TestTrackTheme(darkTheme = true) { AppRowSamples() }
