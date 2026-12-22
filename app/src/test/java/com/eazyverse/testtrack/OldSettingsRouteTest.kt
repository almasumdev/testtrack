package com.eazyverse.testtrack

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.DialogNavigator
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** An app updated from 2.8.2 while Settings was open is brought back with that page still on its stack. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OldSettingsRouteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun controller(restored: Bundle? = null) =
        NavHostController(compose.activity).apply {
            navigatorProvider.addNavigator(ComposeNavigator())
            navigatorProvider.addNavigator(DialogNavigator())
            restoreState(restored)
        }

    /** Leaves the app on [open] over home, then brings it back in this version's graph. */
    private fun broughtBack(vararg open: String): NavHostController {
        val old = controller()
        var now by mutableStateOf<NavHostController?>(null)
        compose.setContent {
            val nav = now
            if (nav == null) {
                NavHost(old, Routes.HOME) {
                    composable(Routes.HOME) { Text("Home") }
                    composable("settings") { Text("Settings") }
                    composable(Routes.ABOUT) { Text("About") }
                }
            } else {
                NavHost(nav, Routes.HOME) {
                    composable(Routes.HOME) { Text("Home") }
                    composable(Routes.ABOUT) { Text("About") }
                    oldSettingsRoute(nav)
                }
            }
        }
        compose.runOnIdle { open.forEach(old::push) }
        compose.waitForIdle()
        val back = compose.runOnIdle { controller(old.saveState()) }
        now = back
        compose.waitForIdle()
        return back
    }

    @Test
    fun the_old_page_on_top_gives_way_to_home() {
        val nav = broughtBack("settings")
        compose.onNodeWithText("Home").assertIsDisplayed()
        assertEquals(Routes.HOME, nav.currentDestination?.route)
    }

    @Test
    fun a_page_opened_from_it_stays_and_back_from_there_is_home() {
        val nav = broughtBack("settings", Routes.ABOUT)
        compose.onNodeWithText("About").assertIsDisplayed()
        compose.runOnIdle { nav.popBackStack() }
        compose.waitForIdle()
        compose.onNodeWithText("Home").assertIsDisplayed()
        assertEquals(Routes.HOME, nav.currentDestination?.route)
    }
}
