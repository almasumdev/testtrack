package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.FeedbackStore
import com.eazyverse.testtrack.data.InstalledApps
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.domain.FeedbackCandidate
import com.eazyverse.testtrack.domain.feedbackRunOrder
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.VersionIn
import com.eazyverse.testtrack.net.appeal
import com.eazyverse.testtrack.net.changeSignIn
import com.eazyverse.testtrack.net.markDown
import com.eazyverse.testtrack.net.tellUpdate
import com.eazyverse.testtrack.ui.Crew
import com.eazyverse.testtrack.ui.CrewPhase
import com.eazyverse.testtrack.ui.CrewSeat
import com.eazyverse.testtrack.ui.SeatState
import com.eazyverse.testtrack.ui.Snacks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * The crew's own acts beyond opening apps, as docs/crew.md decides them.
 *
 * The owner telling the crew about an update, read off the copy Play put on their own phone;
 * the owner marking their app down for a night; and a member's private feedback on Play, for one
 * app or for all that still need it in one run ([FeedbackRun]), or with a picture picked from the
 * phone. The owner's acts say what happened in a snack and have the Crew page read the crews again.
 */
class CrewExtrasViewModel(
    application: Application,
) : AndroidViewModel(application) {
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

    /** The apps a member is about to send Play feedback for, from the ask to the start or the pick. */
    var feedbackFor by mutableStateOf<FeedbackJob?>(null)
        private set

    /** The picture being sent, waiting for another try or sent for this seat: [CrewFeedbackUploads] keeps it past this page. */
    fun upload(seatId: String): FeedbackUpload? = CrewFeedbackUploads.of(seatId)

    /** The seats with a sent picture. */
    fun sentSeats(): Set<String> = CrewFeedbackUploads.sentSeats()

    /** Takes away the sent pictures whose seat the crews now show with its feedback. */
    fun clearSentUploads(landed: Set<String>) = CrewFeedbackUploads.clearSent(landed)

    /** Ticks when a picture's feedback has landed: the crews are read again. */
    val landed get() = CrewFeedbackUploads.landed

    /** "Don't show again" was ticked on the steps: Start goes straight to Android's own ask. */
    val stepsHidden get() = Session.feedbackStepsHidden

    fun hideSteps() = Session.hideFeedbackSteps()

    data class FeedbackJob(
        /** One app, or a crew's apps in the order the run goes through them. */
        val stops: List<FeedbackStop>,
        /** Shown how it goes first; false when the steps are hidden or a picture is being picked. */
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

    /**
     * The apps of [crew] that still need this member's feedback, in the order a run takes them: the
     * ones installed from Play whose picture is neither in nor on its way. None for a volunteer, and
     * none outside the member's own run.
     */
    fun feedbackStops(crew: Crew): List<FeedbackStop> {
        val member = crew.volunteer == null && crew.mine?.state == SeatState.CONFIRMED
        if (!member || crew.phase != CrewPhase.RUN || crew.nightsDone) return emptyList()
        val context = getApplication<Application>()
        val apps = crew.strip.filter { !it.out && !it.own }
        val candidates =
            apps.map { app ->
                val copy = copy(context, app.packageName)
                val going = upload(app.id)?.let { !it.failed } == true
                FeedbackCandidate(
                    app.id,
                    app.packageName,
                    app.feedbackDueDay,
                    sent = app.feedbackSent || going,
                    reported = app.reported,
                    installed = copy.installed,
                    sideloaded = copy.sideloaded,
                )
            }
        val byId = apps.associateBy { it.id }
        val icons = crew.seats.associate { it.id to it.icon }
        return feedbackRunOrder(candidates, FeedbackStore.stopped(context, Session.email, crew.id)).map { id ->
            val app = byId.getValue(id)
            FeedbackStop(id, crew.id, app.label, app.packageName, icons[id]?.takeIf { it.isNotBlank() })
        }
    }

    /** Ask about a run over [stops]; with [asking] off it goes straight to Android's own ask. */
    fun askFeedbackRun(
        stops: List<FeedbackStop>,
        asking: Boolean = true,
    ) {
        if (stops.isEmpty()) return
        feedbackFor = FeedbackJob(stops, asking)
    }

    /** One app on its own, from its tile: the same run with one stop. */
    fun askFeedback(
        seatId: String,
        label: String,
        packageName: String,
        asking: Boolean = true,
        crewId: String = "",
        iconUrl: String? = null,
        /** Play shows no feedback box for it: the picture is of its page, for the team to check. */
        noBox: Boolean = false,
    ) = askFeedbackRun(listOf(FeedbackStop(seatId, crewId, label, packageName, iconUrl, noBox)), asking)

    fun cancelFeedback() {
        feedbackFor = null
    }

    /** The camera and the run's control float over Play, which needs "Display over other apps" first. */
    fun needsOverlay(context: Context): Boolean = !Settings.canDrawOverlays(context)

    /** Screen sharing said yes: the run starts, with the app's Play page and the camera over it. */
    fun startRun(
        activity: Activity,
        code: Int,
        data: Intent,
    ) {
        val job = feedbackFor ?: return
        feedbackFor = null
        FeedbackRun.start(activity, job.stops, code, data)
    }

    /**
     * A picture of the feedback picked from the phone instead: it goes at once, sent in the
     * background by [CrewFeedbackUploads]. Its tile says so, and leaving the page does not stop it.
     */
    fun pick(uri: Uri) {
        val stop = feedbackFor?.stops?.firstOrNull() ?: return
        feedbackFor = null
        CrewFeedbackUploads.replace(getApplication(), stop.seatId, stop.label, uri, stop.noBox)
    }

    /** Another try at a picture that could not be sent, from the copy kept on the phone. */
    fun retryFeedback(
        context: Context,
        seatId: String,
    ) = CrewFeedbackUploads.retry(context, seatId)

    /** Another try at every one that could not be sent. */
    fun retryAllFeedback(context: Context) = CrewFeedbackUploads.retryAll(context)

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
