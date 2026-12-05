package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.Tokens
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KeptStampTest {
    @Before fun reset() = ApiSession.clear()

    @After fun cleanUp() = ApiSession.clear()

    @Test fun aStampHoldsWhileTheSessionIsUntouched() {
        ApiSession.remember(Tokens("a", "r", 900))
        assertTrue(KeptStamp.take().holds())
    }

    @Test fun aSignOutDuringTheReadMakesItStale() {
        ApiSession.remember(Tokens("a", "r", 900))
        val stamp = KeptStamp.take()
        ApiSession.clear()
        assertFalse(stamp.holds())
    }

    @Test fun anotherAccountSigningInDuringTheReadMakesItStale() {
        ApiSession.remember(Tokens("a", "r", 900))
        val stamp = KeptStamp.take()
        ApiSession.clear()
        ApiSession.remember(Tokens("b", "r2", 900))
        assertFalse(stamp.holds())
    }

    @Test fun aSignInDuringASignedOutReadMakesItStale() {
        val stamp = KeptStamp.take()
        ApiSession.remember(Tokens("b", "r2", 900))
        assertFalse(stamp.holds())
    }
}
