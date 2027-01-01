package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A floating control whose button stays put while a part of it comes and goes. */
class DockGrowTest {
    private val screen = DockScreen(width = 1080f, height = 2400f, top = 80f, bottom = 120f, margin = 36f)

    /** The feedback control at 3 pixels to the dp: 48 by 110 upright, 184 with the last picture on top. */
    private fun upright(
        along: Float,
        part: Int,
        height: Int = 330 + part,
    ): DockBox {
        val spot = DockSpot(DockEdge.RIGHT, along)
        val end = dockEnd(spot, 144, height, part, screen, rightToLeft = false)
        return dockGrown(spot, 144, height, end, screen, rightToLeft = false)
    }

    @Test
    fun the_first_place_is_the_bottom_corner() {
        val box = upright(1f, 0)
        assertEquals(2400f - 120f - 36f, box.bottom, 0f)
        assertEquals(1080f - 36f, box.right, 0f)
    }

    @Test
    fun upright_the_camera_stays_when_the_picture_comes() {
        for (along in listOf(0.2f, 0.5f, 1f)) assertEquals(upright(along, 0).bottom, upright(along, 222).bottom, 0f)
    }

    @Test
    fun at_the_very_top_it_is_pushed_down_only_as_far_as_it_needs() {
        assertEquals(80f + 36f, upright(0f, 222).y, 0f)
    }

    @Test
    fun flat_the_camera_stays_when_the_picture_and_another_name_come() {
        val spot = DockSpot(DockEdge.BOTTOM, 0.6f)
        val end = dockEnd(spot, 600, 144, 0, screen, rightToLeft = false)
        val before = dockGrown(spot, 600, 144, end, screen, rightToLeft = false)
        val after = dockGrown(spot, 520 + 222, 144, end, screen, rightToLeft = false)
        assertEquals(before.right, after.right, 0f)
        val left = dockEnd(spot, 600, 144, 0, screen, rightToLeft = true)
        assertEquals(left, dockGrown(spot, 300, 144, left, screen, rightToLeft = true).x, 0f)
    }

    @Test
    fun the_open_card_and_the_small_one_lie_inside_each_other_on_screen() {
        for (edge in DockEdge.entries) {
            for (along in listOf(0f, 0.3f, 0.5f, 0.9f, 1f)) {
                for (part in listOf(0, 126, 222)) {
                    val spot = DockSpot(edge, along)
                    val w = if (edge.upright) 144 else 750 + part
                    val h = if (edge.upright) 330 + part else 144
                    val end = dockEnd(spot, w, h, part, screen, rightToLeft = false)
                    val closed = dockGrown(spot, w, h, end, screen, rightToLeft = false)
                    val open = dockOpened(spot, closed, 696, 600, screen)
                    val round = closed.with(open)
                    assertEquals(maxOf(closed.width, open.width), round.width)
                    assertEquals(maxOf(closed.height, open.height), round.height)
                    assertTrue(round.x >= 36f && round.right <= 1044f)
                    assertTrue(round.y >= 116f && round.bottom <= 2244f)
                }
            }
        }
    }

    @Test
    fun it_is_put_back_where_it_was_dropped() {
        for (part in listOf(0, 222)) {
            val dropped = DockBox(900f, 1000f, 144, 330 + part)
            val spot = DockSpot(DockEdge.RIGHT, 0f)
            val along = dockAlong(spot, dropped, part, screen, rightToLeft = false)
            assertEquals(dropped.bottom, upright(along, part).bottom, 1f)
        }
    }
}
