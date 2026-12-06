package com.eazyverse.testtrack.net

import org.junit.Assert.assertEquals
import org.junit.Test

class ApiRefreshOutcomeTest {
    @Test
    fun aRefusedRefreshTokenIsDead() {
        assertEquals(ApiRefresh.Swap.Dead, ApiRefresh.outcomeOf(401))
        assertEquals(ApiRefresh.Swap.Dead, ApiRefresh.outcomeOf(401, "unknown"))
    }

    @Test
    fun aRefusalInOurOwnWordsIsDead() {
        for (status in listOf(403, 422)) {
            assertEquals("status $status", ApiRefresh.Swap.Dead, ApiRefresh.outcomeOf(status, "account_deleted"))
        }
    }

    @Test
    fun aPageThatIsNotOursNeverDeletesTokens() {
        for (status in listOf(400, 403, 404, 410, 422)) {
            assertEquals("status $status", ApiRefresh.Swap.Transient, ApiRefresh.outcomeOf(status))
            assertEquals("status $status", ApiRefresh.Swap.Transient, ApiRefresh.outcomeOf(status, "unknown"))
        }
    }

    @Test
    fun aBusyOrBrokenServerIsNotADeadPair() {
        for (status in listOf(408, 429, 500, 502, 503, 504)) {
            assertEquals("status $status", ApiRefresh.Swap.Transient, ApiRefresh.outcomeOf(status, "rate_limited"))
        }
    }
}
