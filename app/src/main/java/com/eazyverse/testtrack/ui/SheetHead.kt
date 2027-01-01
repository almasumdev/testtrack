package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.eazyverse.testtrack.ui.theme.Tt
import mkit.ui.Kit
import mkit.ui.KitIcons
import mkit.ui.TapBox

/** The title's line height, which a mark beside the title is sized from so it scales with the font. */
internal val PickerTitleLineHeight = 22.sp

/** What a sheet says about itself: its title, a line under it and what stands before it. */
internal class SheetHeadWords(
    val title: String,
    val subtitle: String? = null,
    val subtitleSingleLine: Boolean = false,
    val leading: (@Composable () -> Unit)? = null,
    /** A screen reader reads the title again when it changes. */
    val titleLiveRegion: Boolean = false,
)

/**
 * The title row. As a sheet the title is 17 at the gutter. As a page it is 20 in a row 64 high, with
 * X before it. [full] runs from 0 to 1 between the two.
 */
@Composable
internal fun SheetHead(
    head: SheetHeadWords,
    full: () -> Float,
    canClose: Boolean,
    onClose: () -> Unit,
) {
    val f = full()
    // More than a title is taller than the row, so it needs its own room over and under it.
    val room = if (head.subtitle == null && head.leading == null) 0.dp else 8.dp * f
    Layout(
        contents =
            listOf(
                { if (f > 0f) CloseMark(f, canClose, onClose) },
                { Box(Modifier.padding(top = room, bottom = 12.dp * (1f - f) + room)) { HeadWords(head, f) } },
            ),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = lerp(34.dp, 64.dp, f))
                .padding(start = lerp(Gutter, 4.dp, f), end = Gutter),
        measurePolicy = RowPolicy,
    )
}

/** The middle of what stands before the title, which X lines up with. Not there when nothing does. */
private val LeadMiddle = HorizontalAlignmentLine(::minOf)

/** X, then the words, both in the middle of the row; beside a tile X goes where the tile is. */
private val RowPolicy =
    MultiContentMeasurePolicy { (marks, heads), constraints ->
        val mark = marks.firstOrNull()?.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val start = mark?.width ?: 0
        val wide = (constraints.maxWidth - start).coerceAtLeast(0)
        val words = heads.first().measure(constraints.copy(minWidth = wide, maxWidth = wide, minHeight = 0))
        val height = maxOf(constraints.minHeight, words.height, mark?.height ?: 0)
        layout(constraints.maxWidth, height) {
            val top = (height - words.height) / 2
            val lead = words[LeadMiddle]
            val middle = if (lead == AlignmentLine.Unspecified) height / 2 else top + lead
            mark?.placeRelative(0, (middle - mark.height / 2).coerceAtLeast(0))
            words.placeRelative(start, top)
        }
    }

/** X, coming in with the page. A locked sheet keeps its place and dims it. */
@Composable
private fun CloseMark(
    f: Float,
    enabled: Boolean,
    onClose: () -> Unit,
) {
    Box(
        Modifier
            .width(52.dp * f)
            .wrapContentWidth(Alignment.Start, unbounded = true)
            .graphicsLayer { alpha = if (enabled) f else f * 0.45f },
    ) {
        TapBox(
            visible = 40.dp,
            shape = CircleShape,
            onClick = onClose,
            label = Kit.strings.close,
            touch = 48.dp,
            enabled = enabled,
        ) {
            Icon(KitIcons.close, null, Modifier.size(22.dp), tint = Tt.colors.text)
        }
    }
}

/**
 * The tile is centred on the words while the title is one line, and stays by the first line once the
 * title wraps, so a long title in big text never leaves it mid-air.
 */
@Composable
private fun HeadWords(
    head: SheetHeadWords,
    f: Float,
) {
    Layout(
        contents =
            listOf(
                {
                    head.leading?.let { Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) { it() } }
                },
                {
                    Text(
                        head.title,
                        Modifier.semantics {
                            heading()
                            if (head.titleLiveRegion) liveRegion = LiveRegionMode.Polite
                        },
                        style = lerp(Kit.type.sheetTitle, Kit.type.sheetTitleFull, f),
                        color = Tt.colors.text,
                    )
                },
                {
                    if (head.subtitle != null) {
                        Text(
                            head.subtitle,
                            Modifier.padding(top = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = Tt.colors.text3,
                            maxLines = if (head.subtitleSingleLine) 1 else Int.MAX_VALUE,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
            ),
        modifier = Modifier.fillMaxWidth(),
        measurePolicy = HeadPolicy,
    )
}

private val HeadPolicy =
    MultiContentMeasurePolicy { (leads, titles, subtitles), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val lead = leads.firstOrNull()?.measure(loose)
        val start = lead?.width ?: 0
        val room = loose.copy(maxWidth = (constraints.maxWidth - start).coerceAtLeast(0))
        val words = titles.first().measure(room)
        val under = subtitles.firstOrNull()?.measure(room)
        val text = words.height + (under?.height ?: 0)
        val tile = lead?.height ?: 0
        // The first line's height: the title's less what is from its first baseline to its last.
        val wrapped = words[LastBaseline] - words[FirstBaseline]
        val beside = if (wrapped > 0) words.height - wrapped else text
        val textTop = ((tile - beside) / 2).coerceAtLeast(0)
        val height = maxOf(tile, textTop + text)
        val leadTop = ((beside - tile) / 2).coerceAtLeast(0)
        layout(constraints.maxWidth, height, if (lead == null) emptyMap() else mapOf(LeadMiddle to leadTop + tile / 2)) {
            lead?.placeRelative(0, leadTop)
            words.placeRelative(start, textTop)
            under?.placeRelative(start, textTop + words.height)
        }
    }
