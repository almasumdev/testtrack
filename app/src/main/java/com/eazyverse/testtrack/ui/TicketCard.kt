package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.ui.theme.Tt

/** Trimmed line heights keep the font's own padding from adding hidden height to a tile's words. */
internal val TicketLineHeight =
    LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.Both)

/**
 * The ticket every Circle tab draws its list in: a notched card on the page ground with a 1dp
 * line, the app's mark and words in the sizes of [AppRow], and a stub at the end behind a tear line.
 *
 * [leading] is the app's mark at [rowIconSize], [stub] is one of the TicketStub pieces, and the whole card is the
 * tap target when [onClick] is given. The note may carry a small [noteIcon], and both are drawn in
 * [noteTone].
 */
@Composable
internal fun TicketCard(
    leading: @Composable () -> Unit,
    title: String,
    note: String,
    modifier: Modifier = Modifier,
    noteIcon: ImageVector? = null,
    noteTone: Color = Tt.colors.text3,
    noteWeight: FontWeight = FontWeight.Normal,
    onClick: (() -> Unit)? = null,
    /** Full for now: the mark and the stub faded as [AppRow] fades them, the note still readable. */
    dimmed: Boolean = false,
    stub: @Composable () -> Unit,
) {
    val t = Tt.colors
    val faded = if (dimmed) Modifier.alpha(APP_DIM) else Modifier
    TicketFrame(modifier, onClick, { Box(faded) { leading() } }, { Box(faded.fillMaxHeight()) { stub() } }) {
        Text(
            title.isolated(),
            style = AppTileName,
            color = if (dimmed) t.text3 else t.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        AppRowNoteLine(AnnotatedString(note), noteIcon, noteTone, AppRowNote.copy(fontWeight = noteWeight), maxLines = 3)
    }
}

/**
 * The ticket's outline and layout, with its text block left to the caller (the loading card fills it with bars).
 *
 * With [torn] the stub has come away from the body along a zigzag: each piece is its own shape,
 * and the stub, in [stubFill], is drawn a little down and away from the body and turned a few degrees.
 * That is drawing only, so the layout is the same as a whole ticket's. [line] is the border.
 */
@Composable
internal fun TicketFrame(
    modifier: Modifier,
    onClick: (() -> Unit)?,
    leading: @Composable () -> Unit,
    stub: @Composable () -> Unit,
    torn: Boolean = false,
    stubFill: Color = Tt.colors.leafAccentSoft,
    line: Color = Tt.colors.cardLine,
    text: @Composable ColumnScope.() -> Unit,
) {
    val t = Tt.colors
    if (torn) {
        val body = remember { TornTicketShape(TornPart.BODY) }
        val piece = remember { TornTicketShape(TornPart.STUB) }
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Box(modifier.fillMaxWidth().heightIn(min = 76.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 76.dp)
                    .clip(body)
                    .background(t.bg)
                    .border(1.dp, line, body)
                    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            ) {
                TicketFace(leading, text)
                Spacer(Modifier.width(TICKET_STUB))
            }
            Row(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        translationX = if (rtl) -6.dp.toPx() else 6.dp.toPx()
                        translationY = 2.dp.toPx()
                        rotationZ = if (rtl) -4f else 4f
                        // Turns about the middle of the stub, not of the whole ticket.
                        val middle = TICKET_STUB.toPx() / 2f / size.width
                        transformOrigin = TransformOrigin(if (rtl) middle else 1f - middle, 0.5f)
                    }.clip(piece)
                    .background(stubFill)
                    .border(1.dp, line, piece)
                    // Taps on the stub open the review too; no second button for a screen reader.
                    .pointerInput(onClick) { if (onClick != null) detectTapGestures { onClick() } },
            ) {
                Spacer(Modifier.weight(1f))
                stub()
            }
        }
        return
    }
    WholeTicket(modifier, onClick, stub, line = line) { TicketFace(leading, text) }
}

/**
 * A whole ticket's outline, ground and tap, with all of its [body] left to the caller, such as the
 * volunteer card with its lines of facts. The body takes the row's weight. It is laid
 * out first and the stub takes its height, so the body may decide by its width what stands where.
 */
@Composable
internal fun WholeTicket(
    modifier: Modifier,
    onClick: (() -> Unit)?,
    stub: @Composable () -> Unit,
    line: Color = Tt.colors.cardLine,
    role: Role? = null,
    /** What TalkBack says a tap does. */
    clickLabel: String? = null,
    body: @Composable RowScope.() -> Unit,
) {
    val shape = remember { TicketShape() }
    Layout(
        listOf({ Row(content = body) }, stub),
        modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .clip(shape)
            .background(Tt.colors.bg)
            .border(1.dp, line, shape)
            .then(if (onClick != null) Modifier.clickable(role = role, onClickLabel = clickLabel, onClick = onClick) else Modifier),
    ) { (bodies, stubs), constraints ->
        val end = TICKET_STUB.roundToPx()
        val start = constraints.maxWidth - end
        // At big text the stub can be the taller of the two.
        val least = maxOf(constraints.minHeight, stubs.first().minIntrinsicHeight(end))
        val face = bodies.first().measure(Constraints(minWidth = start, maxWidth = start, minHeight = least))
        val piece = stubs.first().measure(Constraints.fixed(end, face.height))
        layout(constraints.maxWidth, face.height) {
            face.placeRelative(0, 0)
            piece.placeRelative(start, 0)
        }
    }
}

/** The ticket's body side: the mark and the text column, padded the same whole or torn. */
@Composable
private fun RowScope.TicketFace(
    leading: @Composable () -> Unit,
    text: @Composable ColumnScope.() -> Unit,
) {
    Row(
        Modifier.weight(1f).padding(start = 12.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), content = text)
    }
}
