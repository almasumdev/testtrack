package com.eazyverse.testtrack.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SetupCheckTest {
    @Test fun aThreeHourSetupIsLookedAtOnTheWayAndAroundItsEnd() {
        assertEquals(listOf(10L, 25L, 60L, 120L, 170L, 190L), SetupCheck.looks(180))
    }

    @Test fun aHoldToTheMorningHasOneMoreAndAShortOneFewer() {
        assertEquals(listOf(10L, 25L, 60L, 120L, 240L, 710L, 730L), SetupCheck.looks(720))
        assertEquals(listOf(30L), SetupCheck.looks(20).drop(1))
    }
}
