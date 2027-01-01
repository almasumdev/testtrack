package com.eazyverse.testtrack.net

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkManager
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.viewmodel.becameAnother
import com.eazyverse.testtrack.viewmodel.endedHere
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Base64

/** Keeping, swapping and dropping the pair: as ever for one account, and apart for two. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ApiSwapTest {
    private val words = EnglishWords()

    private fun access(
        user: String,
        n: Int = 1,
    ): String {
        val claims = """{"sub":"$user","n":$n}""".toByteArray()
        return "h." + Base64.getUrlEncoder().withoutPadding().encodeToString(claims) + ".s"
    }

    private fun pair(
        user: String,
        n: Int = 1,
    ) = Tokens(access(user, n), "refresh-$user-$n", 900)

    private fun answer(
        status: Int,
        body: String,
        meanwhile: () -> Unit = {},
    ) {
        ApiRefresh.answerForTest = {
            sent += it
            meanwhile()
            status to body
        }
    }

    private val sent = mutableListOf<String>()

    private fun Tokens.asAnswer() = """{"access_token":"$accessToken","refresh_token":"$refreshToken","expires_in":900}"""

    private fun refusal(code: String) = """{"error":{"code":"$code","message":"Sign in again."}}"""

    private val snapshot = HeaderSnapshot("a@x.com", 4, 120, 200, 240)

    /** Signed in as u1, with a kept answer and header. */
    private fun signedIn() {
        ApiSession.remember(pair("u1"))
        ApiCache.write("/crews", "kept", ApiSession.generation)
        ApiSession.rememberHeader(snapshot, ApiSession.generation)
    }

    private fun assertKept(generation: Long) {
        assertEquals(generation, ApiSession.generation)
        assertEquals("kept", ApiCache.read("/crews"))
    }

    @Before fun start() {
        words.locale
        ApiSession.load(RuntimeEnvironment.getApplication())
        ApiSession.clear()
        AccountGone.seen()
    }

    @After fun end() {
        ApiRefresh.answerForTest = null
        ApiSession.clear()
    }

    // ------------------------------------------------------------------ one account, as ever

    @Test
    fun `a first start has nobody, and the first sign-in moves no generation`() {
        assertFalse(ApiSession.signedIn)
        assertNull(ApiSession.userId)
        assertEquals(ApiRefresh.Swap.Dead, ApiRefresh.quietly(null))
        val generation = ApiSession.generation
        assertTrue(ApiSession.remember(pair("u1"), generation))
        assertEquals(generation, ApiSession.generation)
        assertEquals("u1", ApiSession.userId)
        assertTrue(ApiSession.signedInState.value)
    }

    @Test
    fun `an ordinary swap keeps everything but the pair`() {
        signedIn()
        val generation = ApiSession.generation
        answer(200, pair("u1", 2).asAnswer())
        assertEquals(ApiRefresh.Swap.Ok, ApiRefresh.quietly(access("u1")))
        assertEquals(listOf("refresh-u1-1"), sent)
        assertEquals("refresh-u1-2", ApiSession.refresh)
        assertEquals(snapshot, ApiSession.cachedHeader("a@x.com"))
        assertKept(generation)
        // The next one refused with the old token finds the new one and asks nothing.
        assertEquals(ApiRefresh.Swap.Ok, ApiRefresh.quietly(access("u1")))
        assertEquals(1, sent.size)
    }

    @Test
    fun `a refused swap drops the pair only, and the same account comes back to its own`() {
        signedIn()
        val generation = ApiSession.generation
        answer(401, refusal("unauthenticated"))
        assertEquals(ApiRefresh.Swap.Dead, ApiRefresh.quietly(access("u1")))
        assertFalse(ApiSession.signedIn)
        assertEquals("u1", ApiSession.userId)
        assertTrue(ApiSession.remember(pair("u1", 3), generation))
        assertEquals(snapshot, ApiSession.cachedHeader("a@x.com"))
        assertKept(generation)
    }

    @Test
    fun `a busy server drops nothing`() {
        signedIn()
        answer(503, "")
        assertEquals(ApiRefresh.Swap.Transient, ApiRefresh.quietly(access("u1")))
        assertEquals("refresh-u1-1", ApiSession.refresh)
    }

    @Test
    fun `signed out while it was on its way stays signed out`() {
        signedIn()
        answer(200, pair("u1", 2).asAnswer()) { ApiSession.clear() }
        assertEquals(ApiRefresh.Swap.Dead, ApiRefresh.quietly(access("u1")))
        assertFalse(ApiSession.signedIn)
        assertNull(ApiCache.read("/crews"))
    }

    @Test
    fun `signing out and in as another is two sessions, as before`() {
        signedIn()
        ApiSession.clear()
        val generation = ApiSession.generation
        assertTrue(ApiSession.remember(pair("u2"), generation))
        assertEquals(generation, ApiSession.generation)
        assertNull(ApiCache.read("/crews"))
    }

    // ------------------------------------------------------------------ a newer pair came meanwhile

    @Test
    fun `an answer about the old pair never replaces or drops a newer one`() {
        val answers =
            listOf(
                200 to pair("u1", 2).asAnswer(),
                401 to refusal("unauthenticated"),
                403 to refusal("account_deleted"),
            )
        for ((status, body) in answers) {
            ApiSession.clear()
            signedIn()
            answer(status, body) { ApiSession.remember(pair("u1", 9)) }
            assertEquals("$status", ApiRefresh.Swap.Ok, ApiRefresh.quietly(access("u1")))
            assertEquals("$status", "refresh-u1-9", ApiSession.refresh)
            assertTrue("$status", ApiSession.signedIn)
            assertNull("$status", AccountGone.notice.value)
        }
    }

    @Test
    fun `keeping or dropping for a pair that is gone does nothing`() {
        signedIn()
        assertFalse(ApiSession.remember(pair("u1", 2), replacing = "another"))
        ApiSession.dropTokens(ApiSession.generation, refused = "another")
        assertEquals("refresh-u1-1", ApiSession.refresh)
    }

    // ------------------------------------------------------------------ another account

    @Test
    fun `another account's pair ends the last one's stay`() {
        signedIn()
        val generation = ApiSession.generation
        assertTrue(ApiSession.remember(pair("u2")))
        assertNotEquals(generation, ApiSession.generation)
        assertEquals("u2", ApiSession.userId)
        assertNull(ApiSession.cachedHeader("a@x.com"))
        assertNull(ApiCache.read("/crews"))
        // What the last one had asked for is not kept for this one.
        ApiCache.write("/crews", "late", generation)
        assertNull(ApiCache.read("/crews"))
        assertFalse(ApiSession.rememberHeader(snapshot, generation))
    }

    @Test
    fun `after the team's move the session is made again, as the moved account's`() {
        signedIn()
        answer(401, refusal("unauthenticated"))
        assertEquals(ApiRefresh.Swap.Dead, ApiRefresh.quietly(access("u1")))
        assertNull(AccountGone.notice.value)
        assertTrue(endedHere(ApiSession.signedIn, ApiSession.userId, "a@x.com", busy = false))
        // Google's sign-in is exchanged, and is the moved account now.
        assertTrue(ApiSession.remember(pair("u2"), ApiSession.generation))
        assertNull(ApiCache.read("/crews"))
        assertNull(ApiSession.cachedHeader("a@x.com"))
        assertTrue(becameAnother("u1", ApiSession.account.value, "a@x.com", "A@x.com"))
    }

    @Test
    fun `a session is only made again for somebody it ended for`() {
        assertFalse("signed in", endedHere(true, "u1", "a@x.com", busy = false))
        assertFalse("signed out", endedHere(false, null, "a@x.com", busy = false))
        assertFalse("never signed in", endedHere(false, null, null, busy = false))
        assertFalse("a change under way", endedHere(false, "u1", "a@x.com", busy = true))
    }

    @Test
    fun `an ordinary sign-in is not an account that became another`() {
        assertFalse(becameAnother(null, "u1", "a@x.com", "a@x.com"))
        assertFalse(becameAnother("u1", null, null, null))
        assertFalse(becameAnother("u1", "u1", "a@x.com", "a@x.com"))
        // Picked in the sheet: the app's address follows a moment later.
        assertFalse(becameAnother("u1", "u2", "a@x.com", "b@x.com"))
    }

    @Test
    fun `signed out for being another account, the session is ended on the server too`() {
        runCatching { WorkManager.initialize(RuntimeEnvironment.getApplication(), Configuration.Builder().build()) }
        signedIn()
        // There is no Firebase here to sign out of, which comes after ours.
        runCatching { AccountMoved.signOut() }
        assertTrue("refresh-u1-1" in ApiSession.pendingRevocations())
        assertFalse(ApiSession.signedIn)
        ApiSession.revoked("refresh-u1-1")
    }
}
