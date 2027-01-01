package com.eazyverse.testtrack

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.FeedbackAsks
import com.eazyverse.testtrack.ui.FeedbackRunPage
import com.eazyverse.testtrack.ui.SnackAction
import com.eazyverse.testtrack.ui.Snacks
import com.eazyverse.testtrack.ui.rememberFeedbackStart
import com.eazyverse.testtrack.viewmodel.CrewExtrasViewModel
import com.eazyverse.testtrack.viewmodel.FeedbackRun

/**
 * What a feedback run leaves behind once TestTrack is in front again, whatever page is showing: one
 * app is a snack with Take again, several are their own page, and a run with no picture is nothing,
 * unless it never started, which is said.
 */
@Composable
internal fun FeedbackRunHost(nav: NavHostController) {
    val extras: CrewExtrasViewModel = viewModel()
    val start = rememberFeedbackStart(extras)
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val inFront = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    val end = FeedbackRun.end
    LaunchedEffect(end, inFront) {
        if (end == null || !inFront) return@LaunchedEffect
        when {
            end.failed -> {
                Snacks.error(tr(R.string.frun_not_started))
                FeedbackRun.clearEnd()
            }
            end.taken.isEmpty() -> FeedbackRun.clearEnd()
            end.stops.size == 1 -> {
                Snacks.done(
                    tr(
                        R.string.frun_saved,
                        end.stops
                            .first()
                            .label
                            .isolated(),
                    ),
                    SnackAction(tr(R.string.frun_take_again)) { start(end.stops) },
                )
                FeedbackRun.clearEnd()
            }
            // Once: the page may be there already, under another or carried on from.
            else -> if (runCatching { nav.getBackStackEntry(Routes.FEEDBACK_RUN) }.isFailure) nav.push(Routes.FEEDBACK_RUN)
        }
    }
    FeedbackAsks(extras)
}

/** The page after a run of several apps, over the crew it was started from. */
internal fun NavGraphBuilder.feedbackRunRoute(nav: NavHostController) {
    composable(Routes.FEEDBACK_RUN) { entry ->
        val home = remember(entry) { nav.getBackStackEntry(Routes.HOME) }
        val crews: CrewViewModel = viewModel(home)
        Inset { FeedbackRunPage(crews, onBack = { nav.popBackStack(Routes.FEEDBACK_RUN, true) }) }
    }
}
