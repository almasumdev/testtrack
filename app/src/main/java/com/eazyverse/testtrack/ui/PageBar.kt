package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.VerticalAlignmentLine
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import mkit.ui.TapBox

/**
 * The bar's least height, the UI standard's 48. One line of the 20/24 title stands in it with 12 over
 * and under, and a title with a 12.5/16 subtitle with 4. Longer or larger text makes the bar taller.
 */
private val BarHeight = 48.dp
private val TitleRoom = 12.dp
private val SubtitledRoom = 4.dp

/** The title, 20/24 bold on every page, and the line under it. Both wrap, never cut. */
private val TitleStyle = tileStyle(20f, 24f, FontWeight.Bold)
private val SubtitleQuiet = tileStyle(12.5f, 16f, FontWeight.Medium)
private val SubtitleLoud = TextStyles.HintStyle

/** How a bar's subtitle speaks: a plain fact, running short, settled, or gone wrong. */
enum class BarTone { NORMAL, WARN, OK, BAD }

/** A bar button: a 24dp glyph and a 40dp round ripple in a touch box 40 wide and 48 tall, as the kit's. */
private val BarGlyph = 24.dp
private val BarButtonWidth = 40.dp
private val BarButtonHeight = 48.dp

/**
 * What is drawn at each end of the bar stands this far from the edge of the screen, just inside the
 * cards at 16 and the same as the kit's own bar on About. At the start that is the 3dp before the back
 * button, the 8dp of the button around its glyph, and the 6dp the arrow leaves empty in its own box.
 */
internal val BarEdge = 17.dp

/** The room before the back button. The X of [PageBar]'s close draws 1dp wider, so it stands at 16. */
private val BarStart = 3.dp

/**
 * The bar across the top of every page you go back from.
 *
 * Clear, 48dp at the least, with no window insets of its own (every page is already inset where it is
 * routed), a bold title that wraps in full, and anything extra in the actions slot. Large text makes
 * it taller; when the title's longest word has no room beside the actions, they move under it.
 * Whatever ends the actions is drawn up to [BarEdge] from the right edge, the same as the back
 * arrow's glyph from the left: a pill by its own edge, an icon by its glyph when it is a
 * [PageBarIcon], which tells the bar how much of its button is empty. Icons stand side by side with
 * nothing between, 16dp from glyph to glyph. The title starts right after the back button, 43dp from
 * the edge. The back mark is always Material's arrow_back_ios_new, or
 * Lucide's X in the same slot when [close] is set (a selection to let go of).
 */
@Composable
fun PageBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** A small mark after the title, such as a muted chat's bell. */
    titleEnd: (@Composable () -> Unit)? = null,
    /** An X in place of the back arrow: the bar closes something on the page rather than leaving it. */
    close: Boolean = false,
    /** False while the page must stay open: the back mark fades and takes no taps. */
    canLeave: Boolean = true,
    /** One quiet line under the title, such as how long is left; at normal text the bar stays 48. */
    subtitle: String? = null,
    subtitleTone: BarTone = BarTone.NORMAL,
    /** A figure at the bar's end, before [actions], such as "1 of 3" in a run of pages. */
    count: String? = null,
    /** The title and subtitle as skeleton bars, while the page loads. */
    loading: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val t = Tt.colors
    Layout(
        contents =
            listOf(
                {
                    val label = tr(if (close) R.string.common_close else R.string.common_back)
                    BarButton(label, onBack, Modifier.padding(start = BarStart), enabled = canLeave) {
                        val ink = if (canLeave) t.text else t.text.copy(alpha = 0.38f)
                        if (close) {
                            Icon(Lucide.X, null, Modifier.size(BarGlyph), tint = ink)
                        } else {
                            Icon(painterResource(R.drawable.ic_arrow_back_ios_new), null, Modifier.size(BarGlyph), tint = ink)
                        }
                    }
                },
                {
                    val room = if (loading || subtitle != null) SubtitledRoom else TitleRoom
                    Column(Modifier.padding(vertical = room)) {
                        if (loading) {
                            BarSkeleton()
                        } else {
                            BarTitle(title, titleEnd)
                            if (subtitle != null) BarSubtitle(subtitle, subtitleTone)
                        }
                    }
                },
                {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CompositionLocalProvider(LocalContentColor provides t.text2) {
                            if (count != null) PageBarCount(count)
                            actions()
                        }
                    }
                },
            ),
        modifier = modifier.fillMaxWidth().heightIn(min = BarHeight),
        measurePolicy = BarPolicy,
    )
}

/** The back button, the title in the room left, and the actions at the end or, with no room, under the title. */
private val BarPolicy =
    MultiContentMeasurePolicy { (backs, titles, ends), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val back = backs.first().measure(loose)
        val end = ends.first().measure(loose)
        val room = (constraints.maxWidth - back.width).coerceAtLeast(0)
        val endWidth = end.width + BarEdge.roundToPx() - emptyEnd(end)
        // The least a text can be is its longest word, so a word is never broken to fit the actions.
        val under = titles.first().minIntrinsicWidth(Constraints.Infinity) > room - endWidth
        val title = titles.first().measure(loose.copy(maxWidth = if (under) room else room - endWidth))
        val line = maxOf(constraints.minHeight, back.height, maxOf(title.height, if (under) 0 else end.height))
        layout(constraints.maxWidth, line + if (under) end.height else 0) {
            back.placeRelative(0, (line - back.height) / 2)
            title.placeRelative(back.width, (line - title.height) / 2)
            end.placeRelative(constraints.maxWidth - endWidth, if (under) line else (line - end.height) / 2)
        }
    }

/** Where the glyph of a [PageBarIcon] ends, at the right and, right to left, at the left. */
private val GlyphRight = VerticalAlignmentLine { a, b -> maxOf(a, b) }
private val GlyphLeft = VerticalAlignmentLine { a, b -> minOf(a, b) }

/** The empty room inside the end of the actions when an icon is last, or 0 when a pill or a figure is. */
private fun MeasureScope.emptyEnd(end: Placeable): Int {
    val ltr = layoutDirection == LayoutDirection.Ltr
    val at = end[if (ltr) GlyphRight else GlyphLeft]
    if (at == AlignmentLine.Unspecified) return 0
    val empty = if (ltr) end.width - at else at
    // Further in than one button, the glyph is not the last thing.
    return if (empty in 0 until BarButtonWidth.roundToPx()) empty else 0
}

@Composable
private fun BarTitle(
    title: String,
    end: (@Composable () -> Unit)?,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            Modifier.weight(1f, fill = false).semantics { heading() },
            style = TitleStyle,
            color = Tt.colors.text,
        )
        end?.invoke()
    }
}

@Composable
private fun BarSubtitle(
    text: String,
    tone: BarTone,
) {
    val t = Tt.colors
    Text(
        text,
        style = if (tone == BarTone.NORMAL) SubtitleQuiet else SubtitleLoud,
        color =
            when (tone) {
                BarTone.NORMAL -> t.text3
                BarTone.WARN -> t.warn
                BarTone.OK -> t.ok
                BarTone.BAD -> t.bad
            },
    )
}

/** The title and subtitle while the page loads, in their own sizes. */
@Composable
private fun BarSkeleton() {
    Column {
        Skeleton(width = 150.dp, height = 16.dp)
        Spacer(Modifier.height(6.dp))
        Skeleton(width = 110.dp, height = 11.dp)
    }
}

/** A figure at the bar's end, such as "1 of 3": it ends [BarEdge] from the edge, as the back arrow starts. */
@Composable
fun PageBarCount(text: String) {
    Text(
        text,
        style = tileStyle(14f, 18f, FontWeight.Bold).copy(fontFeatureSettings = "tnum"),
        color = Tt.colors.text2,
    )
}

/** The one button of the bar, for the back mark and the actions alike. [label] is what a screen reader says. */
@Composable
private fun BarButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    TapBox(
        visible = BarButtonWidth,
        shape = CircleShape,
        onClick = onClick,
        label = label,
        modifier = modifier,
        touch = BarButtonHeight,
        touchWidth = BarButtonWidth,
        enabled = enabled,
    ) { content() }
}

/**
 * An icon in the bar's actions. It tells [PageBar] where its glyph ends ([barEndShift]), so when it
 * is the last one the glyph itself, not its button, ends [BarEdge] from the edge, as the back arrow's
 * starts at the other. [content] replaces the icon, such as a spinner while it works; it needs no
 * description of its own.
 */
@Composable
fun PageBarIcon(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Tt.colors.text2,
    enabled: Boolean = true,
    content: @Composable () -> Unit = { Icon(icon, null, Modifier.size(BarGlyph), tint = tint) },
) {
    val empty = barEndShift(icon)
    val telling =
        Modifier.layout { measurable, constraints ->
            val button = measurable.measure(constraints)
            val room = empty.roundToPx()
            val lines = mapOf<AlignmentLine, Int>(GlyphRight to button.width - room, GlyphLeft to room)
            layout(button.width, button.height, lines) { button.place(0, 0) }
        }
    BarButton(label, onClick, telling.then(modifier), enabled, content)
}

/**
 * How far the last button of the bar, holding [icon], moves toward the edge so the glyph and not the
 * button ends on [BarEdge]: the empty room at the button's end. Never past the screen's edge, so a thin
 * glyph (three dots) has its button at the edge and stops at 18.
 */
@Composable
internal fun barEndShift(icon: ImageVector): Dp {
    val direction = LocalLayoutDirection.current
    return remember(icon, direction) {
        // Read off the drawing itself: Lucide's glyphs leave anything from 1 to 10 units of a
        // 24-unit box empty at the end, so one fixed nudge cannot fit them all.
        val atRight = direction == LayoutDirection.Ltr || icon.autoMirror
        val drawn = glyphSides(icon.root)
        val empty =
            when {
                drawn == null -> 0f
                atRight -> icon.viewportWidth - drawn.endInclusive
                else -> drawn.start
            }.coerceAtLeast(0f) / icon.viewportWidth
        ((BarButtonWidth - BarGlyph) / 2 + BarGlyph * empty).coerceAtMost(BarEdge)
    }
}

/** The leftmost and rightmost points any path in [group] paints, its stroke included, in viewport units. */
private fun glyphSides(group: VectorGroup): ClosedFloatingPointRange<Float>? =
    group
        .mapNotNull { node ->
            when (node) {
                is VectorGroup -> glyphSides(node)
                is VectorPath -> {
                    val bounds = PathParser().addPathNodes(node.pathData).toPath().getBounds()
                    if (bounds.width == 0f && bounds.height == 0f) {
                        null
                    } else {
                        val stroke = if (node.stroke != null) node.strokeLineWidth / 2 else 0f
                        bounds.left - stroke..bounds.right + stroke
                    }
                }
            }
        }.reduceOrNull { a, b -> minOf(a.start, b.start)..maxOf(a.endInclusive, b.endInclusive) }
