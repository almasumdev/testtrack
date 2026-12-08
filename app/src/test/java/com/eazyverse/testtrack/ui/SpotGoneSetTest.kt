package com.eazyverse.testtrack.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Each how-to tile is closed on its own: closing one chapter leaves every other chapter open. */
class SpotGoneSetTest {
    private class FakeStore(
        val saved: MutableSet<String> = mutableSetOf(),
    ) : SpotStore {
        override fun isGone(id: String) = id in saved

        override fun markGone(id: String) {
            saved += id
        }
    }

    private val ids = Chapter.entries.map { it.id }

    private fun fresh(store: FakeStore = FakeStore()) = SpotGoneSet(store, ids, HashMap())

    @Test
    fun `chapter ids are all different`() {
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(13, ids.size)
    }

    @Test
    fun `nothing is closed at first`() {
        val set = fresh()
        assertTrue(ids.none(set::isGone))
    }

    @Test
    fun `closing add app leaves the other twelve open`() {
        val set = fresh()
        set.close(Chapter.ADD_APP.id)
        assertTrue(set.isGone(Chapter.ADD_APP.id))
        val others = Chapter.entries.filter { it != Chapter.ADD_APP }
        assertEquals(12, others.size)
        others.forEach { assertFalse("${it.id} must stay open", set.isGone(it.id)) }
    }

    @Test
    fun `closing two keeps the rest open`() {
        val set = fresh()
        set.close(Chapter.SEAT.id)
        set.close(Chapter.TO_CHECK.id)
        val closed = setOf(Chapter.SEAT, Chapter.TO_CHECK)
        Chapter.entries.forEach { assertEquals(it in closed, set.isGone(it.id)) }
    }

    @Test
    fun `only the closed id is written to storage`() {
        val store = FakeStore()
        fresh(store).close(Chapter.REVIEW.id)
        assertEquals(setOf(Chapter.REVIEW.id), store.saved)
    }

    @Test
    fun `a new start restores exactly what was closed`() {
        val store = FakeStore()
        val first = fresh(store)
        first.close(Chapter.DISPUTES.id)
        first.close(Chapter.CREW_ENDS.id)
        val second = fresh(store)
        Chapter.entries.forEach {
            assertEquals(it == Chapter.DISPUTES || it == Chapter.CREW_ENDS, second.isGone(it.id))
        }
    }

    @Test
    fun `closing twice changes nothing else`() {
        val set = fresh()
        set.close(Chapter.ADD_APP.id)
        set.close(Chapter.ADD_APP.id)
        assertEquals(1, ids.count(set::isGone))
    }
}
