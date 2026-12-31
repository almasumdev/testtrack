package com.eazyverse.testtrack

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation.NavHostController
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.net.ApiApp
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.FeedViewModel
import com.eazyverse.testtrack.ui.GroupHowToDialog
import com.eazyverse.testtrack.ui.rememberPlaySync
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.SyncNews
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** How long the page may take to be the focused window again, back from another app, before it counts as covered. */
private const val FOCUS_MS = 300L

/**
 * The part of a sync with Play that belongs to no page. It hands over Play's answer once the app is
 * in front, so a snack never runs out behind another app; it opens the page a snack's button names;
 * and it puts a changed app on every screen that shows it.
 */
@Composable
internal fun PlaySyncHost(nav: NavHostController) {
    val context = LocalContext.current
    val sync = rememberPlaySync()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val inFront = lifecycle.isAtLeast(Lifecycle.State.RESUMED)

    LaunchedEffect(Session.email) {
        sync.accountSeen()
        sync.resume()
    }

    val answer = sync.answer
    LaunchedEffect(answer, inFront) {
        if (answer == null || !inFront) return@LaunchedEffect
        withTimeoutOrNull(FOCUS_MS) { snapshotFlow { sync.front == answer.appId }.first { it } }
        sync.deliver()
    }

    val place = sync.goTo
    LaunchedEffect(place) {
        if (place != null && !nav.showsApp(place.appId)) nav.navigate(Routes.app(place.appId))
    }

    val news = sync.news
    LaunchedEffect(news) {
        if (news == null) return@LaunchedEffect
        nav.homeOrNull()?.let { home ->
            val apps = ViewModelProvider(home)[AppsViewModel::class.java]
            when (news) {
                is SyncNews.Saved -> {
                    apps.land(context, news.app)
                    ViewModelProvider(home)[CrewViewModel::class.java].land(context, news.app)
                    // Circle's own requests name the app too.
                    ViewModelProvider(home)[FeedViewModel::class.java].load(context)
                }
                SyncNews.Stale -> apps.load(context)
            }
        }
        sync.newsHeard(news)
    }

    if (sync.howTo) GroupHowToDialog(onDismiss = sync::howToClosed)
}

/** The page on top is [appId]'s own. */
private fun NavHostController.showsApp(appId: String): Boolean =
    currentBackStackEntry?.let { it.destination.route == Routes.APP && it.arguments?.getString("id") == appId } == true

private fun NavHostController.homeOrNull() = runCatching { getBackStackEntry(Routes.HOME) }.getOrNull()

/** The synced [app] on its seats at once, then the crews are read again. */
private fun CrewViewModel.land(
    context: Context,
    app: ApiApp,
) {
    showCrews(
        served.map { crew ->
            crew.copy(
                seats = crew.seats.map { if (it.packageName == app.packageName) it.copy(appName = app.name, icon = app.icon) else it },
                apps = crew.apps.map { if (it.packageName == app.packageName) it.copy(label = app.name) else it },
            )
        },
    )
    load(context)
}
