package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The parts of an [AppRow], named for [AppRowLayout] with layoutId. */
internal enum class RowPart { ICON, WORDS, END, CHEVRON }

/**
 * The icon, the words and the end, side by side. Where the end would leave the words more than the
 * icon's height (three lines), or a name on a narrow row less than it needs, it goes under the words. The words are measured here first, so
 * it is right from the first frame. In a list the end also goes under wherever its label is too long for
 * the screen, or the screen is narrow for its text size. That asks nothing of the row's own words, so
 * buttons do not stand beside on one row and under on the next.
 */
@Composable
internal fun AppRowLayout(
    name: String,
    note: AnnotatedString?,
    noteStyle: TextStyle,
    marked: Boolean,
    /** The end may go under the words. */
    moves: Boolean,
    /** The end is touched taller than it is drawn. */
    touches: Boolean,
    /** The end is words alone, with no ground of its own to line up. */
    bare: Boolean,
    /** One of a list, rather than a card's own heading. */
    listed: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val measurer = rememberTextMeasurer(cacheSize = 4)
    Layout(content, modifier) { measurables, constraints ->
        fun part(id: RowPart) = measurables.firstOrNull { it.layoutId == id }
        val icon = requireNotNull(part(RowPart.ICON)).measure(Constraints())
        val chevron = part(RowPart.CHEVRON)?.measure(Constraints())
        val start = icon.width + AppRowIconGap.roundToPx()
        val chevronRoom = chevron?.let { it.width + ChevronGap.roundToPx() } ?: 0
        val width =
            if (constraints.hasBoundedWidth) {
                constraints.maxWidth
            } else {
                // Measured with no limit, as in a row that scrolls sideways: as wide as it asks for.
                val asked = part(RowPart.END)?.let { it.maxIntrinsicWidth(Constraints.Infinity) + AppRowEndGap.roundToPx() } ?: 0
                val words = requireNotNull(part(RowPart.WORDS)).maxIntrinsicWidth(Constraints.Infinity)
                maxOf(constraints.minWidth, start + words + asked + chevronRoom)
            }
        val full = (width - start - chevronRoom).coerceAtLeast(0)
        val end = part(RowPart.END)?.measure(Constraints(maxWidth = full))
        val beside = end?.let { (full - it.width - AppRowEndGap.roundToPx()).coerceAtLeast(0) } ?: full

        fun lines(
            text: AnnotatedString,
            style: TextStyle,
            room: Int,
        ) = measurer.measure(text, style, maxLines = 4, constraints = Constraints(maxWidth = room.coerceAtLeast(1))).lineCount

        val narrow = width / (density * fontScale) < ROOMY - ROW_SIDES

        fun squeezed(): Boolean {
            val nameLines = lines(AnnotatedString(name), AppTileName, beside)
            val noteLines = note?.let { lines(it, noteStyle, beside - if (marked) (NoteMark + NoteMarkGap).roundToPx() else 0) } ?: 1
            return minOf(nameLines, 2) + noteLines > 3 || (narrow && nameLines > 2)
        }
        val under = end != null && moves && ((listed && (narrow || beside < LeastWords.roundToPx())) || squeezed())
        val words = requireNotNull(part(RowPart.WORDS)).measure(Constraints(maxWidth = if (under) full else beside))

        // A button's own room above and below what is drawn is part of the gap.
        val touch = if (under && touches) hiddenBand(requireNotNull(end).height) else 0
        val top = maxOf(icon.height, words.height)
        val tail = if (under) UnderGap.roundToPx() - touch + requireNotNull(end).height - touch else 0
        val height = maxOf(top + tail, if (under) 0 else end?.height ?: 0, chevron?.height ?: 0, constraints.minHeight)
        val lead = if (under) top else height
        layout(width, height) {
            icon.placeRelative(0, (lead - icon.height) / 2)
            words.placeRelative(start, (lead - words.height) / 2)
            chevron?.placeRelative(width - chevron.width, (height - chevron.height) / 2)
            if (end != null) {
                if (under) {
                    // Words with no ground start where the words over them do.
                    end.placeRelative(start - if (bare) BareInset.roundToPx() else 0, top + UnderGap.roundToPx() - touch)
                } else {
                    end.placeRelative(width - chevronRoom - end.width, (height - end.height) / 2)
                }
            }
        }
    }
}

/**
 * How much of a button [height] px tall is touched but not drawn, above and again below. A pill is drawn
 * 34 or its line and padding, whichever is more, in a 48 touch target; past 48 it is all drawn.
 */
internal fun Density.hiddenBand(height: Int): Int {
    if (height > PillTouch.roundToPx()) return 0
    val drawn = maxOf(PillDrawn.toPx(), PillLine.toPx() + PillPadding.toPx())
    return ((height - drawn) / 2).toInt().coerceIn(0, MostHidden.roundToPx())
}

private val ChevronGap = 4.dp
private val UnderGap = 10.dp

private val PillTouch = 48.dp
private val PillDrawn = 34.dp
private val PillLine = 20.sp
private val PillPadding = 14.dp
private val MostHidden = 7.dp

/** What an [InlineAction] keeps free before its words. */
private val BareInset = 8.dp

/** Below this much room (the screen's width over its text size) every end in a list goes under. */
private const val ROOMY = 340f

/** The least room for the words of a listed row beside its end: about "Neighbourhood" in the name's size. */
private val LeastWords = 120.sp

/** The gutters and padding round a row, so [ROOMY] can be read as the whole screen's. */
private const val ROW_SIDES = 56f
