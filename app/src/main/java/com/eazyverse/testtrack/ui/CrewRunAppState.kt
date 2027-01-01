package com.eazyverse.testtrack.ui

import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CloudUpload
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquareText
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.viewmodel.FeedbackUpload

/** What a tile's button does. The tile goes by this, never by the button's words. */
internal enum class RunAction(
    private val labelRes: Int,
) {
    INSTALL(R.string.common_install),
    UPDATE(R.string.run_action_update),
    OPEN(R.string.common_open),
    UNINSTALL(R.string.run_action_uninstall),
    WITHDRAW(R.string.run_action_withdraw),
    RETRY(R.string.common_retry),
    WRITE(R.string.run_action_write),
    ADD_SCREENSHOT(R.string.run_action_add_screenshot),
    ;

    val label: String get() = tr(labelRes)
}

internal data class CrewRunAppState(
    val text: String,
    val icon: ImageVector,
    val tone: Tone = Tone.QUIET,
    val does: RunAction? = null,
    val run: () -> Unit = {},
    val feedbackAction: Boolean = false,
    val explanation: String? = null,
    val alternate: String? = null,
    val runAlternate: () -> Unit = {},
    /** The action is busy with something already under way, such as a picture going up. */
    val busy: Boolean = false,
    /** What doing it comes to, under [text]: the band then stands out, with a filled button. */
    val note: String? = null,
) {
    /** The button's words, or null with no button. */
    val action: String? get() = does?.label
}

/** Installation and upload facts stay on the phone; obligations still come from the server. */
internal fun crewRunAppState(
    app: CrewApp,
    seat: CrewSeat,
    kind: CrewRunAppKind,
    actions: CrewActions,
    canReport: Boolean = true,
): CrewRunAppState {
    val installed = actions.isInstalled(app.packageName)
    val notPlay = installed && actions.sideloaded(app.packageName)
    val old = installed && olderHere(app, actions)
    return when {
        kind == CrewRunAppKind.LEFT ->
            CrewRunAppState(
                tr(R.string.run_tile_left),
                Lucide.LogOut.mirrored(),
                does = if (outLongEnough(app.outAt)) RunAction.UNINSTALL else null,
                run = { actions.onUninstall(app.packageName) },
                explanation = tr(R.string.run_tile_left_why),
            )
        app.reported ->
            CrewRunAppState(
                tr(
                    when {
                        !installed -> R.string.run_tile_reported_not_installed
                        notPlay -> R.string.run_tile_reported_needs_play
                        old -> R.string.run_tile_reported_needs_update
                        else -> R.string.run_tile_reported_tonight
                    },
                ),
                Lucide.Flag,
                Tone.WARN,
                // Opening a reported app counts for nothing tonight, so the way back to testing it
                // is to take the report back. Install and Update still come first when they apply;
                // the row's sheet offers Withdraw then.
                does =
                    when {
                        !installed || notPlay -> RunAction.INSTALL
                        old -> RunAction.UPDATE
                        canReport -> RunAction.WITHDRAW
                        else -> null
                    },
                run = {
                    when {
                        !installed || notPlay -> actions.onInstall(seat)
                        old -> actions.onUpdateApp(app)
                        else -> actions.onWithdrawReport(seat)
                    }
                },
            )
        // It would not install on an earlier night either, and a report lets off one night only.
        !installed && app.reportedEarlier && canReport ->
            CrewRunAppState(
                tr(R.string.run_tile_reported_before),
                Lucide.Download,
                does = RunAction.INSTALL,
                run = { actions.onInstall(seat) },
                explanation = tr(R.string.run_tile_reported_before_why),
            )
        !installed || notPlay ->
            CrewRunAppState(
                tr(if (notPlay) R.string.run_tile_play_required else R.string.run_tile_not_installed),
                Lucide.Download,
                does = RunAction.INSTALL,
                run = { actions.onInstall(seat) },
                explanation = if (notPlay) tr(R.string.run_tile_outside_play) else null,
            )
        old ->
            CrewRunAppState(
                tr(if (app.updateRequired) R.string.run_tile_update_required else R.string.run_tile_update_available),
                Lucide.RefreshCw,
                Tone.WARN,
                does = RunAction.UPDATE,
                run = { actions.onUpdateApp(app) },
                explanation = updateLine(app, app.owner),
                alternate = if (app.updateRequired) null else tr(R.string.common_open),
                runAlternate = { actions.onOpen(app) },
            )
        actions.sendingPicture(app) -> {
            val late = actions.latePicture(app.id)
            val failed = actions.picturesStuck != null
            CrewRunAppState(
                tr(
                    when {
                        late -> R.string.run_tile_upload_waiting
                        failed -> R.string.run_tile_upload_failed
                        else -> R.string.run_tile_uploading_shot
                    },
                ),
                Lucide.CloudUpload,
                if (late || failed) Tone.WARN else Tone.QUIET,
                does = if (late || failed) RunAction.RETRY else null,
                run = actions.onRetryPictures,
                explanation =
                    when {
                        late -> tr(R.string.run_tile_upload_late_why)
                        failed ->
                            tr(
                                R.string.common_join_sentences,
                                tr(R.string.run_tile_upload_failed_why),
                                actions.picturesStuck.orEmpty(),
                            )
                        else -> tr(R.string.run_tile_upload_going_why)
                    },
            )
        }
        app.pictureDue ->
            CrewRunAppState(
                tr(R.string.run_tile_shot_needed),
                Lucide.Image,
                Tone.WARN,
                RunAction.ADD_SCREENSHOT,
                { actions.onOpen(app) },
                explanation = tr(R.string.run_shot_saved_why),
            )
        app.done -> CrewRunAppState(tr(R.string.run_tile_opened), Lucide.CircleCheck, Tone.OK)
        // An open of it is refused until the feedback is in, also of one that is optional tonight.
        app.feedbackLate -> lateFeedbackState(app, actions.feedbackUpload(app.id), actions)
        kind == CrewRunAppKind.OPTIONAL ->
            CrewRunAppState(tr(R.string.run_tile_optional), Lucide.Moon, does = RunAction.OPEN, run = { actions.onOpen(app) })
        else -> CrewRunAppState(tr(R.string.run_tile_ready), Lucide.Moon, does = RunAction.OPEN, run = { actions.onOpen(app) })
    }
}

/** The late private feedback's band: Write, or the picture going up, or Retry when it did not go. */
private fun lateFeedbackState(
    app: CrewApp,
    upload: FeedbackUpload?,
    actions: CrewActions,
): CrewRunAppState =
    when {
        upload == null ->
            CrewRunAppState(
                tr(R.string.night_tile_need),
                Lucide.MessageSquareText,
                Tone.WARN,
                RunAction.WRITE,
                { actions.onFeedback(app) },
                feedbackAction = true,
                note = tr(R.string.night_tile_need_why),
            )
        upload.sent -> CrewRunAppState(tr(R.string.run_tile_feedback_sent), Lucide.CircleCheck, Tone.OK, feedbackAction = true)
        upload.failed ->
            CrewRunAppState(
                tr(R.string.run_tile_picture_not_sent),
                Lucide.TriangleAlert,
                Tone.WARN,
                RunAction.RETRY,
                { actions.onRetryFeedback(app) },
                feedbackAction = true,
                note = tr(R.string.night_tile_saved),
            )
        else -> CrewRunAppState(tr(R.string.night_feedback_going), Lucide.CloudUpload, feedbackAction = true)
    }
