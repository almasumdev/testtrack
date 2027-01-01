package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.viewmodel.SpotState
import com.eazyverse.testtrack.viewmodel.VolunteerSpot

/**
 * The last line of a crew card: a chip at the start, a [RowPill] at the end, and a few words before the pill.
 * The words are never broken to squeeze in between. Where the three do not fit side by side, the words
 * take the line above, from the start edge. Where the chip and the pill alone do not fit, the pill goes
 * under the chip, at the end. All of it is measured here, so it is right from the first frame, in any
 * language and at any text size.
 */
@Composable
internal fun CardFoot(
    chip: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    note: @Composable () -> Unit = {},
    pill: @Composable () -> Unit = {},
) {
    Layout(listOf(chip, note, pill), modifier.fillMaxWidth()) { (chips, notes, pills), constraints ->
        val width = constraints.maxWidth
        val gap = FootGap.roundToPx()
        val loose = Constraints(maxWidth = width)
        val start = chips.first().measure(loose)
        val end = pills.firstOrNull()?.measure(loose)
        val words = notes.firstOrNull()
        val endRoom = end?.let { it.width + gap } ?: 0
        val wordsRoom = words?.let { it.maxIntrinsicWidth(Constraints.Infinity) + gap } ?: 0
        val above = start.width + wordsRoom + endRoom > width
        val under = start.width + endRoom > width
        val text = words?.measure(loose)

        // The pill is touched taller than it is drawn, and that room is part of the gap over it.
        val hidden = end?.let { hiddenBand(it.height) } ?: 0
        val line = if (under) start.height else maxOf(start.height, end?.height ?: 0, if (above) 0 else text?.height ?: 0)
        // Over a line with the pill, the gap is to the taller of the two as they are drawn.
        val air = if (under || end == null) 0 else minOf(hidden, (line - start.height) / 2)
        val top = if (above && text != null) text.height + gap - air else 0
        val pillTop = if (under) top + line + gap - hidden else top + (line - (end?.height ?: 0)) / 2
        val height = if (under && end != null) pillTop + end.height else top + line
        layout(width, height) {
            start.placeRelative(0, top + (line - start.height) / 2)
            text?.placeRelative(if (above) 0 else width - endRoom - text.width, if (above) 0 else (line - text.height) / 2)
            end?.placeRelative(width - end.width, pillTop)
        }
    }
}

private val FootGap = 8.dp

@Composable
private fun CardFootSamples() {
    val spot =
        VolunteerSpot("crew-61", "Crew 61", 4, 14, free = 2, icons = emptyList(), firstNight = 5, tix = 200, state = SpotState.OPEN)
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VolunteerSpotRow(spot, {}, {})
        VolunteerSpotRow(spot, {}, {}, canTake = false)
        VolunteerSpotRow(spot.copy(state = SpotState.VOLUNTEERING), {}, {})
    }
}

@Preview(name = "Card foot, 360dp", widthDp = 360)
@Preview(name = "Card foot, font 1.5", widthDp = 360, fontScale = 1.5f)
@Composable
private fun CardFootPreview() = TestTrackTheme(darkTheme = false) { CardFootSamples() }

@Preview(name = "Card foot, dark", widthDp = 360)
@Composable
private fun CardFootDarkPreview() = TestTrackTheme(darkTheme = true) { CardFootSamples() }
