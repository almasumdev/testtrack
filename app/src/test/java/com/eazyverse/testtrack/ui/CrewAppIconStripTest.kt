package com.eazyverse.testtrack.ui

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Widths are the strip's own: the phone less 16dp of page and 16dp of card on each side. */
class CrewAppIconStripTest {
    private val densities = listOf(1.5f, 2f, 2.625f, 3f, 3.5f)

    private fun Density.width(phone: Int) = ((phone - 64) * density).toInt()

    private fun StripFit.end(count: Int) = start(count - 1) + side

    @Test fun a_small_crew_stands_at_the_start_at_the_full_size() =
        densities.forEach { d ->
            with(Density(d)) {
                (1..9).forEach { count ->
                    val fit = stripFit(width(411), count)
                    assertEquals(AppIconSize.Line.roundToPx(), fit.side)
                    (1 until count).forEach { assertEquals(fit.side + fit.gap, fit.start(it) - fit.start(it - 1)) }
                    assertTrue(fit.end(count) < width(411))
                }
            }
        }

    @Test fun a_big_crew_ends_exactly_at_the_edge_with_even_gaps() =
        densities.forEach { d ->
            with(Density(d)) {
                listOf(320, 360, 411).forEach { phone ->
                    (11..16).forEach { count ->
                        val fit = stripFit(width(phone), count)
                        assertEquals("$count at $phone, $d", width(phone), fit.end(count))
                        val gaps = (1 until count).map { fit.start(it) - fit.start(it - 1) - fit.side }
                        assertTrue("$gaps", gaps.all { it == fit.gap || it == fit.gap + 1 })
                    }
                }
            }
        }

    @Test fun one_more_app_never_makes_the_icons_bigger_and_never_clips() =
        densities.forEach { d ->
            with(Density(d)) {
                listOf(320, 360, 411, 600).forEach { phone ->
                    val fits = (1..20).map { stripFit(width(phone), it) }
                    fits.zipWithNext { few, more -> assertTrue(more.side <= few.side) }
                    fits.forEachIndexed { i, fit -> assertTrue(fit.side > 0 && fit.end(i + 1) <= width(phone)) }
                }
            }
        }

    @Test fun right_to_left_is_the_same_strip_from_the_other_edge() =
        with(Density(2.625f)) {
            listOf(3, 16).forEach { count ->
                val width = width(411)
                val fit = stripFit(width, count)
                val sizes = IntArray(count) { fit.side }
                val left = IntArray(count)
                val right = IntArray(count)
                with(fit) {
                    arrange(width, sizes, LayoutDirection.Ltr, left)
                    arrange(width, sizes, LayoutDirection.Rtl, right)
                }
                assertEquals(left.map { width - it - fit.side }, right.toList())
            }
        }
}
