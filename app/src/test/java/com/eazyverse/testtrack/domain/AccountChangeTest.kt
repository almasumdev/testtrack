package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

/** What a refused sign-in of a changed account offers, what a failed change means, and old addresses. */
class AccountChangeTest {
    private val now = instantOf("2027-01-01T12:00:00Z")!!.toEpochMilli()

    @Test
    fun `within the days it can be changed back`() {
        val facts = movedFacts(mapOf("email" to "ta***@x.com", "undo_until" to "2027-01-15T12:00:00+00:00"), now)
        assertTrue(facts.canChangeBack)
        assertEquals("ta***@x.com", facts.movedTo)
        assertEquals(instantOf("2027-01-15T12:00:00Z")!!.toEpochMilli(), facts.undoUntil)
    }

    @Test
    fun `after them it cannot, and the date stays`() {
        val facts = movedFacts(mapOf("undo_until" to "2026-12-31T12:00:00Z"), now)
        assertFalse(facts.canChangeBack)
        assertEquals(instantOf("2026-12-31T12:00:00Z")!!.toEpochMilli(), facts.undoUntil)
    }

    @Test
    fun `no time named is nothing to change back`() {
        val facts = movedFacts(mapOf("email" to "ta***@x.com"), now)
        assertFalse(facts.canChangeBack)
        assertNull(facts.undoUntil)
    }

    @Test
    fun `the days are counted by the server's clock on a phone set wrong`() {
        val details = mapOf("undo_until" to "2027-01-01T13:00:00Z")
        // The phone is two hours slow: for the server it is over.
        assertFalse(movedFacts(details, now, ahead = Duration.ofHours(2)).canChangeBack)
        assertNull(accountChangedAt("2027-01-01T13:00:00Z", now, ahead = Duration.ofHours(2)))
        // Two hours fast, and past it by its own clock: it still runs.
        val fast = movedFacts(mapOf("undo_until" to "2027-01-01T11:00:00Z"), now, ahead = Duration.ofHours(-2))
        assertTrue(fast.canChangeBack)
        assertEquals(now + 60 * 60_000, fast.undoUntil)
    }

    @Test
    fun `only our server's own word says a change did not happen`() {
        assertTrue(answerLost(503, "unknown"))
        assertTrue(answerLost(500, "server_error"))
        assertTrue(answerLost(403, "unknown"))
        assertTrue(answerLost(408, "unknown"))
        assertFalse(answerLost(404, "unknown"))
        assertFalse(answerLost(401, "unknown"))
        assertFalse(answerLost(403, "wrong_account"))
        assertFalse(answerLost(429, "rate_limited"))
    }

    @Test
    fun `each refusal has its place`() {
        assertEquals(ChangeRefusal.TOO_SOON, changeRefusal(409, "account_change_wait"))
        assertEquals(ChangeRefusal.NOT_POSSIBLE, changeRefusal(403, "account_fixed"))
        assertEquals(ChangeRefusal.NOT_POSSIBLE, changeRefusal(404, "account_change_off"))
        assertEquals(ChangeRefusal.NOT_POSSIBLE, changeRefusal(404, "unknown"))
        assertEquals(ChangeRefusal.IN_USE, changeRefusal(409, "account_in_use"))
        assertEquals(ChangeRefusal.TOOK_TOO_LONG, changeRefusal(403, "fresh_sign_in_needed"))
        assertEquals(ChangeRefusal.UNDO_OVER, changeRefusal(409, "undo_over"))
        assertEquals(ChangeRefusal.WRONG_ACCOUNT, changeRefusal(403, "wrong_account"))
        assertEquals(ChangeRefusal.TOOK_TOO_LONG, changeRefusal(401, "unauthenticated"))
        assertEquals(ChangeRefusal.LIMITED, changeRefusal(429, "rate_limited", "limit.account_change"))
        assertEquals(ChangeRefusal.OTHER, changeRefusal(429, "rate_limited", "limit.changes"))
    }

    @Test
    fun `an old address follows every later change, and an undo makes no loop`() {
        val once = renamedAccounts(emptyMap(), "a@x.com", "b@x.com")
        val twice = renamedAccounts(once, "b@x.com", "c@x.com")
        assertEquals(mapOf("a@x.com" to "c@x.com", "b@x.com" to "c@x.com"), twice)
        assertEquals(mapOf("b@x.com" to "a@x.com"), renamedAccounts(once, "b@x.com", "a@x.com"))
    }

    @Test
    fun `the day of a change is two weeks before it can no longer be changed back`() {
        assertEquals(instantOf("2026-12-20T09:00:00Z")!!.toEpochMilli(), accountChangedAt("2027-01-03T09:00:00+00:00", now))
        // Said outright, it is not counted.
        assertEquals(now - 60_000, accountChangedAt("2027-01-03T09:00:00Z", now, "2027-01-01T11:59:00Z"))
        assertNull(accountChangedAt("2027-01-01T11:59:59Z", now))
        assertNull(accountChangedAt(null, now))
    }
}
