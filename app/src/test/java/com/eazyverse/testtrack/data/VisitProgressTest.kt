package com.eazyverse.testtrack.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Tonight's per-app progress: which entries are kept, and how an app's night is keyed. */
class VisitProgressTest {
    private fun entry(
        key: String,
        date: String,
    ) = VisitProgress.Entry(key = key, date = date, firstSince = 1L)

    @Test
    fun `a crew night is keyed by seat and day`() {
        assertEquals("c:seat1:3", VisitProgress.keyOf("seat1", 3, ""))
    }

    @Test
    fun `a private test is keyed by its ask`() {
        assertEquals("p:ask9", VisitProgress.keyOf("seat1", 3, "ask9"))
    }

    @Test
    fun `two nights of one seat do not share a key`() {
        assertTrue(VisitProgress.keyOf("s", 1, "") != VisitProgress.keyOf("s", 2, ""))
    }

    @Test
    fun `only entries of today are kept`() {
        val today = LocalDate.of(2026, 12, 4)
        val all = listOf(entry("a", "2026-12-04"), entry("b", "2026-12-03"), entry("c", "2026-12-05"))
        assertEquals(listOf("a"), VisitProgress.pruned(all, today).map { it.key })
    }

    @Test
    fun `nothing is left once the date has changed`() {
        val all = listOf(entry("a", "2026-12-04"))
        assertTrue(VisitProgress.pruned(all, LocalDate.of(2026, 12, 5)).isEmpty())
    }

    @Test
    fun `an empty list stays empty`() {
        assertTrue(VisitProgress.pruned(emptyList(), LocalDate.of(2026, 12, 4)).isEmpty())
    }
}
