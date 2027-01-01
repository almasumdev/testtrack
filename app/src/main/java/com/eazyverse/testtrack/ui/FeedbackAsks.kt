package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquareOff
import com.composables.icons.lucide.MessageSquareText
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.findActivity
import com.eazyverse.testtrack.viewmodel.CrewExtrasViewModel
import com.eazyverse.testtrack.viewmodel.FeedbackStop

/*
 * What is asked before a feedback run: "Display over other apps" where it is missing, how it goes,
 * then Android's own screen sharing, always from a tap. See docs/design/feedback-run.
 */

/** Android's screen sharing ask for the apps in [extras]' job. Call it from a tap. */
@Composable
private fun rememberFeedbackConsent(extras: CrewExtrasViewModel): () -> Unit {
    val context = LocalContext.current
    return rememberCaptureConsent(
        onGranted = { code, data -> extras.startRun(context.findActivity(), code, data) },
        onRefused = { extras.cancelFeedback() },
    )
}

/**
 * Starts a run over the apps it is given, one or many, from the tap itself. With the steps hidden
 * and nothing else to ask it is Android's ask at once; otherwise [FeedbackAsks] shows what is left. An
 * app with no feedback box goes another way, so its steps are always shown.
 */
@Composable
internal fun rememberFeedbackStart(extras: CrewExtrasViewModel): (List<FeedbackStop>) -> Unit {
    val context = LocalContext.current
    val consent = rememberFeedbackConsent(extras)
    return { stops ->
        if (stops.isNotEmpty()) {
            val straight = extras.stepsHidden && !extras.needsOverlay(context) && stops.none { it.noBox }
            extras.askFeedbackRun(stops, asking = !straight)
            if (straight) consent()
        }
    }
}

/** The asks [rememberFeedbackStart] raises. Once on every page that starts a run. */
@Composable
internal fun FeedbackAsks(extras: CrewExtrasViewModel) {
    val context = LocalContext.current
    val consent = rememberFeedbackConsent(extras)
    val pickPicture =
        rememberImagePicker { uri ->
            if (uri != null) extras.pick(uri) else extras.cancelFeedback()
        }
    val job = extras.feedbackFor?.takeIf { it.asking } ?: return
    var overlayMissing by remember(job) { mutableStateOf(extras.needsOverlay(context)) }
    // Back from Android's setting: the steps come next, so there is a tap for screen sharing to start from.
    LifecycleResumeEffect(job) {
        overlayMissing = extras.needsOverlay(context)
        onPauseOrDispose {}
    }
    if (overlayMissing) {
        OverlayPermissionDialog(onOpen = { openOverlayPage(context) }, onDismiss = { extras.cancelFeedback() })
        return
    }
    val single = job.stops.size == 1
    FeedbackSteps(
        single = single,
        noBox = job.stops.any { it.noBox },
        onStart = { hide ->
            if (hide) extras.hideSteps()
            consent()
        },
        onDismiss = { extras.cancelFeedback() },
        onSaved =
            if (single) {
                {
                    extras.askFeedbackRun(job.stops, asking = false)
                    pickPicture()
                }
            } else {
                null
            },
    )
}

/** How it goes, step by step, with the one line on where the pictures go. */
@Composable
internal fun FeedbackSteps(
    /** One app only, so nothing opens after its picture. */
    single: Boolean,
    /** True when "Don't show again" was ticked. */
    onStart: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    /** One app's feedback with a picture already on the phone. */
    onSaved: (() -> Unit)? = null,
    /** One app Play has no feedback box for: the picture is of its page. */
    noBox: Boolean = false,
) {
    var hide by remember { mutableStateOf(false) }
    Ask(
        title = tr(if (noBox) R.string.frun_box_title else R.string.cpage_feedback_title),
        icon = if (noBox) Lucide.MessageSquareOff else Lucide.MessageSquareText,
        note = tr(R.string.frun_steps_sends),
        confirm = tr(R.string.cpage_feedback_start),
        dismiss = tr(R.string.cpage_not_now),
        onConfirm = { onStart(hide) },
        onDismiss = onDismiss,
        alt = onSaved?.let { tr(R.string.cpage_feedback_use_saved) },
        onAlt = { onSaved?.invoke() },
    ) {
        val steps =
            if (noBox) {
                listOf(R.string.frun_box_step_open, R.string.frun_box_step_scroll, R.string.frun_step_camera_one)
            } else {
                listOf(
                    R.string.cpage_feedback_step_start,
                    R.string.frun_step_write,
                    R.string.frun_step_post,
                    if (single) R.string.frun_step_camera_one else R.string.frun_step_camera,
                )
            }
        DialogSteps(steps.map { AnnotatedString(tr(it)) })
        if (!noBox) AskCheck(tr(R.string.cpage_feedback_hide), hide) { hide = it }
    }
}
