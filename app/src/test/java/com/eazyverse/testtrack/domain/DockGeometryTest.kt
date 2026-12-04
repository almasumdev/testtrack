package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the testing control sticks when it is let go, and where it sits for each edge. */
class DockGeometryTest {
    private val screen = DockScreen(width = 1080f, height = 2400f, top = 80f, bottom = 120f, margin = 20f)

    @Test
    fun a_drop_sticks_to_the_nearest_edge() {
        assertEquals(DockEdge.RIGHT, stickTo(1000f, 1200f, screen).edge)
        assertEquals(DockEdge.LEFT, stickTo(60f, 1200f, screen).edge)
        assertEquals(DockEdge.TOP, stickTo(540f, 150f, screen).edge)
        assertEquals(DockEdge.BOTTOM, stickTo(540f, 2230f, screen).edge)
    }

    @Test
    fun the_sides_stand_and_the_top_and_bottom_lie_flat() {
        assertTrue(DockEdge.LEFT.upright)
        assertTrue(DockEdge.RIGHT.upright)
        assertFalse(DockEdge.TOP.upright)
        assertFalse(DockEdge.BOTTOM.upright)
    }

    @Test
    fun where_along_the_edge_is_kept_and_clamped() {
        assertEquals(0.5f, stickTo(1050f, 1180f, screen).along, 0.01f)
        // Dropped past a corner: the nearest edge wins and the spot along it is held on screen.
        assertEquals(DockSpot(DockEdge.RIGHT, 0f), stickTo(1200f, 50f, screen))
        assertEquals(DockSpot(DockEdge.BOTTOM, 0f), stickTo(-50f, 2390f, screen))
    }

    @Test
    fun the_corner_keeps_the_control_on_its_edge_and_on_screen() {
        val (rx, _) = dockCorner(DockSpot(DockEdge.RIGHT, 0.5f), 120f, 300f, screen)
        assertEquals(1080f - 20f - 120f, rx, 0.01f)
        val (_, ty) = dockCorner(DockSpot(DockEdge.TOP, 0.5f), 600f, 100f, screen)
        assertEquals(80f + 20f, ty, 0.01f)
        val (_, by) = dockCorner(DockSpot(DockEdge.BOTTOM, 1f), 600f, 100f, screen)
        assertEquals(2400f - 120f - 20f - 100f, by, 0.01f)
        val (bx, _) = dockCorner(DockSpot(DockEdge.BOTTOM, 1f), 600f, 100f, screen)
        assertEquals(1080f - 20f - 600f, bx, 0.01f)
    }

    @Test
    fun shadow_room_grows_the_window_without_moving_the_control() {
        val room = 40f
        for (edge in DockEdge.values()) {
            val spot = DockSpot(edge, 0.3f)
            val (x, y) = dockCorner(spot, 300f, 200f, screen)
            val (rx, ry) = dockCorner(spot, 300f + 2 * room, 200f + 2 * room, screen, room)
            assertEquals(x, rx + room, 0.01f)
            assertEquals(y, ry + room, 0.01f)
        }
    }

    /** Landscape: 2400 wide, 1080 tall, status bar on top. */
    private fun landscape(
        left: Float = 0f,
        right: Float = 0f,
    ) = DockScreen(width = 2400f, height = 1080f, top = 60f, bottom = 0f, margin = 20f, left = left, right = right)

    @Test
    fun a_nav_bar_on_the_right_keeps_the_control_off_it() {
        val screen = landscape(right = 140f)
        val (x, _) = dockCorner(DockSpot(DockEdge.RIGHT, 0.5f), 200f, 300f, screen)
        assertEquals(2400f - 140f - 20f - 200f, x, 0.01f)
        val (fx, _) = dockCorner(DockSpot(DockEdge.TOP, 1f), 600f, 100f, screen)
        assertEquals(2400f - 140f - 20f - 600f, fx, 0.01f)
        // A drop on the bar's own pixels is nearer to the usable edge than to the screen's.
        assertEquals(DockEdge.RIGHT, stickTo(2380f, 540f, screen).edge)
        assertEquals(0.92f, stickTo(2400f, 1000f, screen).along, 0.01f)
    }

    @Test
    fun a_nav_bar_on_the_left_keeps_the_control_off_it() {
        val screen = landscape(left = 140f)
        val (x, _) = dockCorner(DockSpot(DockEdge.LEFT, 0.5f), 200f, 300f, screen)
        assertEquals(140f + 20f, x, 0.01f)
        val (fx, _) = dockCorner(DockSpot(DockEdge.BOTTOM, 0f), 600f, 100f, screen)
        assertEquals(140f + 20f, fx, 0.01f)
        assertEquals(DockEdge.LEFT, stickTo(150f, 540f, screen).edge)
    }

    @Test
    fun a_cutout_on_either_side_moves_the_along_range_with_it() {
        val width = 2400f
        for ((l, r) in listOf(110f to 0f, 0f to 110f)) {
            val screen = landscape(left = l, right = r)
            val first = dockCorner(DockSpot(DockEdge.TOP, 0f), 300f, 100f, screen).first
            val last = dockCorner(DockSpot(DockEdge.TOP, 1f), 300f, 100f, screen).first
            assertEquals(l + 20f, first, 0.01f)
            assertEquals(width - r - 20f - 300f, last, 0.01f)
            // Dropped in the middle of the usable width: halfway along.
            assertEquals(0.5f, stickTo(l + (width - l - r) / 2f, 70f, screen).along, 0.01f)
        }
    }

    @Test
    fun a_landscape_edge_round_trips_through_stick_and_corner() {
        val screen = landscape(left = 90f, right = 140f)
        val spot = stickTo(2000f, 600f, screen)
        assertEquals(DockEdge.RIGHT, spot.edge)
        val (x, y) = dockCorner(spot, 200f, 300f, screen)
        val back = stickTo(x + 100f, y + 150f, screen)
        assertEquals(spot.edge, back.edge)
        assertEquals(2400f - 140f - 20f - 200f, x, 0.01f)
    }
}
