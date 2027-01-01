package com.eazyverse.testtrack

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.eazyverse.testtrack.ui.HowToScreen
import com.eazyverse.testtrack.ui.HowToTopicScreen

/** How to use, from the You page: every topic, and one topic on its own page over the list. */
internal fun NavGraphBuilder.howToRoutes(nav: NavHostController) {
    composable(Routes.HOW_TO) {
        Inset { HowToScreen(onBack = { nav.popBackStack() }, onTopic = { nav.push(Routes.howTo(it)) }) }
    }

    composable(Routes.HOW_TO_TOPIC, arguments = listOf(navArgument("topic") { type = NavType.StringType })) { entry ->
        val topic = requireNotNull(entry.arguments?.getString("topic"))
        Inset { HowToTopicScreen(topic, onBack = { nav.popBackStack() }) }
    }
}
