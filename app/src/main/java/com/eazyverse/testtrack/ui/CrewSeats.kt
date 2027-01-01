package com.eazyverse.testtrack.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * A crew's places, drawn: as tiles with the apps in them, as tiles counted from outside,
 * and as one bar of how full it is.
 */

/**
 * How full the crew is, as one bar and one sentence.
 *
 * Apps seen on Play only. One still waiting for the check is drawn behind the fill in a fainter
 * tone rather than counted into it, because the crew does not start until Play has shown it.
 *
 * A tick a seat rather than a smooth bar. A crew is a countable number of people and the number is
 * small enough to see, so counting the gaps answers "how many more" without reading the sentence.
 */
@Composable
fun SeatMeter(
    confirmed: Int,
    checking: Int,
    /** The crew's own size: one tick each. */
    size: Int,
    modifier: Modifier = Modifier,
) {
    val lit by animateFloatAsState(confirmed.toFloat(), tween(450), label = "seats")
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(size) { index ->
            val filled = index < lit
            val held = !filled && index < confirmed + checking
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        when {
                            filled -> Tt.colors.primary
                            held -> Tt.colors.tile
                            else -> Tt.colors.track
                        },
                    ),
            )
        }
    }
}

/**
 * The crew as boxes, eight to a row, when there are no names to put in them: the open crew, seen from
 * outside. Seen on Play is solid, still waiting is faint, free is a dashed outline.
 */
@Composable
fun SeatCountTiles(
    filled: Int,
    taken: Int,
    /** The crew's own size: one box each. */
    size: Int,
    modifier: Modifier = Modifier,
    /** The taken seats' app icons, confirmed first. A seat without one has the plain app tile. */
    icons: List<String> = emptyList(),
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val side = (maxWidth - SeatGap * (SEATS_IN_ROW - 1)) / SEATS_IN_ROW
        Column(verticalArrangement = Arrangement.spacedBy(SeatGap)) {
            (0 until size).chunked(SEATS_IN_ROW).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(SeatGap)) {
                    row.forEach { index ->
                        if (index >= taken) {
                            FreeAppPlace(side, next = index == taken)
                        } else {
                            // The app itself, where it has an icon: a crew reads as the apps in it. One
                            // still being checked is drawn faint. No names: the open crew is faces only.
                            Box(if (index < filled) Modifier else Modifier.alpha(APP_DIM)) {
                                AppMark("", "", icons.getOrNull(index).orEmpty(), size = side)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The seats' own grid, which the loading card draws too. */
internal const val SEATS_IN_ROW = 8
internal val SeatGap = 5.dp
