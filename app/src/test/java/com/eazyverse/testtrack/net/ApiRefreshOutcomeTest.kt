package com.eazyverse.testtrack.net

import org.junit.Assert.assertEquals
import org.junit.Test

class ApiRefreshOutcomeTest {
    @Test
    fun aRefusedPairIsDead() {
        for (status in listOf(400, 401, 403, 404, 410, 422)) {
            assertEquals("status $status", ApiRefresh.Swap.Dead, ApiRefresh.outcomeOf(status))
        }
    }

    @Test
    fun aBusyOrBrokenServerIsNotADeadPair() {
        for (status in listOf(408, 429, 500, 502, 503, 504)) {
            assertEquals("status $status", ApiRefresh.Swap.Transient, ApiRefresh.outcomeOf(status))
        }
    }
}
