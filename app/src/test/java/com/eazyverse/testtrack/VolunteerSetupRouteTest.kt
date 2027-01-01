package com.eazyverse.testtrack

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.domain.tapTarget
import com.eazyverse.testtrack.ui.CrewPhase
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.video.NoNetwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The setup's page among the others: what follows it, and how a tapped note gets to it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class VolunteerSetupRouteTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var nav: NavHostController
    private val note = TappedNote()

    /** Each setup page that has been on screen, by its setup. */
    private val pages = mutableMapOf<String, NavBackStackEntry>()

    @Before fun start() {
        NoNetwork.install()
        Session.init(RuntimeEnvironment.getApplication())
    }

    private fun show() {
        compose.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = Routes.HOME) {
                composable(Routes.HOME) {}
                composable(Routes.VOLUNTEER_SETUP) { entry ->
                    // As the real page does: without home behind it, this throws.
                    remember(entry) { nav.getBackStackEntry(Routes.HOME) }
                    pages[entry.arguments?.getString("id").orEmpty()] = entry
                }
            }
            OpenNoteOnTap(nav, note)
        }
        compose.waitForIdle()
    }

    private fun shown(): String? = nav.currentBackStackEntry?.arguments?.getString("id")

    @Test
    fun `a setup started again after its page was left opens nothing`() {
        show()
        compose.runOnIdle { nav.push(Routes.volunteerSetup("old")) }
        compose.waitForIdle()
        compose.runOnIdle { nav.popBackStack() }
        compose.runOnIdle { nav.swapFrom(pages.getValue("old"), Routes.volunteerSetup("new")) }
        compose.waitForIdle()
        assertEquals(Routes.HOME, compose.runOnIdle { nav.currentDestination?.route })
    }

    @Test
    fun `a setup started again on its page takes the page's place`() {
        show()
        compose.runOnIdle { nav.push(Routes.volunteerSetup("old")) }
        compose.waitForIdle()
        compose.runOnIdle { nav.swapFrom(pages.getValue("old"), Routes.volunteerSetup("new")) }
        compose.waitForIdle()
        assertEquals("new", shown())
        compose.runOnIdle { nav.popBackStack() }
        assertEquals(Routes.HOME, compose.runOnIdle { nav.currentDestination?.route })
    }

    /** There before the first frame, as from a phone where TestTrack was not running. */
    @Test
    fun `a note of an ended setup that names it opens its page over the Open tab`() {
        for (event in listOf("volunteer_setup_expired", "volunteer_setup_released")) {
            note.target.value = tapTarget("crew", "crew-65", event = event, setupId = "s-$event")
        }
        show()
        assertEquals("s-volunteer_setup_released", shown())
        assertNull(note.target.value)
        val crews = compose.runOnIdle { ViewModelProvider(nav.getBackStackEntry(Routes.HOME))[CrewViewModel::class.java] }
        assertEquals(CrewPhase.OPEN, crews.tab)
    }
}
