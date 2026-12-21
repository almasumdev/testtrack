package com.eazyverse.testtrack

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.ui.MeViewModel
import com.eazyverse.testtrack.ui.SettingsScreen
import com.eazyverse.testtrack.ui.WhileShown
import com.eazyverse.testtrack.viewmodel.InviteViewModel

/**
 * Settings, on its own page over the You page. It borrows You's profile and invite from the home
 * entry underneath, so what is already loaded shows at once and a changed name is changed on both.
 */
internal fun NavGraphBuilder.settingsRoute(
    nav: NavHostController,
    /** A tapped crew notification: home shows the Crew tab, so this page closes to let it. */
    openCrew: State<Boolean>,
    onSignOut: () -> Unit,
) {
    composable(Routes.SETTINGS) { entry ->
        val home = remember(entry) { runCatching { nav.getBackStackEntry(Routes.HOME) }.getOrNull() ?: entry }
        val me: MeViewModel = viewModel(home)
        val invite: InviteViewModel = viewModel(home)
        val context = LocalContext.current
        LaunchedEffect(openCrew.value) { if (openCrew.value) nav.popBackStack(Routes.HOME, false) }
        // Read on every return: the row sends people to the phone's settings, and they come back here.
        WhileShown(onShow = { Session.refreshNotifications(context) }, onHide = {})
        Inset {
            SettingsScreen(
                signedIn = Session.signedIn,
                notifications = Session.notificationsGranted,
                // Only while this page is the one showing, or a second tap during its exit would close home.
                onBack = { if (nav.currentBackStackEntry == entry) nav.popBackStack() },
                onAbout = { nav.push(Routes.ABOUT) },
                onBlocked = { nav.push(Routes.BLOCKED) },
                onInvites = { nav.push(Routes.INVITES) },
                onSignOut = onSignOut,
                vm = me,
                invite = invite,
            )
        }
    }
}
