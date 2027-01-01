package com.eazyverse.testtrack

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.eazyverse.testtrack.data.AppUpdateService
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.UpdateTier
import com.eazyverse.testtrack.net.ApiPost
import com.eazyverse.testtrack.ui.*
import com.eazyverse.testtrack.ui.VolunteerSetupPage
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.CrewPicturesViewModel
import kotlinx.serialization.json.Json

/** Every page, each handed what it needs from [AppNav]. */
@Composable
internal fun AppPages(
    nav: NavHostController,
    start: String,
    openCrew: MutableState<Boolean>,
    openCircle: MutableState<Boolean>,
    onSignOut: () -> Unit,
) {
    // A running crew that needs a volunteer: a way to earn tix, on every page where they are short.
    val cards = rememberTopCards()
    val need = cards.openNeed
    val offer =
        remember(need?.crewId, need?.nightTix) {
            need?.let {
                VolunteerOffer(it.nightTix) {
                    cards.askSpot(it.crewId)
                    nav.popBackStack(Routes.HOME, false)
                }
            }
        }
    CompositionLocalProvider(LocalVolunteerOffer provides offer) {
        PagesGraph(nav, start, openCrew, openCircle, onSignOut)
    }

    // Over every page: another phone can change the account while any of them is showing.
    val updateTier by AppUpdateService.tier.collectAsState()
    MovedAccountHost(free = updateTier != UpdateTier.BLOCKED)
    // Play answers a sync wherever its owner has gone by then.
    PlaySyncHost(nav)
    // A feedback run ends on Google Play, over whichever page it was started from.
    FeedbackRunHost(nav)
}

@Composable
private fun PagesGraph(
    nav: NavHostController,
    start: String,
    openCrew: MutableState<Boolean>,
    openCircle: MutableState<Boolean>,
    onSignOut: () -> Unit,
) {
    NavHost(navController = nav, startDestination = start) {
        composable(Routes.ONBOARDING) {
            Inset {
                OnboardingScreen(onDone = {
                    Session.updateOnboardingDone()
                    nav.replace(Routes.HOME)
                })
            }
        }

        composable(Routes.HOME) {
            MainShell(
                onReview = { nav.push(Routes.review(it)) },
                onCheck = { nav.push(Routes.check(it)) },
                onSignOut = onSignOut,
                onOpenAbout = { nav.push(Routes.ABOUT) },
                onOpenBlocked = { nav.push(Routes.BLOCKED) },
                onOpenHowTo = { nav.push(Routes.HOW_TO) },
                onChangeAccount = { nav.push(Routes.CHANGE_ACCOUNT) },
                onOpenInvites = { nav.push(Routes.INVITES) },
                onOpenCrew = { nav.push(Routes.crew(it)) },
                onOpenSetup = { nav.push(Routes.volunteerSetup(it)) },
                onOpenChat = { nav.push(Routes.crewChat(it)) },
                onOpenPrivate = { nav.push(PrivateRoutes.test(it)) },
                onAskForApp = { nav.push(Routes.askFor(it)) },
                onOpenApp = { nav.push(Routes.app(it)) },
                onAddApp = { nav.push(Routes.APP_ADD) },
                onSeat = { nav.push(Routes.crewSeat(it)) },
                openCrew = openCrew,
                openCircle = openCircle,
            )
        }

        composable(Routes.REVIEW, arguments = listOf(navArgument("post") { type = NavType.StringType })) { entry ->
            // The small post snapshot is saved in the back stack, including across process recreation.
            val post = remember(entry) { Json.decodeFromString<ApiPost>(requireNotNull(entry.arguments?.getString("post"))) }
            val home = remember(entry) { nav.getBackStackEntry(Routes.HOME) }
            val feed: FeedViewModel = viewModel(home)
            Inset {
                ReviewScreen(
                    post = post,
                    onClose = { nav.popBackStack() },
                    onFindApp = {
                        feed.show(FeedTab.FEEDBACK)
                        nav.popBackStack()
                    },
                    onOpenReview = { nav.swap(Routes.review(Json.encodeToString(it))) },
                )
            }
        }

        composable(Routes.CHECK, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            // The Circle tab's own view model, borrowed from the home entry underneath: the review
            // is already loaded there, and deciding it there reloads the list this goes back to.
            val home = remember(entry) { nav.getBackStackEntry(Routes.HOME) }
            val feed: FeedViewModel = viewModel(home)
            Inset {
                CheckScreen(
                    feed,
                    requireNotNull(entry.arguments?.getString("id")),
                    // Only while this page is the one showing: a second close during its exit
                    // transition would otherwise pop Home from under it.
                    onClose = { if (nav.currentBackStackEntry == entry) nav.popBackStack() },
                    // Stacked on top, not single-top: this page's own route would reuse the entry (same
                    // id, new arguments) and the page would keep showing the request. The check stops
                    // a double tap from stacking the same review twice.
                    onOpen = { reviewId ->
                        if (nav.currentBackStackEntry?.arguments?.getString("id") != reviewId) {
                            nav.navigate(Routes.check(reviewId))
                        }
                    },
                )
            }
        }

        val crewArguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("seat") { nullable = true })
        composable(Routes.CREW, arguments = crewArguments) { entry ->
            // The Crew tab's own view model, borrowed from the home entry underneath, as a case
            // borrows Circle's: the crew is already loaded there and opens on the first frame.
            val home = remember(entry) { nav.getBackStackEntry(Routes.HOME) }
            val crews: CrewViewModel = viewModel(home)
            val apps: AppsViewModel = viewModel(home)
            val id = requireNotNull(entry.arguments?.getString("id"))
            Inset {
                CrewPage(
                    crews,
                    id,
                    onBack = { nav.popBackStack() },
                    onSignIn = { nav.popBackStack() },
                    apps = apps,
                    // Put it in again: the seat screen on the same app from My apps when it is there, else the picker.
                    onAddApp = { nav.push(Routes.APP_ADD) },
                    onSeat = { nav.push(Routes.crewSeat(it)) },
                    onMembers = { nav.push(Routes.crewMembers(id)) },
                    onOpenCrew = { nav.push(Routes.crew(it)) },
                    openSeat = entry.arguments?.getString("seat"),
                    onChat = { nav.push(Routes.crewChat(id)) },
                    onPrivateTesters = { nav.push(PrivateRoutes.testers(it)) },
                    privates = viewModel(home),
                )
            }
        }

        composable(Routes.CREW_MEMBERS, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            val home = remember(entry) { nav.getBackStackEntry(Routes.HOME) }
            val crews: CrewViewModel = viewModel(home)
            val id = requireNotNull(entry.arguments?.getString("id"))
            val pictures: CrewPicturesViewModel = viewModel()
            Inset { CrewMembersPage(crews, id, onBack = { nav.popBackStack() }, pictures = pictures) }
        }

        composable(Routes.VOLUNTEER_SETUP, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            // The Crew tab's own models, so its card and this page are one setup.
            val home = remember(entry) { nav.getBackStackEntry(Routes.HOME) }
            val id = requireNotNull(entry.arguments?.getString("id"))
            Inset {
                VolunteerSetupPage(
                    viewModel(home),
                    id,
                    crews = viewModel(home),
                    volunteers = viewModel(home),
                    onBack = { if (nav.currentBackStackEntry == entry) nav.popBackStack() },
                    onOpenCrew = { nav.swapFrom(entry, Routes.crew(it)) },
                    onOpenSetup = { nav.swapFrom(entry, Routes.volunteerSetup(it)) },
                )
            }
        }

        appRoutes(nav, openCrew, openCircle)
        chatRoutes(nav)
        howToRoutes(nav)
        privateRoutes(nav)
        feedbackRunRoute(nav)
        oldSettingsRoute(nav)

        composable(Routes.ABOUT) {
            Inset { AboutScreen(onBack = { nav.popBackStack() }) }
        }

        composable(Routes.CHANGE_ACCOUNT) { entry ->
            // Only while this page is the one showing: a second tap on Later or the X during its exit
            // transition would otherwise pop Home from under it.
            Inset { AccountChangeScreen(onLeave = { if (nav.currentBackStackEntry == entry) nav.popBackStack() }) }
        }
    }
}

/** The safe drawing inset, for every screen that is not the tab shell. */
@Composable
internal fun Inset(content: @Composable () -> Unit) {
    Box(Modifier.safeDrawingPadding()) { content() }
}
