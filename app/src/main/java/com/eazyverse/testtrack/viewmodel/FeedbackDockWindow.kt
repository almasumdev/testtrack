package com.eazyverse.testtrack.viewmodel

import android.content.Context
import androidx.compose.runtime.Composable
import com.eazyverse.testtrack.data.FeedbackStore
import com.eazyverse.testtrack.ui.FeedbackDockActions
import com.eazyverse.testtrack.ui.FeedbackDockContent
import com.eazyverse.testtrack.ui.theme.TestTrackTheme

/**
 * The feedback run's control in its floating window ([DockFloat]), over Google Play. It has a spot of
 * its own, and its camera stays where it is when the last picture comes to stand on top of it or goes.
 */
internal class FeedbackDockWindow(
    private val context: Context,
) {
    private val float: DockFloat =
        DockFloat(
            context,
            name = "feedback_dock_add_view",
            kept = { FeedbackStore.spot(context, it) },
            keep = { FeedbackStore.keepSpot(context, it) },
            steady = true,
        ) { TestTrackTheme { Control() } }

    /** A tap that moves the run on leaves the small control behind. */
    private val actions =
        FeedbackDockActions(
            onToggle = { float.toggle() },
            onTake = closing(FeedbackRun::take),
            onTakeAgain = closing(FeedbackRun::takeAgain),
            onLeaveAgain = closing(FeedbackRun::leaveAgain),
            onReopen = closing(FeedbackRun::reopen),
            onStop = FeedbackRun::stop,
            onDrag = { float.drag(it) },
            onDragEnd = { float.drop() },
        )

    private fun closing(act: () -> Unit): () -> Unit =
        {
            float.close()
            act()
        }

    @Composable
    private fun Control() {
        val shown = FeedbackRun.state ?: return
        FeedbackDockContent(
            state = shown,
            upright = float.spot.edge.upright,
            open = float.open,
            actions = actions,
            onSizes = float::measured,
            onSettled = float::settle,
            places = float::places,
        )
    }

    /** Puts the control up. False when the window was refused, and nothing is left behind. */
    fun show(): Boolean = float.show()

    /** Out of sight for the picture, and back. */
    fun hideForPicture(hidden: Boolean) = float.outOfSight(hidden)

    fun hide() = float.hide()

    /** The app speaks another language: a control that is up is made again in it. */
    fun languageChanged() = float.languageChanged()
}
