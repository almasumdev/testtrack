package com.eazyverse.testtrack.viewmodel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone's lock lets only the page that asked for it go on. */
class LockAskTest {
    @Test
    fun `passed goes on once`() {
        val lock = LockAsk()
        assertTrue(lock.begin())
        assertTrue(lock.answered(passed = true))
        assertFalse(lock.answered(passed = true))
    }

    @Test
    fun `put away does not go on, and it can be asked again`() {
        val lock = LockAsk()
        lock.begin()
        assertFalse(lock.answered(passed = false))
        assertTrue(lock.begin())
    }

    @Test
    fun `a second tap does not ask twice`() {
        val lock = LockAsk()
        lock.begin()
        assertFalse(lock.begin())
    }

    /** The process ended behind the lock screen, and its answer reaches a new page. */
    @Test
    fun `an answer nobody here asked for is not a yes`() = assertFalse(LockAsk().answered(passed = true))
}
