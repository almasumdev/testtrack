package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.EnglishWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 23 December 2026: the Check page goes through every waiting review, of all apps, then closes. */
class CheckQueueTest {
    private val words = EnglishWords()

    private fun row(id: String) = CheckRow(id, "com.example.${id.first()}", "App ${id.first()}")

    private fun rows(vararg ids: String) = ids.map(::row)

    private val none = emptySet<String>()

    /** A page opened on [id], having seen [list]. */
    private fun opened(
        id: String,
        list: List<CheckRow>,
    ) = CheckWalk(id).follow(list, none, answered = true)

    /** Answers every review from [id] on, and the order they were on the page in, with the pager each showed. */
    private fun run(
        id: String,
        list: List<CheckRow>,
    ): Pair<List<String>, List<String?>> {
        var left = list
        val decided = mutableSetOf<String>()
        var walk = opened(id, left)
        val shown = mutableListOf<String>()
        val pagers = mutableListOf<String?>()
        while (!walk.finished) {
            shown += walk.current
            pagers += walk.pager(left)
            decided += walk.current
            left = left.filterNot { it.id == walk.current }
            walk = walk.follow(left, decided, answered = false)
        }
        return shown to pagers
    }

    @Test
    fun `the same app first, then the others in the list's order`() {
        val (shown, pagers) = run("a1", rows("a1", "b1", "a2", "c1", "b2"))
        assertEquals(listOf("a1", "a2", "b1", "b2", "c1"), shown)
        assertEquals(listOf("1 of 5", "2 of 5", "3 of 5", "4 of 5", "5 of 5"), pagers)
    }

    @Test
    fun `opened in the middle, it wraps round to the ones above`() {
        val (shown, pagers) = run("b1", rows("a1", "b1", "a2", "c1", "b2"))
        // Under the opened one first (a2), then round to the top (a1).
        assertEquals(listOf("b1", "b2", "a2", "a1", "c1"), shown)
        assertEquals(listOf("1 of 5", "2 of 5", "3 of 5", "4 of 5", "5 of 5"), pagers)
    }

    @Test
    fun `opened on the last row, the ones above still follow`() {
        assertEquals(listOf("c1", "a1", "a2", "b1"), run("c1", rows("a1", "b1", "a2", "c1")).first)
    }

    @Test
    fun `the only review has no pager and closes once decided`() {
        val walk = opened("a1", rows("a1"))
        assertNull(walk.pager(rows("a1")))
        val after = walk.follow(emptyList(), setOf("a1"), answered = false)
        assertTrue(after.finished)
        assertEquals("a1", after.current)
        // Nothing moves it again, whatever arrives while the page leaves.
        assertEquals(after, after.follow(rows("b1"), setOf("a1"), answered = true))
    }

    @Test
    fun `one arriving adds to the total and is visited too`() {
        val walk = opened("a1", rows("a1", "b1")).follow(rows("b1"), setOf("a1"), answered = false)
        assertEquals("b1" to "2 of 2", walk.current to walk.pager(rows("b1")))
        // Newest sit at the top of the list.
        val more = walk.follow(rows("c1", "b1"), setOf("a1"), answered = true)
        assertEquals("b1" to "2 of 3", more.current to more.pager(rows("c1", "b1")))
        val last = more.follow(rows("c1"), setOf("a1", "b1"), answered = true)
        assertEquals("c1" to "3 of 3", last.current to last.pager(rows("c1")))
    }

    @Test
    fun `one vanishing elsewhere in the list only lowers the total`() {
        val walk = opened("a1", rows("a1", "b1", "c1")).follow(rows("a1", "c1"), none, answered = true)
        assertEquals("a1" to "1 of 2", walk.current to walk.pager(rows("a1", "c1")))
    }

    @Test
    fun `the one on the page answered on another phone gives way to the next`() {
        var walk = opened("a1", rows("a1", "b1", "a2", "c1"))
        walk = walk.follow(rows("b1", "a2", "c1"), setOf("a1"), answered = true)
        assertEquals("a2" to "2 of 4", walk.current to walk.pager(rows("b1", "a2", "c1")))
        // Gone, and not by this page: nothing more done, one fewer in all.
        walk = walk.follow(rows("b1", "c1"), setOf("a1"), answered = true)
        assertEquals("b1" to "2 of 3", walk.current to walk.pager(rows("b1", "c1")))
    }

    @Test
    fun `the last one answered on another phone closes`() {
        assertTrue(opened("a1", rows("a1")).follow(emptyList(), none, answered = true).finished)
    }

    @Test
    fun `an empty list the server has not spoken for moves nothing`() {
        val walk = opened("a1", rows("a1", "b1"))
        assertEquals(walk, walk.follow(emptyList(), none, answered = false))
    }

    @Test
    fun `a page never on the list stays where it is`() {
        val walk = CheckWalk("request-1")
        assertEquals(walk, walk.follow(rows("a1"), setOf("request-1"), answered = true))
        assertNull(walk.follow(rows("a1"), none, answered = true).pager(rows("a1")))
    }

    @Test
    fun `an app is told by its name where the server sends no package`() {
        val list = listOf(CheckRow("1", appName = "Steps"), CheckRow("2", appName = "Notes"), CheckRow("3", appName = "Steps"))
        assertEquals("3", nextCheck(list[0], list, setOf("2", "3"))?.id)
    }
}
