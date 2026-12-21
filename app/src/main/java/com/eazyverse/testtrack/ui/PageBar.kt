package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.ui.theme.Tt

/** The padding at each end of the bar, before the 48dp buttons. */
private val BarPadding = 4.dp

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

/** The touch target every bar button gets. */
private val BarButton = 48.dp

/**
 * How far the back arrow's glyph sits from the screen's left edge: the bar's 4dp, the 12dp of the
 * 48dp button around its 24dp icon, and the 6dp the arrow leaves empty inside its own box. The
 * last thing on the right ends exactly this far from the right edge, so the two ends mirror.
 */
internal val BarEdge = 22.dp

/**
 * The bar across the top of every page you go back from.
 *
 * Clear, 48dp at the least, with no window insets of its own (every page is already inset where it is
 * routed), a bold title that wraps in full, and anything extra in the actions slot. Large text makes
 * it taller; when the title's longest word has no room beside the actions, they move under it.
 * Whatever ends the actions sits [BarEdge] from the right edge, the same as the back arrow's glyph
 * from the left: a pill by its own edge, an icon through [PageBarIcon], which also moves out the
 * empty room inside its button and glyph. The back mark is always Material's arrow_back_ios_new, or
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
                    IconButton(onClick = onBack) {
                        if (close) {
                            Icon(Lucide.X, "Close", Modifier.size(24.dp), tint = t.text)
                        } else {
                            Icon(painterResource(R.drawable.ic_arrow_back_ios_new), "Back", tint = t.text)
                        }
                    }
                },
                {
                    val room = if (loading || subtitle != null) SubtitledRoom else TitleRoom
                    Column(Modifier.padding(start = 4.dp, top = room, bottom = room)) {
                        if (loading) {
                            BarSkeleton()
                        } else {
                            BarTitle(title, titleEnd)
                            if (subtitle != null) BarSubtitle(subtitle, subtitleTone)
                        }
                    }
                },
                {
                    Row(Modifier.padding(end = BarEdge - BarPadding), verticalAlignment = Alignment.CenterVertically) {
                        CompositionLocalProvider(LocalContentColor provides t.text2) {
                            if (count != null) PageBarCount(count)
                            actions()
                        }
                    }
                },
            ),
        modifier = modifier.fillMaxWidth().heightIn(min = BarHeight).padding(horizontal = BarPadding),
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
        // The least a text can be is its longest word, so a word is never broken to fit the actions.
        val under = titles.first().minIntrinsicWidth(Constraints.Infinity) > room - end.width
        val title = titles.first().measure(loose.copy(maxWidth = if (under) room else room - end.width))
        val line = maxOf(constraints.minHeight, back.height, maxOf(title.height, if (under) 0 else end.height))
        layout(constraints.maxWidth, line + if (under) end.height else 0) {
            back.placeRelative(0, (line - back.height) / 2)
            title.placeRelative(back.width, (line - title.height) / 2)
            end.placeRelative(constraints.maxWidth - end.width, if (under) line else (line - end.height) / 2)
        }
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

/**
 * An icon in the bar's actions. Its 48dp button is moved toward the edge by the room the button
 * and the glyph leave empty on that side, so the glyph itself ends [BarEdge] from the edge, as the
 * back arrow's starts at the other. [content] replaces the icon, such as a spinner while it works.
 */
@Composable
fun PageBarIcon(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Tt.colors.text2,
    size: Dp = 22.dp,
    enabled: Boolean = true,
    content: @Composable () -> Unit = { Icon(icon, label, Modifier.size(size), tint = tint) },
) {
    IconButton(onClick, Modifier.offset(x = barEndShift(icon, size)).then(modifier), enabled) { content() }
}

/**
 * How far to move a 48dp bar button holding [icon] at [size] so the glyph, not the button, ends
 * on [BarEdge]. For an action that wraps its button with more (a menu anchored to it), put this
 * on the wrapper instead of using [PageBarIcon].
 */
@Composable
internal fun barEndShift(
    icon: ImageVector,
    size: Dp,
): Dp =
    remember(icon, size) {
        // Read off the drawing itself: Lucide's glyphs leave anything from 1 to 10 units of a
        // 24-unit box empty on the right, so one fixed nudge cannot fit them all.
        val drawn = glyphRight(icon.root) ?: icon.viewportWidth
        val empty = (icon.viewportWidth - drawn).coerceAtLeast(0f) / icon.viewportWidth
        (BarButton - size) / 2 + size * empty
    }

/** The rightmost point any path in [group] paints, its stroke included, in viewport units. */
private fun glyphRight(group: VectorGroup): Float? =
    group
        .mapNotNull { node ->
            when (node) {
                is VectorGroup -> glyphRight(node)
                is VectorPath -> {
                    val bounds = PathParser().addPathNodes(node.pathData).toPath().getBounds()
                    if (bounds.width == 0f && bounds.height == 0f) {
                        null
                    } else {
                        bounds.right + if (node.stroke != null) node.strokeLineWidth / 2 else 0f
                    }
                }
            }
        }.maxOrNull()
