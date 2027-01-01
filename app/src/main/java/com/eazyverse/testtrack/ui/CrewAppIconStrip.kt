package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.ui.theme.TestTrackTheme

/** Between two icons, and what is left of it once the icons would be smaller than [StripSnug]. */
private val StripGap = 5.dp
private val StripTightGap = 4.dp
private val StripSnug = 20.dp

/**
 * One width measurement for a strip of square app slots, shared by Lobby, Run, the volunteer cards
 * and their loaders. The gap never changes with the count: the icons are as big as [count] of them
 * can be, up to [AppIconSize.Line]. A big crew fills the row from edge to edge, and a small one
 * stands together at the start. [content] draws exactly [count] slots, each as wide as it is told.
 */
@Composable
internal fun CrewAppIconStrip(
    count: Int,
    description: String? = null,
    content: @Composable (Dp) -> Unit,
) {
    if (count <= 0) return
    BoxWithConstraints(
        Modifier.fillMaxWidth().then(
            if (description == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = description },
        ),
    ) {
        val density = LocalDensity.current
        val fit = density.stripFit(constraints.maxWidth, count)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = fit) { content(with(density) { fit.side.toDp() }) }
    }
}

/** Where [count] slots stand in a row [width] pixels wide. */
internal fun Density.stripFit(
    width: Int,
    count: Int,
): StripFit {
    fun side(gap: Int) = (width - gap * (count - 1)) / count
    val gap = StripGap.roundToPx().let { if (side(it) < StripSnug.roundToPx()) StripTightGap.roundToPx() else it }
    val most = AppIconSize.Line.roundToPx()
    val side = side(gap).coerceIn(1, most)
    val left = width - side * count - gap * (count - 1)
    return StripFit(side, gap, count, spare = if (side(gap) in 1..most) left else 0)
}

/**
 * Slots [side] pixels wide, [gap] apart. [spare] is what whole pixels leave over in a full row, always
 * fewer than there are slots: it goes one pixel to a gap, so the last slot ends exactly at the edge.
 */
internal data class StripFit(
    val side: Int,
    val gap: Int,
    private val count: Int,
    private val spare: Int,
) : Arrangement.Horizontal {
    /** How far slot [index] stands from the start edge. */
    fun start(index: Int): Int = index * (side + gap) + if (count > 1) index * spare / (count - 1) else 0

    override fun Density.arrange(
        totalSize: Int,
        sizes: IntArray,
        layoutDirection: LayoutDirection,
        outPositions: IntArray,
    ) = sizes.forEachIndexed { index, size ->
        val start = start(index)
        outPositions[index] = if (layoutDirection == LayoutDirection.Ltr) start else totalSize - start - size
    }
}

@Composable
private fun StripSample(dark: Boolean) =
    TestTrackTheme(darkTheme = dark) {
        Surface {
            Column(Modifier.padding(32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf(3, 6, 10, 16).forEach { count ->
                    CrewAppIconStrip(count) { side ->
                        repeat(count) { if (it < count / 2) AppTile("App $it", side) else FreeAppPlace(side) }
                    }
                }
            }
        }
    }

@Preview(widthDp = 360)
@Preview(widthDp = 360, fontScale = 1.5f)
@Composable
private fun StripPreview() = StripSample(dark = false)

@Preview(widthDp = 360)
@Composable
private fun StripDarkPreview() = StripSample(dark = true)
