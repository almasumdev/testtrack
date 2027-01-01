package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.ui.theme.TestTrackTheme

/** How many of a crew's apps stand in a line, everywhere. */
internal const val SEATS_IN_ROW = 8

/** Between two icons and between the two lines: more than a Run card's marks hang past an icon. */
internal val SeatGap = 5.dp

/**
 * A crew's apps, [SEATS_IN_ROW] to a line: the one grid of the seat card, Lobby, Run, everything a
 * volunteer sees, and their loaders. The icons are as big as a whole line of them can be, up to
 * [most], whatever the [count], so they are one size on every card and the columns line up from card
 * to card. More than one line's worth goes on to a second, from the start edge. [content] draws
 * exactly [count] slots, each as wide as it is told.
 */
@Composable
internal fun CrewAppIconStrip(
    count: Int,
    description: String? = null,
    /** Null where a line fills the width however wide it is: the seat card and the join sheet. */
    most: Dp? = AppIconSize.Strip,
    content: @Composable (Dp) -> Unit,
) {
    if (count <= 0) return
    BoxWithConstraints(
        Modifier.fillMaxWidth().then(
            if (description == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = description },
        ),
    ) {
        val density = LocalDensity.current
        val fit = density.stripFit(constraints.maxWidth, count, most)
        Layout({ content(with(density) { fit.side.toDp() }) }, Modifier.fillMaxWidth()) { slots, room ->
            val placed = slots.map { it.measure(Constraints()) }
            layout(room.maxWidth, fit.height) {
                placed.forEachIndexed { index, slot -> slot.placeRelative(fit.start(index), fit.top(index)) }
            }
        }
    }
}

/** The grid while its apps load: [count] is how many it will hold, as far as it is known. */
@Composable
internal fun CrewAppIconStripLoading(
    count: Int,
    most: Dp? = AppIconSize.Strip,
) {
    CrewAppIconStrip(count, most = most) { side ->
        repeat(count) { Skeleton(width = side, height = side, corner = appIconCorner(side)) }
    }
}

/** Where [count] slots stand in a card's width of [width] pixels. */
internal fun Density.stripFit(
    width: Int,
    count: Int,
    most: Dp? = AppIconSize.Strip,
): StripFit {
    val gap = SeatGap.roundToPx()
    val room = (width - gap * (SEATS_IN_ROW - 1)) / SEATS_IN_ROW
    val capped = most != null && room > most.roundToPx()
    val side = if (capped) most.roundToPx() else room.coerceAtLeast(1)
    // A wide card takes them all in one line when they fit at their full size.
    val columns = if (capped && count * (side + gap) - gap <= width) maxOf(count, SEATS_IN_ROW) else SEATS_IN_ROW
    val spare = if (!capped && room > 0) width - side * SEATS_IN_ROW - gap * (SEATS_IN_ROW - 1) else 0
    return StripFit(side, gap, count, columns, spare)
}

/**
 * Slots [side] pixels wide, [gap] apart, [columns] to a line. [spare] is what whole pixels leave over
 * when a line fills the card, always fewer than it has slots: it goes one pixel to a gap, so the last
 * column ends exactly at the edge.
 */
internal data class StripFit(
    val side: Int,
    val gap: Int,
    private val count: Int,
    val columns: Int,
    private val spare: Int,
) {
    val lines: Int get() = (count + columns - 1) / columns
    val height: Int get() = lines * (side + gap) - gap

    /** How far slot [index] stands from the start edge. */
    fun start(index: Int): Int = (index % columns).let { it * (side + gap) + it * spare / (columns - 1) }

    /** How far slot [index] stands from the top. */
    fun top(index: Int): Int = index / columns * (side + gap)
}

@Composable
private fun StripSample(dark: Boolean) =
    TestTrackTheme(darkTheme = dark) {
        Surface {
            Column(Modifier.padding(32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf(3, 8, 11, 16).forEach { count ->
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
