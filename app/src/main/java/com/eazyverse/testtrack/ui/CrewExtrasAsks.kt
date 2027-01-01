package com.eazyverse.testtrack.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquareText
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.findActivity
import com.eazyverse.testtrack.viewmodel.CrewExtrasViewModel

/*
 * The crew's acts beyond opening apps, wired once for the tab and for a crew's page: the owner's
 * Update and Down tonight, and a member's private feedback on Play with its picture. The rules are
 * docs/crew.md's; the server holds them, and this only asks, explains and sends.
 */

/** The new crew actions, added to [base]: what [crewActions] hands every row. */
@Composable
internal fun withCrewExtras(
    vm: CrewViewModel,
    base: CrewActions,
): CrewActions {
    val context = LocalContext.current
    val membership = rememberMembership()
    val extras: CrewExtrasViewModel = viewModel()
    val pickPicture =
        rememberImagePicker { uri ->
            if (uri != null) extras.pick(uri) else extras.cancelFeedback()
        }
    // Hidden ask: Write goes straight to Android's own, from the tap itself, never from a state change.
    val askCapture =
        rememberCaptureConsent(
            onGranted = { code, data -> extras.startCapture(context.findActivity(), code, data) },
            onRefused = { extras.cancelFeedback() },
        )
    return CrewActions(
        onOpen = base.onOpen,
        onOpenAll = base.onOpenAll,
        onOpenAllInOrder = base.onOpenAllInOrder,
        onInstall = base.onInstall,
        onReport = base.onReport,
        onLeave = base.onLeave,
        onTakeSeat = base.onTakeSeat,
        seatBusy = base.seatBusy,
        onVote = base.onVote,
        isInstalled = base.isInstalled,
        onMembers = base.onMembers,
        busySeat = base.busySeat,
        onPickPicture = base.onPickPicture,
        sendingPicture = base.sendingPicture,
        waitingPicture = base.waitingPicture,
        latePicture = base.latePicture,
        picturesStuck = base.picturesStuck,
        onRetryPictures = base.onRetryPictures,
        localVersion = { pkg -> vm.copyOf(context, pkg).takeIf { it.installed }?.versionCode },
        fromPlay = { pkg -> vm.copyOf(context, pkg).let { !it.installed || it.fromPlay } },
        sideloaded = { pkg -> vm.copyOf(context, pkg).sideloaded },
        onUpdateApp = { app ->
            membership.requireToInstall(context, app.packageName, app.testerGroup) { openOnPlay(context, app.packageName) }
        },
        onFeedback = { app ->
            membership.requireToInstall(context, app.packageName, app.testerGroup) {
                if (extras.askHidden) {
                    extras.askFeedback(app.id, app.label, app.packageName, asking = false)
                    askCapture()
                } else {
                    extras.askFeedback(app.id, app.label, app.packageName)
                }
            }
        },
        feedbackUpload = { id -> extras.upload(id) },
        onRetryFeedback = { app -> extras.retryFeedback(context.applicationContext, app.id) },
        onPickFeedback = { app ->
            extras.askFeedback(app.id, app.label, app.packageName, asking = false)
            pickPicture()
        },
        onTellUpdate = { seat ->
            val why = extras.updateBlocked(context, seat.packageName, seat.versionCode)
            if (why != null) {
                extras.explain = why
            } else {
                extras.tellUpdate(context.findActivity(), seat.id, seat.packageName) { vm.load(context) }
            }
        },
        onMarkDown = { seat -> extras.confirmDown = seat.id },
        updateBlocked = { seat -> extras.updateBlocked(context, seat.packageName, seat.versionCode)?.let { tr(it) } },
        localVersionName = { pkg -> extras.copy(context, pkg).versionName },
        telling = extras.working == CrewExtrasViewModel.Work.UPDATE,
        marking = extras.working == CrewExtrasViewModel.Work.DOWN,
        onAppeal = { seat -> extras.askAppeal(seat.id, seat.appName) },
        onEditSignIn = extras::editSignIn,
        onUninstall = { pkg -> uninstall(context, pkg) },
        onLeaveVolunteer = base.onLeaveVolunteer,
        onFindCrew = base.onFindCrew,
        privateLine = base.privateLine,
        onPrivateTesters = base.onPrivateTesters,
        onWithdrawReport = base.onWithdrawReport,
    )
}

/** The asks those actions raise. Shown wherever [CrewDialogsHost] is. */
@Composable
internal fun CrewExtrasAsks(vm: CrewViewModel) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val extras: CrewExtrasViewModel = viewModel()
    val pickPicture =
        rememberImagePicker { uri ->
            if (uri != null) extras.pick(uri) else extras.cancelFeedback()
        }

    // Back from Play with the camera's picture: it opens in the editor to be checked, then goes up.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val watcher = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) extras.takeCaptured(activity) }
        owner.lifecycle.addObserver(watcher)
        onDispose { owner.lifecycle.removeObserver(watcher) }
    }

    // A sent picture's tile stays as sent until a crew list shows that seat with its feedback in.
    val sentSeats = extras.sentSeats()
    LaunchedEffect(vm.crews, sentSeats) {
        val seats = vm.crews.flatMap { it.apps + it.optional + it.left }
        extras.clearSentUploads(seats.filter { it.feedbackSent }.mapTo(HashSet()) { it.id })
    }
    // Its feedback has landed: the crews are read again, by the screen and not by the upload.
    LaunchedEffect(Unit) { extras.landed.collect { vm.load(context.applicationContext) } }

    val askCapture =
        rememberCaptureConsent(
            onGranted = { code, data -> extras.startCapture(activity, code, data) },
            onRefused = { extras.cancelFeedback() },
        )

    extras.feedbackFor?.takeIf { !it.capturing && it.asking }?.let { job ->
        var hide by remember { mutableStateOf(false) }
        Ask(
            title = tr(R.string.cpage_feedback_title),
            icon = Lucide.MessageSquareText,
            note = tr(R.string.cpage_feedback_note),
            confirm = tr(R.string.cpage_feedback_start),
            dismiss = tr(R.string.cpage_not_now),
            onConfirm = {
                if (hide) extras.hideAsk()
                askCapture()
            },
            onDismiss = { extras.cancelFeedback() },
            alt = tr(R.string.cpage_feedback_use_saved),
            onAlt = {
                extras.askFeedback(job.seatId, job.label, job.packageName, asking = false)
                pickPicture()
            },
        ) {
            DialogSteps(
                listOf(
                    tr(R.string.cpage_feedback_step_start),
                    tr(R.string.cpage_feedback_step_write),
                    tr(R.string.cpage_feedback_step_camera),
                ).map { AnnotatedString(it) },
            )
            AskCheck(tr(R.string.cpage_feedback_hide), hide) { hide = it }
        }
    }

    extras.editing?.let { picture ->
        ProofPictureEditor(
            picture,
            onKeep = { edited -> extras.sendEdited(context.applicationContext, edited) },
            onClose = { extras.closeEditor() },
            primaryLabel = tr(R.string.cpage_send),
            failText = tr(R.string.cpage_feedback_edit_failed),
        )
    }

    extras.explain?.let { why ->
        Ask(
            title = tr(R.string.cpage_update_blocked_title),
            icon = Lucide.TriangleAlert,
            tone = Tone.WARN,
            body = tr(why),
            confirm = tr(R.string.cpage_ok),
            dismiss = null,
            onConfirm = { extras.explain = null },
            onDismiss = { extras.explain = null },
        )
    }

    extras.appealFor?.let { (seatId, appName) ->
        AppealSheet(
            appName = appName,
            busy = extras.busy,
            error = extras.appealError,
            onSend = { text, sent -> extras.appeal(seatId, text, reload = { vm.load(context) }, sent = sent) },
            onDismiss = { extras.closeAppeal() },
        )
    }

    SeatSignInHost(extras, vm)

    extras.confirmDown?.let { seatId ->
        Ask(
            title = tr(R.string.cpage_down_title),
            body = tr(R.string.cpage_down_body, CrewRules.DOWN_NIGHTS),
            confirm = tr(R.string.cpage_down_confirm),
            dismiss = tr(R.string.cpage_down_keep),
            onConfirm = {
                extras.confirmDown = null
                extras.markDown(seatId) { vm.load(context) }
            },
            onDismiss = { extras.confirmDown = null },
        )
    }
}

/**
 * Android's own "uninstall this app?" for one package. TestTrack removes nothing by itself: the
 * phone asks, and the person says yes or no.
 */
internal fun uninstall(
    context: Context,
    packageName: String,
): Boolean =
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess

/**
 * The owner's appeal, in their own words: once per app, read by the team. It closes only once
 * the server has it; a failure is said under the words, which stay for another try.
 */
@Composable
internal fun AppealSheet(
    appName: String,
    busy: Boolean,
    /** The words and how to close the sheet once they are in. */
    onSend: (String, () -> Unit) -> Unit,
    onDismiss: () -> Unit,
    error: String? = null,
) {
    var text by rememberSaveable { mutableStateOf("") }
    PickerSheet(
        title = tr(R.string.cpage_appeal_title, appName),
        subtitle = tr(R.string.cpage_appeal_subtitle),
        onDismiss = onDismiss,
        footer = { close ->
            Primary(tr(R.string.cpage_send), busy = busy, enabled = text.isNotBlank()) { onSend(text.trim()) { close {} } }
        },
    ) {
        // Room for the label, which sits on the box's top line.
        Spacer(Modifier.height(6.dp))
        OutlinedField(
            value = text,
            onValueChange = { text = it.take(CrewRules.APPEAL_MAX) },
            label = tr(R.string.cpage_appeal_field),
            singleLine = false,
            minLines = 3,
            maxLines = 6,
            maxLength = CrewRules.APPEAL_MAX,
            error = error,
        )
    }
}
