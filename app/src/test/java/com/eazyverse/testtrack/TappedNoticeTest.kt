package com.eazyverse.testtrack

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.domain.TapTarget
import com.eazyverse.testtrack.ui.FeedTab
import com.eazyverse.testtrack.ui.FeedViewModel
import com.eazyverse.testtrack.video.NoNetwork
import com.eazyverse.testtrack.viewmodel.TopCardViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A tapped notice opens Circle on Feedback, the one of its lists that has the card. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TappedNoticeTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun start() {
        NoNetwork.install()
        Session.init(RuntimeEnvironment.getApplication())
    }

    @Test
    fun `it opens the list with the card`() {
        val note = TappedNote()
        lateinit var nav: NavHostController
        compose.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = Routes.HOME) { composable(Routes.HOME) {} }
            OpenNoteOnTap(nav, note)
        }
        val feed = compose.runOnIdle { ViewModelProvider(nav.getBackStackEntry(Routes.HOME))[FeedViewModel::class.java] }
        compose.runOnIdle {
            feed.show(FeedTab.MINE)
            note.target.value = TapTarget.Notice
        }
        compose.waitForIdle()
        assertEquals(FeedTab.FEEDBACK, feed.tab)
        assertTrue(note.circle.value)
        assertNull(note.target.value)
        assertTrue(ViewModelProvider(compose.activity)[TopCardViewModel::class.java].noticeAwaited)
    }
}
