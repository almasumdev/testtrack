package com.eazyverse.testtrack.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Each how-to tile is closed on its own: closing one place leaves every other place open, even one on the same chapter. */
class SpotGoneSetTest {
    private class FakeStore(
        val saved: MutableSet<String> = mutableSetOf(),
    ) : SpotStore {
        override fun isGone(id: String) = id in saved

        override fun markGone(id: String) {
            saved += id
        }
    }

    private val ids = HowToPlace.entries.map { it.id }

    private fun fresh(store: FakeStore = FakeStore()) = SpotGoneSet(store, ids, HashMap())

    @Test
    fun `place ids are all different`() {
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(17, ids.size)
    }

    @Test
    fun `closing one place leaves a place on the same chapter open`() {
        HowToPlace.entries.forEach { closed ->
            val set = fresh()
            set.close(closed.id)
            HowToPlace.entries.forEach { other ->
                assertEquals("${other.id} after closing ${closed.id}", other == closed, set.isGone(other.id))
            }
        }
        val sharing = HowToPlace.entries.groupBy { it.chapter }.filterValues { it.size > 1 }
        assertTrue(sharing.isNotEmpty())
    }

    @Test
    fun `old chapter keyed closes do not close any place`() {
        val set = fresh(FakeStore(Chapter.entries.map { it.id }.toMutableSet()))
        HowToPlace.entries.forEach { assertFalse("${it.id} must start open", set.isGone(it.id)) }
    }

    @Test
    fun `nothing is closed at first`() {
        val set = fresh()
        assertTrue(ids.none(set::isGone))
    }

    @Test
    fun `closing the add app screen leaves the others open`() {
        val set = fresh()
        set.close(HowToPlace.ADD_APP_SCREEN.id)
        assertTrue(set.isGone(HowToPlace.ADD_APP_SCREEN.id))
        val others = HowToPlace.entries.filter { it != HowToPlace.ADD_APP_SCREEN }
        assertEquals(16, others.size)
        others.forEach { assertFalse("${it.id} must stay open", set.isGone(it.id)) }
    }

    @Test
    fun `closing two keeps the rest open`() {
        val set = fresh()
        set.close(HowToPlace.CREW_OPEN.id)
        set.close(HowToPlace.TO_CHECK_LIST.id)
        val closed = setOf(HowToPlace.CREW_OPEN, HowToPlace.TO_CHECK_LIST)
        HowToPlace.entries.forEach { assertEquals(it in closed, set.isGone(it.id)) }
    }

    @Test
    fun `only the closed id is written to storage`() {
        val store = FakeStore()
        fresh(store).close(HowToPlace.REVIEW_SCREEN.id)
        assertEquals(setOf(HowToPlace.REVIEW_SCREEN.id), store.saved)
    }

    @Test
    fun `a new start restores exactly what was closed`() {
        val store = FakeStore()
        val first = fresh(store)
        first.close(HowToPlace.INVITES_SCREEN.id)
        first.close(HowToPlace.RECORD_LIST.id)
        val second = fresh(store)
        HowToPlace.entries.forEach {
            assertEquals(it == HowToPlace.INVITES_SCREEN || it == HowToPlace.RECORD_LIST, second.isGone(it.id))
        }
    }

    @Test
    fun `persist saves at once while the screen still shows the tile`() {
        val store = FakeStore()
        val set = fresh(store)
        set.persist(HowToPlace.LOBBY_EMPTY.id)
        assertEquals(setOf(HowToPlace.LOBBY_EMPTY.id), store.saved)
        assertFalse("the collapse still needs the tile", set.isGone(HowToPlace.LOBBY_EMPTY.id))
    }

    @Test
    fun `a tile persisted but never finished stays closed on the next start`() {
        val store = FakeStore()
        fresh(store).persist(HowToPlace.FEED_EMPTY.id)
        val next = fresh(store)
        assertTrue(next.isGone(HowToPlace.FEED_EMPTY.id))
        assertEquals(1, ids.count(next::isGone))
    }

    @Test
    fun `closing after persist ends in gone and writes once more without harm`() {
        val store = FakeStore()
        val set = fresh(store)
        set.persist(HowToPlace.RUN_EMPTY.id)
        set.close(HowToPlace.RUN_EMPTY.id)
        assertTrue(set.isGone(HowToPlace.RUN_EMPTY.id))
        assertEquals(setOf(HowToPlace.RUN_EMPTY.id), store.saved)
    }

    @Test
    fun `closing twice changes nothing else`() {
        val set = fresh()
        set.close(HowToPlace.MY_APPS_EMPTY.id)
        set.close(HowToPlace.MY_APPS_EMPTY.id)
        assertEquals(1, ids.count(set::isGone))
    }
}
