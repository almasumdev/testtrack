package com.eazyverse.testtrack.net

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Base64

class ApiSessionTest {
    @Test fun headerCacheIsScopedToAccount() {
        ApiSession.remember(Tokens("access", "refresh", 900))
        val snapshot = HeaderSnapshot("alice", 4, 120, 200, 240)
        assertTrue(ApiSession.rememberHeader(snapshot, ApiSession.generation))
        assertEquals(snapshot, ApiSession.cachedHeader("alice"))
        assertEquals(null, ApiSession.cachedHeader("bob"))
        assertEquals(null, ApiSession.cachedHeader(null))
    }

    @Test fun signOutErasesCachedHeaderAndRejectsLateProfile() {
        ApiSession.remember(Tokens("access", "refresh", 900))
        val snapshot = HeaderSnapshot("alice", 4, 120, 200, 240)
        val generation = ApiSession.generation
        ApiSession.rememberHeader(snapshot, generation)
        ApiSession.clear()
        ApiSession.remember(Tokens("new", "new", 900))
        assertFalse(ApiSession.rememberHeader(snapshot, generation))
        assertEquals(null, ApiSession.cachedHeader("alice"))
    }

    @Test fun accountIdIsReadFromTheTokenAndGoesOnlyAtSignOut() {
        val claims = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"sub":"user-1","typ":"access"}""".toByteArray())
        ApiSession.remember(Tokens("header.$claims.signature", "refresh", 900))
        assertEquals("user-1", ApiSession.userId)
        ApiSession.dropTokens(ApiSession.generation)
        assertEquals("user-1", ApiSession.userId)
        ApiSession.clear()
        assertEquals(null, ApiSession.userId)
    }

    @Before fun reset() = ApiSession.clear()

    @After fun cleanUp() = ApiSession.clear()

    @Test fun readyStateAndCredentialsChangeTogether() {
        assertFalse(ApiSession.signedInState.value)
        ApiSession.remember(Tokens("access", "refresh", 900))
        assertTrue(ApiSession.signedInState.value)
        assertTrue(ApiSession.signedIn)
        ApiSession.clear()
        assertFalse(ApiSession.signedInState.value)
        assertEquals(null, ApiSession.access)
        assertEquals(null, ApiSession.refresh)
    }

    @Test fun lateResponseCannotUndoSignOut() {
        val generation = ApiSession.generation
        ApiSession.clear()
        assertFalse(ApiSession.remember(Tokens("stale", "stale", 900), generation))
        assertFalse(ApiSession.signedInState.value)
    }

    @Test fun oldAccountResponseCannotReplaceNewSession() {
        val oldGeneration = ApiSession.generation
        ApiSession.clear()
        ApiSession.remember(Tokens("new", "new", 900))
        assertFalse(ApiSession.remember(Tokens("old", "old", 900), oldGeneration))
        assertEquals("new", ApiSession.access)
    }

    @Test fun expiryIsStoredOnRememberAndClearedWithTheSession() {
        ApiSession.remember(Tokens("a", "r", 900), nowMs = 1_000_000L)
        assertEquals(1_900_000L, ApiSession.expiresAt)
        ApiSession.clear()
        assertEquals(null, ApiSession.expiresAt)
        ApiSession.remember(Tokens("a", "r", 900), nowMs = 1_000_000L)
        ApiSession.dropTokens(ApiSession.generation)
        assertEquals(null, ApiSession.expiresAt)
    }

    @Test fun anUnknownLifetimeLeavesNoExpiry() {
        ApiSession.remember(Tokens("a", "r", 900), nowMs = 1_000_000L)
        ApiSession.remember(Tokens("b", "r2", 0), nowMs = 1_000_000L)
        assertEquals(null, ApiSession.expiresAt)
    }

    @Test fun aSwapIsDueThirtySecondsBeforeTheTokenLapses() {
        assertFalse(ApiRefresh.due(null, 5_000_000L))
        assertFalse(ApiRefresh.due(1_000_000L, 970_000L))
        assertTrue(ApiRefresh.due(1_000_000L, 970_001L))
        assertTrue(ApiRefresh.due(1_000_000L, 2_000_000L))
    }

    @Test fun ensureFreshDoesNothingWhenTheExpiryIsUnknownOrFar() {
        ApiSession.remember(Tokens("a", "r", 0))
        assertTrue(ApiRefresh.ensureFresh())
        ApiSession.remember(Tokens("a", "r", 900))
        assertTrue(ApiRefresh.ensureFresh())
        assertEquals("a", ApiSession.access)
    }

    @Test fun theSocketSwapsWhenTheExpiryIsUnknownDueOrRefused() {
        assertTrue(ApiRefresh.socketDue(null, 5_000_000L, refused = false))
        assertFalse(ApiRefresh.socketDue(1_000_000L, 900_000L, refused = false))
        assertTrue(ApiRefresh.socketDue(1_000_000L, 970_001L, refused = false))
        assertTrue(ApiRefresh.socketDue(1_000_000L, 900_000L, refused = true))
    }

    @Test fun aRefusedSocketTokenIsTheAuthCloseOrARefusedUpgrade() {
        assertTrue(Live.refusedToken(4401, null))
        assertTrue(Live.refusedToken(null, 401))
        assertTrue(Live.refusedToken(null, 403))
        assertFalse(Live.refusedToken(1000, null))
        assertFalse(Live.refusedToken(null, 502))
        assertFalse(Live.refusedToken(null, null))
    }
}
