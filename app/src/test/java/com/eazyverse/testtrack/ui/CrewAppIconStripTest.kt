package com.eazyverse.testtrack.ui

import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Widths are the strip's own: the phone less 16dp of page and 16dp of card on each side. */
class CrewAppIconStripTest {
    private val densities = listOf(1.5f, 2f, 2.625f, 3f, 3.5f)
    private val phones = listOf(320, 360, 375, 411, 430)

    private fun each(check: Density.(Int) -> Unit) =
        densities.forEach { d -> phones.forEach { Density(d).check(((it - 64) * d).toInt()) } }

    @Test fun every_count_has_one_size_and_the_same_columns() =
        each { width ->
            val full = stripFit(width, 16)
            (1..16).forEach { count ->
                val fit = stripFit(width, count)
                assertEquals(full.side, fit.side)
                repeat(count) {
                    assertEquals(full.start(it), fit.start(it))
                    assertEquals(full.top(it), fit.top(it))
                }
            }
        }

    @Test fun eight_are_one_line_and_nine_are_two_from_the_start_edge() =
        each { width ->
            val eight = stripFit(width, 8)
            val nine = stripFit(width, 9)
            assertEquals(1, eight.lines)
            assertEquals(eight.side, eight.height)
            assertEquals(2, nine.lines)
            assertEquals(0, nine.start(8))
            assertEquals(nine.side + nine.gap, nine.top(8))
            assertEquals(2 * nine.side + nine.gap, nine.height)
        }

    @Test fun a_line_ends_exactly_at_the_edge_until_the_icons_are_at_their_most() =
        each { width ->
            val fit = stripFit(width, 16)
            val end = fit.start(7) + fit.side
            // The most is more than a line needs on every phone up to 430dp wide.
            if (width <= (430 - 64) * density) assertEquals(width, end) else assertTrue(end <= width)
            val gaps = (1..7).map { fit.start(it) - fit.start(it - 1) - fit.side }
            assertTrue("$gaps", gaps.all { it == fit.gap || it == fit.gap + 1 })
        }

    @Test fun the_seat_card_has_the_same_grid_and_fills_a_wide_card_too() =
        densities.forEach { d ->
            with(Density(d)) {
                listOf(320, 360, 411, 430).forEach { phone ->
                    val width = ((phone - 64) * d).toInt()
                    assertEquals(stripFit(width, 16), stripFit(width, 16, most = null))
                }
                val wide = (600 * d).toInt()
                val seats = stripFit(wide, 16, most = null)
                assertEquals(2, seats.lines)
                assertEquals(wide, seats.start(7) + seats.side)
            }
        }

    @Test fun a_wide_card_has_one_line_when_all_fit_at_full_size() =
        densities.forEach { d ->
            with(Density(d)) {
                val most = AppIconSize.Strip.roundToPx()
                val width = most * 12 + SeatGap.roundToPx() * 11
                val twelve = stripFit(width, 12)
                val sixteen = stripFit(width, 16)
                assertEquals(1, twelve.lines)
                assertEquals(width, twelve.start(11) + twelve.side)
                assertEquals(2, sixteen.lines)
                assertEquals(0, sixteen.start(8))
                assertEquals(most, sixteen.side)
            }
        }
}
