package com.eazyverse.testtrack.data

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.Tokens
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Base64

/** A review an older build kept under Google's id, and when it moves to ours. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReviewKeepTest {
    private val app get() = RuntimeEnvironment.getApplication()

    private val store get() = app.getSharedPreferences("review_keep", Context.MODE_PRIVATE)

    @Before fun start() {
        ApiSession.clear()
        store.edit(commit = true) {
            clear()
            putString("google-1:post-1", "kept")
        }
    }

    @After fun end() = ApiSession.clear()

    @Test
    fun `with our id unknown it is read and left where it is`() {
        assertEquals("kept", ReviewKeep.underGoogle(app, "post-1", "google-1"))
        assertEquals(mapOf("google-1:post-1" to "kept"), store.all)
    }

    @Test
    fun `with our id known it moves to it`() {
        val claims = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"sub":"user-1"}""".toByteArray())
        ApiSession.remember(Tokens("h.$claims.s", "refresh", 900))

        assertEquals("kept", ReviewKeep.underGoogle(app, "post-1", "google-1"))
        assertEquals(mapOf("user-1:post-1" to "kept"), store.all)
    }
}
