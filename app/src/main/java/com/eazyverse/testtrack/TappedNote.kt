package com.eazyverse.testtrack

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavHostController
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.domain.TapTarget
import com.eazyverse.testtrack.domain.tapTarget
import com.eazyverse.testtrack.ui.CrewPhase
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.FeedTab
import com.eazyverse.testtrack.ui.FeedViewModel
import com.eazyverse.testtrack.viewmodel.TopCardViewModel
import com.eazyverse.testtrack.viewmodel.VolunteerSetupViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Opened again from Recents, Android hands back the intent of a note that was already followed. */
internal val Intent.fromRecents: Boolean get() = flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0

/** What a tapped notification asks for: a tab, each true until the shell has switched to it, or more. */
class TappedNote {
    val crew = mutableStateOf(false)
    val circle = mutableStateOf(false)

    /** Where a tapped push from our server leads, until [OpenNoteOnTap] has taken the reader there. */
    val target = mutableStateOf<TapTarget?>(null)

    fun read(intent: Intent?) {
        if (intent == null || intent.fromRecents) return
        if (intent.getBooleanExtra(EXTRA_OPEN_CREW, false)) crew.value = true
        if (intent.getBooleanExtra(EXTRA_OPEN_CIRCLE, false)) circle.value = true
        tapTarget(
            intent.getStringExtra(EXTRA_NOTE_KIND),
            intent.getStringExtra(EXTRA_NOTE_REF),
            intent.getStringExtra(EXTRA_NOTE_SEAT),
            intent.getStringExtra(EXTRA_NOTE_EVENT),
            intent.getStringExtra(EXTRA_NOTE_SETUP),
        )?.let { target.value = it }
        intent.removeExtra(EXTRA_NOTE_KIND)
        intent.removeExtra(EXTRA_NOTE_REF)
        intent.removeExtra(EXTRA_NOTE_SEAT)
        intent.removeExtra(EXTRA_NOTE_EVENT)
        intent.removeExtra(EXTRA_NOTE_SETUP)
    }

    /** A page still waited for when the screen is rotated is kept; one already opened is not. */
    fun save(state: Bundle) {
        (target.value as? TapTarget.CrewTab)?.let {
            state.putString(STATE_CREW, it.crewId)
            state.putString(STATE_SEAT, it.seatId)
        }
        (target.value as? TapTarget.Setup)?.let {
            state.putString(STATE_SETUP_CREW, it.crewId)
            state.putString(STATE_SETUP, it.setupId)
        }
        (target.value as? TapTarget.Review)?.let { state.putString(STATE_REVIEW, it.reviewId) }
        if (target.value == TapTarget.CrewRun) state.putBoolean(STATE_RUN, true)
    }

    fun restore(state: Bundle) {
        state.getString(STATE_CREW)?.let { target.value = TapTarget.CrewTab(it, state.getString(STATE_SEAT)) }
        state.getString(STATE_SETUP_CREW)?.let { target.value = TapTarget.Setup(it, state.getString(STATE_SETUP)) }
        state.getString(STATE_REVIEW)?.let { target.value = TapTarget.Review(it) }
        if (state.getBoolean(STATE_RUN)) target.value = TapTarget.CrewRun
    }

    companion object {
        private const val STATE_CREW = "tappedCrew"
        private const val STATE_SEAT = "tappedSeat"
        private const val STATE_REVIEW = "tappedReview"
        private const val STATE_RUN = "tappedRun"
        private const val STATE_SETUP_CREW = "tappedSetupCrew"
        private const val STATE_SETUP = "tappedSetup"

        /** The longest a review waits for Circle to be the tab behind it. */
        internal const val TAB_MS = 1_000L

        /** A push from our server was tapped: what it is about, and the id of the thing. */
        const val EXTRA_NOTE_KIND = "noteKind"
        const val EXTRA_NOTE_REF = "noteRef"

        /** The one app of the crew it is about, by its seat. */
        const val EXTRA_NOTE_SEAT = "noteSeat"

        /** What happened to it, and the volunteer setup it is about where the server names one. */
        const val EXTRA_NOTE_EVENT = "noteEvent"
        const val EXTRA_NOTE_SETUP = "noteSetup"

        /** A crew notification was tapped: open the Crew tab. */
        const val EXTRA_OPEN_CREW = "openCrew"

        /** A feedback notification was tapped: open the Circle tab. */
        const val EXTRA_OPEN_CIRCLE = "openCircle"
    }
}

/** Circle is a tab of home, so a page open over it closes to show it. */
@Composable
internal fun OpenCircleOnTap(
    nav: NavHostController,
    note: TappedNote,
) = LaunchedEffect(note.circle.value) {
    if (note.circle.value) nav.popBackStack(Routes.HOME, false)
}

/** A tapped push from our server: back to home, then on to what it is about. */
@Composable
internal fun OpenNoteOnTap(
    nav: NavHostController,
    note: TappedNote,
) {
    val context = LocalContext.current
    val target = note.target.value
    LaunchedEffect(target) {
        if (target == null) return@LaunchedEffect
        // No home behind the intro: nothing to open it over.
        val home = runCatching { nav.getBackStackEntry(Routes.HOME) }.getOrNull() ?: return@LaunchedEffect
        nav.popBackStack(Routes.HOME, false)
        when (target) {
            is TapTarget.Review -> openReview(nav, ViewModelProvider(home)[FeedViewModel::class.java], note, context, target.reviewId)
            TapTarget.Notice -> {
                ViewModelProvider(context.findActivity() as ComponentActivity)[TopCardViewModel::class.java].expectNotice()
                // The card is on Circle's Feedback, not on the reader's own two lists.
                ViewModelProvider(home)[FeedViewModel::class.java].show(FeedTab.FEEDBACK)
                note.circle.value = true
            }
            is TapTarget.Setup -> {
                note.crew.value = true
                ViewModelProvider(home)[CrewViewModel::class.java].showTab(CrewPhase.OPEN)
                val id = target.setupId ?: ViewModelProvider(home)[VolunteerSetupViewModel::class.java].idIn(target.crewId)
                if (id != null) nav.push(Routes.volunteerSetup(id))
            }
            TapTarget.Invites -> if (Session.signedIn) nav.push(Routes.INVITES)
            TapTarget.CrewRun -> {
                note.crew.value = true
                ViewModelProvider(home)[CrewViewModel::class.java].showTab(CrewPhase.RUN)
            }
            is TapTarget.CrewTab -> {
                note.crew.value = true
                val id = target.crewId
                if (id != null) {
                    // The Crew tab's own model, so the page opens with the crew already there.
                    val crews = ViewModelProvider(home)[CrewViewModel::class.java]
                    if (crews.crews.none { it.id == id }) {
                        crews.load(context)
                        snapshotFlow { crews.reloading }.first { !it }
                    }
                    // A crew they are no longer in has no page to show: the Crew tab it is.
                    if (crews.crews.any { it.id == id }) nav.push(Routes.crew(id, target.seatId))
                }
            }
        }
        // Last: clearing it ends this effect.
        note.target.value = null
    }
}

/** Circle, and over it the page of [reviewId]. One that is not theirs any more has no page: Circle it is. */
private suspend fun openReview(
    nav: NavHostController,
    feed: FeedViewModel,
    note: TappedNote,
    context: Context,
    reviewId: String,
) {
    // Circle first and waited for: asking for it closes whatever is over home, this page too.
    note.circle.value = true
    withTimeoutOrNull(TappedNote.TAB_MS) { snapshotFlow { note.circle.value }.first { !it } }
    note.circle.value = false
    if (feed.mine.none { it.id == reviewId }) {
        feed.load(context)
        val load = feed.loadsStarted
        snapshotFlow { feed.loadsFinished }.first { it >= load }
    }
    feed.mine.firstOrNull { it.id == reviewId }?.let { nav.push(Routes.review(Json.encodeToString(feed.postFor(it)))) }
}
