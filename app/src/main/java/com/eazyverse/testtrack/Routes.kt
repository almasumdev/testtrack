package com.eazyverse.testtrack

import android.net.Uri
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController

object Routes {
    const val ONBOARDING = "onboarding"

    // There is no sign-in route. It is a sheet over whatever asked for it; see ui/SignInSheet.

    /** Not one screen: the five tabbed ones, held by [com.eazyverse.testtrack.ui.MainShell]. */
    const val HOME = "home"

    /** Asking the circle to look at your app. A page, because finding the app is its own step. */
    const val ABOUT = "about"

    const val REVIEW = "review?post={post}"

    fun review(post: String) = "review?post=${Uri.encode(post)}"

    /** A review of your app, or a case to decide, on its own page. */
    const val CHECK = "check/{id}"

    fun check(id: String) = "check/${Uri.encode(id)}"

    /** One crew on its own page, with the sheet of one of its apps open where a seat is named. */
    const val CREW = "crew/{id}?seat={seat}"
    const val CREW_MEMBERS = "crew/{id}/members"

    fun crew(
        id: String,
        seatId: String? = null,
    ) = "crew/${Uri.encode(id)}" + if (seatId == null) "" else "?seat=${Uri.encode(seatId)}"

    fun crewMembers(id: String) = "crew/${Uri.encode(id)}/members"

    /** A crew's chat. See ChatRoutes.kt. */
    const val CREW_CHAT = "crew/{id}/chat"

    fun crewChat(id: String) = "crew/${Uri.encode(id)}/chat"

    /** How a run of private feedback over several apps went. See FeedbackRunHost.kt. */
    const val FEEDBACK_RUN = "feedback-run"

    /** A volunteer spot being set up: its group, its apps, and how it ended. */
    const val VOLUNTEER_SETUP = "volunteer-setup/{id}"

    fun volunteerSetup(id: String) = "volunteer-setup/${Uri.encode(id)}"

    /** Where Settings was up to 2.8.2. Never opened; see [oldSettingsRoute]. */
    const val OLD_SETTINGS = "settings"

    /** The members you blocked, from the You page. */
    const val BLOCKED = "blocked-members"

    /** How to use, from the You page, and one topic of it. See HowToRoutes.kt. */
    const val HOW_TO = "how-to"
    const val HOW_TO_TOPIC = "how-to/{topic}"

    fun howTo(topic: String) = "how-to/${Uri.encode(topic)}"

    /** Changing the Google account you sign in with, from the You page. */
    const val CHANGE_ACCOUNT = "change-account"

    /** Invite a developer, from the You page: the invite figures, the people invited and how invites pay. */
    const val INVITES = "invites"

    /** Asking for feedback on an app from My apps. */
    const val ASK_APP = "ask/{app}"

    fun askFor(appId: String) = "ask/${Uri.encode(appId)}"

    /** An app on My apps, on its own page. */
    const val APP = "app/{id}"

    fun app(id: String) = "app/${Uri.encode(id)}"

    /** Taking a seat with one app of My apps, on its own screen. */
    const val CREW_SEAT = "seat/{app}"

    fun crewSeat(appId: String) = "seat/${Uri.encode(appId)}"

    /** Adding an app to My apps. */
    const val APP_ADD = "app-add"
}

/**
 * Navigate forward and drop everything behind, so Back never re-enters a finished step.
 *
 * Pops up to the graph, **exclusive**: every destination above the root goes, the root graph
 * entry stays. Both halves matter, and both were wrong before:
 *
 *  - Popping up to the *start destination* only works once. The first replace removes it, and
 *    every later `popUpTo` then names a destination no longer on the stack, matches nothing, and
 *    pops nothing, so finishing setup left `[SETUP, HOME]` and Back went back to setup.
 *  - Popping the graph *inclusive* takes the controller's own entry with it, leaving nothing to
 *    return to, and the activity finishes.
 */
internal fun NavHostController.replace(route: String) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = false }
        launchSingleTop = true
    }
}

/** Forward, keeping what is behind. Single-top so a double tap cannot stack the same screen. */
internal fun NavHostController.push(route: String) {
    navigate(route) { launchSingleTop = true }
}

/** The page showing gives way to another of its kind, which single-top would only hand new arguments. */
internal fun NavHostController.swap(route: String) {
    popBackStack()
    push(route)
}

/**
 * [swap] for an answer that took its time: only while [page] is still the one showing. Once the
 * reader has left it, whatever they went to stays.
 */
internal fun NavHostController.swapFrom(
    page: NavBackStackEntry,
    route: String,
) {
    if (currentBackStackEntry == page) swap(route)
}
