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
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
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
 *    way round. Where the end would squeeze them past that, it goes under the words. On a narrow phone
 *    at big text every row puts it there, so a list stays even. See [AppRowLayout].
 *  - A chevron only where a tap opens something, never where it only does what the pill does.
 */

/** Between two rows of a list. */
internal val AppRowGap = 8.dp

/** How strongly an app that is out, full or not up yet is drawn: its icon, its button, its strip icon. */
internal const val APP_DIM = 0.45f

internal val AppRowPadding = 12.dp
internal val AppRowMinHeight = 76.dp
internal val AppRowIconGap = 12.dp
internal val AppRowEndGap = 8.dp
private val ChevronSize = 18.dp
private val MarkSize = 22.dp

/** The words under a name: quiet, or in a tone's own ink and a little bolder. */
internal val AppRowNote = tileStyle(12.5f, 14f, FontWeight.Normal)
internal val AppRowNoteStrong = tileStyle(12.5f, 14f, FontWeight.SemiBold)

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

    /**
     * Anything else no wider than about 90dp, such as My apps' count. It stays at the end, or with
     * [moves], for a bare action such as Report, it goes under the words as a pill does.
     */
    class Own(
        val moves: Boolean = false,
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
    /** One of a picker's choices, chosen or not, as a screen reader says it; null for a plain button. */
    selected: Boolean? = null,
    /** The tile's ground, such as a dialog's own for rows on one. */
    ground: Color = Tt.colors.bg,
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
                    .background(if (lit) t.leafAccentSoft else ground)
                    .then(if (lit) Modifier else Modifier.border(1.dp, t.cardLine, shape))
                    .appRowTap(tap, onClickLabel, selected)
                    .padding(start = AppRowPadding, end = if (chevron) 8.dp else AppRowPadding, top = AppRowPadding, bottom = AppRowPadding)
            // The source mark hangs under the icon, so the press shape keeps room for it.
            tap != null ->
                Modifier.clip(shape).appRowTap(tap, onClickLabel, selected).padding(bottom = if (live != null) AppHeadMarkRoom else 0.dp)
            else -> Modifier
        }
    // With no tap of its own a row is still one thing to a screen reader, unless the card round it is the tap.
    val spoken = if (tap == null && !opens) Modifier.semantics(mergeDescendants = true) {} else Modifier
    val bare = end is AppEnd.Own && end.moves
    AppRowLayout(
        nameText,
        note.takeIf { noteRow == null && !noteCuts },
        noteStyle,
        marked = noteMark != null,
        // A bare mark is small enough to stay where it is.
        moves = end is AppEnd.Pill || end is AppEnd.Done || end is AppEnd.Chip || bare,
        touches = end is AppEnd.Pill || bare,
        bare = bare,
        listed = framed || bare,
        modifier.fillMaxWidth().then(spoken).then(frame),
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
    selected: Boolean?,
): Modifier =
    when {
        onClick == null -> this
        selected != null -> selectable(selected, role = Role.RadioButton, onClick = onClick)
        else -> clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
    }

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

internal val NoteMark = 12.dp
internal val NoteMarkGap = 4.dp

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
        Spacer(Modifier.width(AppRowIconGap))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Skeleton(name, 15.dp)
            Skeleton(note, 11.dp)
        }
        if (end != null) {
            Spacer(Modifier.width(AppRowEndGap))
            Skeleton(end, 34.dp, 17.dp)
        }
    }
}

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
