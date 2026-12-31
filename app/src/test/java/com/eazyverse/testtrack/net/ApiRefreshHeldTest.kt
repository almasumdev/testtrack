package com.eazyverse.testtrack.net

import org.junit.Assert.assertEquals
import org.junit.Test

/** While a change of Google account runs, a refused request must not sign the phone out. */
class ApiRefreshHeldTest {
    @Test
    fun `a held refresh reads as unreachable, never as signed out`() {
        ApiRefresh.hold()
        try {
            assertEquals(ApiRefresh.Swap.Transient, ApiRefresh.quietly(null))
        } finally {
            ApiRefresh.release()
        }
        // With no session at all, the same question is answered as usual once released.
        assertEquals(ApiRefresh.Swap.Dead, ApiRefresh.quietly(null))
    }
}
