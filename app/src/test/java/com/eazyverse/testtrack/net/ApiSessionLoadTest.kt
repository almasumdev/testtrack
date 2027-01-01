package com.eazyverse.testtrack.net

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Base64

/** What a launch reads back from a pair an older build kept. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ApiSessionLoadTest {
    /** As at process start: nothing read yet. `load` only reads once. */
    private fun unload() {
        ApiSession::class.java
            .getDeclaredField("prefs")
            .apply { isAccessible = true }
            .set(ApiSession, null)
    }

    @Before fun start() {
        ApiSession.clear()
        unload()
    }

    @After fun end() {
        ApiSession.clear()
        unload()
    }

    @Test
    fun `the id is read from a lapsed access token where the refresh one is opaque`() {
        val app = RuntimeEnvironment.getApplication()
        val claims = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"sub":"user-1","exp":1}""".toByteArray())
        val opaque = "q3Zr8mWkT1-vB6_yN0cHfJ2LdXoA9sPe"
        assertNull(tokenSubject(opaque))
        val store = app.getSharedPreferences("testtrack.api", Context.MODE_PRIVATE)
        store.edit(commit = true) {
            clear()
            putString("access", "h.$claims.s")
            putString("refresh", opaque)
        }

        ApiSession.load(app)

        assertEquals("user-1", ApiSession.userId)
        assertEquals("user-1", store.getString("user_id", null))
    }
}
