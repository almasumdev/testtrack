package com.eazyverse.testtrack.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SetupCheckTest {
    @Test fun aThreeHourSetupIsLookedAtOnTheWayAndAroundItsEnd() {
        assertEquals(
            mapOf("10" to 10L, "25" to 25L, "60" to 60L, "120" to 120L, "before" to 170L, "after" to 190L),
            SetupCheck.looks(180),
        )
    }

    @Test fun aHoldToTheMorningHasOneMoreAndAShortOneFewer() {
        assertEquals(listOf(10L, 25L, 60L, 120L, 240L, 710L, 730L), SetupCheck.looks(720).values.toList())
        assertEquals(mapOf("before" to 10L, "after" to 30L), SetupCheck.looks(20))
        assertEquals("nothing is looked at before now", mapOf("after" to 15L), SetupCheck.looks(5))
    }
}
