package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.InstalledApps
import com.eazyverse.testtrack.data.ProofStore
import com.eazyverse.testtrack.data.ReviewCaptureService
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.VersionIn
import com.eazyverse.testtrack.net.appeal
import com.eazyverse.testtrack.net.changeSignIn
import com.eazyverse.testtrack.net.markDown
import com.eazyverse.testtrack.net.tellUpdate
import com.eazyverse.testtrack.ui.CrewSeat
import com.eazyverse.testtrack.ui.Snacks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

/**
 * The crew's own acts beyond opening apps, as docs/crew.md decides them.
 *
 * The owner telling the crew about an update, read off the copy Play put on their own phone;
 * the owner marking their app down for a night; and a member's private feedback on Play for an
 * app, with its picture taken by the review camera over Play, or picked from the phone. Each
 * says what happened in a snack and has the Crew page read the crews again.
 */
class CrewExtrasViewModel : ViewModel() {
    var busy by mutableStateOf(false)
        private set

    /** Which of the owner's two sends is under way, so its own button shows the spinner. */
    var working by mutableStateOf<Work?>(null)
        private set

    enum class Work { UPDATE, DOWN }

    /** Why the owner's Update cannot be tapped yet, said when they tap it anyway. */
    @get:StringRes
    var explain by mutableStateOf<Int?>(null)

    /** The seat waiting on its owner's yes to being marked down tonight. */
    var confirmDown by mutableStateOf<String?>(null)

    /** The taken-out seat its owner is writing an appeal for, with its app's name. */
    var appealFor by mutableStateOf<Pair<String, String>?>(null)

    /** Why the appeal did not reach the team, said in its sheet, which stays open with the words. */
    var appealError by mutableStateOf<String?>(null)
        private set

    /** The sign-in its owner is changing. Kept here only, never in saved state: a turn of the phone keeps it, the disk never has it. */
    var signIn by mutableStateOf<SeatSignInEdit?>(null)
        private set

    /** The app a member is sending Play feedback for, from its first ask to its picture landing. */
    var feedbackFor by mutableStateOf<FeedbackJob?>(null)
        private set

    /** The picture open in the editor, before it is sent. */
    var editing by mutableStateOf<Uri?>(null)
        private set

    /** The camera's own file behind [editing], gone once the edited copy is sent or given up. */
    private var raw: File? = null

    /** The picture being sent, waiting for another try or sent for this seat: [CrewFeedbackUploads] keeps it past this page. */
    fun upload(seatId: String): FeedbackUpload? = CrewFeedbackUploads.of(seatId)

    /** The seats with a sent picture. */
    fun sentSeats(): Set<String> = CrewFeedbackUploads.sentSeats()

    /** Takes away the sent pictures whose seat the crews now show with its feedback. */
    fun clearSentUploads(landed: Set<String>) = CrewFeedbackUploads.clearSent(landed)

    /** Ticks when a picture's feedback has landed: the crews are read again. */
    val landed get() = CrewFeedbackUploads.landed

    /** "Don't show again" was ticked on the private feedback ask: Write goes straight to Android's own ask. */
    val askHidden get() = Session.feedbackTipHidden

    fun hideAsk() = Session.hideFeedbackTip()

    data class FeedbackJob(
        val seatId: String,
        val label: String,
        val packageName: String,
        /** Instructions asked and agreed; the camera is up over Play now. */
        val capturing: Boolean = false,
        /** Shown how it goes first; false when they chose to pick a picture from the phone. */
        val asking: Boolean = true,
    )

    /** The copy on this phone, as the server will judge it. */
    data class Copy(
        val installed: Boolean,
        val fromPlay: Boolean,
        val versionCode: Long,
        val versionName: String,
        /** Known to be from somewhere else; false while the source is still being read. */
        val sideloaded: Boolean,
    )

    /** Read while drawing, so from the cache. */
    fun copy(
        context: Context,
        packageName: String,
    ): Copy = copyFrom(InstalledApps.cachedInfo(context, packageName))

    private fun copyFrom(info: InstalledApps.Info) =
        Copy(info.installed, info.fromPlay, info.versionCode, info.versionName.orEmpty(), info.sideloaded)

    /**
     * Why the owner's Update cannot be sent yet, or null when it can: their own copy must have
     * come from Play, and be newer than the version the crew already has. With none told yet,
     * any Play copy is allowed, as the server judges it; the first tap sets the version.
     */
    fun updateBlocked(
        context: Context,
        packageName: String,
        crewHas: Long?,
    ): Int? {
        val mine = copy(context, packageName)
        return when {
            !mine.installed -> R.string.cpage_update_not_installed
            mine.sideloaded -> R.string.cpage_update_sideloaded
            crewHas != null && mine.versionCode <= crewHas -> R.string.cpage_update_not_newer
            else -> null
        }
    }

    fun tellUpdate(
        activity: Activity,
        seatId: String,
        packageName: String,
        reload: () -> Unit,
    ) = act(reload, work = Work.UPDATE) {
        val mine = copyFrom(InstalledApps.read(activity, packageName))
        Api.tellUpdate(seatId, VersionIn(mine.versionCode, mine.versionName, if (mine.fromPlay) PLAY else ""))
        tr(R.string.cpage_update_told)
    }

    fun markDown(
        seatId: String,
        reload: () -> Unit,
    ) = act(reload, work = Work.DOWN) {
        Api.markDown(seatId)
        null
    }

    fun askAppeal(
        seatId: String,
        appName: String,
    ) {
        appealError = null
        appealFor = seatId to appName
    }

    fun closeAppeal() {
        appealFor = null
        appealError = null
    }

    /**
     * The owner asks, once, to get their taken-out app back into its run. The sheet closes
     * ([sent]) only once the server has it; offline or refused, it stays open with what they wrote.
     */
    fun appeal(
        seatId: String,
        text: String,
        reload: () -> Unit,
        sent: () -> Unit,
    ) = act(reload, failed = { appealError = it }) {
        appealError = null
        Api.appeal(seatId, text)
        sent()
        null
    }

    fun editSignIn(seat: CrewSeat) {
        signIn = SeatSignInEdit(seat)
    }

    fun closeSignIn() {
        signIn = null
    }

    /**
     * The owner's changed sign-in goes to the crew. [changed] gets the seat and its note as the
     * server has it now, then [reload] runs. The sheet closes only once it is in; offline or
     * refused, it stays open with what they typed.
     */
    fun saveSignIn(
        changed: (seatId: String, notes: String, left: Int?) -> Unit,
        reload: () -> Unit,
    ) {
        val edit = signIn ?: return
        if (!edit.canSave) return
        act(
            reload,
            failed = {
                edit.error = it
                // Perhaps changed too often today on another phone: the page says so once read again.
                reload()
            },
        ) {
            edit.error = null
            val seat = Api.changeSignIn(edit.seat.id, edit.draft.notes)
            changed(seat.id, seat.notes, seat.signInChangesLeft)
            edit.saved = true
            tr(R.string.seat_signin_edit_saved)
        }
    }

    /** Ask about the feedback, then the camera and Play once they have read how it goes. */
    fun askFeedback(
        seatId: String,
        label: String,
        packageName: String,
        asking: Boolean = true,
    ) {
        feedbackFor = FeedbackJob(seatId, label, packageName, asking = asking)
    }

    fun cancelFeedback() {
        feedbackFor = null
    }

    /** Screen sharing said yes: the camera button over Play, and the app's Play page under it. */
    fun startCapture(
        activity: Activity,
        code: Int,
        data: Intent,
    ) {
        val job = feedbackFor ?: return
        feedbackFor = job.copy(capturing = true)
        ReviewCaptureService.start(activity, code, data, crew = true)
        runCatching {
            activity.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${job.packageName}"))
                    .setPackage(PLAY),
            )
        }
    }

    /**
     * Back in TestTrack: the camera's picture, if it took one, opens in the editor to be checked.
     * Back without one, the camera and Android's sharing chip go, as the review page does it, so a
     * later tap cannot send whatever is on screen then as this app's feedback.
     */
    fun takeCaptured(activity: Activity) {
        val job = feedbackFor ?: return
        val file = ReviewCaptureService.crewProof.value
        if (file == null) {
            if (job.capturing && ReviewCaptureService.running.value == ReviewCaptureService.State.WAITING) {
                ReviewCaptureService.cancel(activity)
                feedbackFor = null
            }
            return
        }
        ReviewCaptureService.takeCrewProof()
        raw = file
        editing = Uri.fromFile(file)
    }

    /** A picture of the feedback picked from the phone instead: it opens in the editor too. */
    fun pick(uri: Uri) {
        if (feedbackFor == null) return
        editing = uri
    }

    /**
     * The checked picture is sent in the background by [CrewFeedbackUploads]: its tile says so, other
     * crew acts stay free, and leaving this page does not stop it.
     */
    fun sendEdited(
        context: Context,
        uri: Uri,
    ) {
        val job = feedbackFor ?: return
        if (!CrewFeedbackUploads.send(context, job.seatId, job.label, uri)) Snacks.info(tr(R.string.cpage_feedback_already))
        editing = null
        feedbackFor = null
        dropRaw()
    }

    /** Another try at a picture that could not be sent, from the copy kept on the phone. */
    fun retryFeedback(
        context: Context,
        seatId: String,
    ) = CrewFeedbackUploads.retry(context, seatId)

    /**
     * The editor closed. After Send, [editing] is already empty and nothing is undone; closed with
     * the picture still open, the feedback is given up and the raw capture dropped.
     */
    fun closeEditor() {
        if (editing == null) return
        editing = null
        feedbackFor = null
        dropRaw()
    }

    private fun dropRaw() {
        raw?.let {
            it.delete()
            ProofStore.release(it)
        }
        raw = null
    }

    private fun act(
        reload: () -> Unit,
        /** Where a failure is said instead of a snack, such as inside the sheet that asked. */
        failed: ((String) -> Unit)? = null,
        work: Work? = null,
        block: suspend () -> String?,
    ) {
        if (busy) return
        busy = true
        working = work
        viewModelScope.launch {
            try {
                block()?.let { Snacks.done(it) }
                reload()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                (failed ?: { Snacks.error(it) })(e.message)
            } catch (_: Exception) {
                if (failed != null) {
                    failed(Snacks.OFFLINE_LINE)
                } else {
                    Snacks.offline { act(reload, null, work, block) }
                }
            } finally {
                busy = false
                working = null
            }
        }
    }

    private companion object {
        const val PLAY = "com.android.vending"
    }
}
