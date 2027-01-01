package com.eazyverse.testtrack.viewmodel

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.AppIconData
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.domain.CHECKS_PAUSED
import com.eazyverse.testtrack.domain.serverText
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiApp
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.AppEditIn
import com.eazyverse.testtrack.net.AppsOut
import com.eazyverse.testtrack.net.Decided
import com.eazyverse.testtrack.net.IconIn
import com.eazyverse.testtrack.net.deleteApp
import com.eazyverse.testtrack.net.editApp
import com.eazyverse.testtrack.net.goLive
import com.eazyverse.testtrack.net.setAppIcon
import com.eazyverse.testtrack.net.verifyApp
import com.eazyverse.testtrack.ui.AppCrewStatus
import com.eazyverse.testtrack.ui.AppEntry
import com.eazyverse.testtrack.ui.AppFeedbackStatus
import com.eazyverse.testtrack.ui.CrewRules
import com.eazyverse.testtrack.ui.MyAppsChanged
import com.eazyverse.testtrack.ui.SeatBoxStore
import com.eazyverse.testtrack.ui.SeatBoxes
import com.eazyverse.testtrack.ui.SeatFacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime

/**
 * My apps: every app added, where each is with crews and feedback, and the two things done to an
 * app itself, going live and being deleted.
 *
 * One model for the tab, an app's page and the pickers on Crew and Circle, borrowed from the home
 * screen's entry, so all of them show the same list and a change anywhere is seen everywhere.
 */
class AppsViewModel : ViewModel() {
    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set

    var loading by mutableStateOf(true)
        private set

    var offline by mutableStateOf(false)
        private set

    /**
     * A read of the list is under way, first or not. A page waiting on an app it does not have
     * shows it loading while this is set, rather than saying the app is gone.
     */
    var reading by mutableStateOf(false)
        private set

    /** The phone's kept list was read and there is no app in it. */
    private var keptNone by mutableStateOf(false)

    /**
     * Whether a sheet can list the apps now: they are here, or the phone or the server has said there
     * are none, or the read has failed. Until then it would open empty and change under the reader.
     */
    val known: Boolean get() = apps.isNotEmpty() || keptNone || !loading

    /** Nobody is signed in. Not a fault, and not the same thing as being unable to reach us. */
    var signedOut by mutableStateOf(false)
        private set

    /** The account the server last answered the list for, and when ([monotonicMs]). */
    var answeredFor by mutableStateOf<String?>(null)
        private set
    var answeredAt = 0L
        private set

    /** The app an action is running on, so its page can show it busy. */
    var acting by mutableStateOf<String?>(null)
        private set

    /** Which action that is, so the page shows it on the row or the icon it came from. */
    var actingOn by mutableStateOf<AppAction?>(null)
        private set

    /** Why the last action on an app did not happen, said on its page. */
    var actionError by mutableStateOf<String?>(null)
        private set

    /** The server's key for [actionError]; blank where it sent none. */
    var actionErrorKey by mutableStateOf("")
        private set

    fun clearActionError() {
        actionError = null
        actionErrorKey = ""
    }

    fun byId(id: String): AppEntry? = apps.firstOrNull { it.id == id }

    /** What the server says about each app beyond its entry: the boxes, the last check, why it can't go in. */
    var facts by mutableStateOf<Map<String, SeatFacts>>(emptyMap())
        private set

    /** The boxes kept on the phone, for a server that does not keep them yet. */
    private var stored by mutableStateOf<Map<String, SeatBoxes>>(emptyMap())

    /** Boxes just ticked here, shown at once; dropped once the server has them. */
    private var ticked by mutableStateOf<Map<String, SeatBoxes>>(emptyMap())

    /** Checks of Play that refused, this run, in epoch milliseconds, for an app whose server does not say. */
    var failedChecks by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    /**
     * The two boxes for [app]: just ticked here, else the server's, else the phone's. Both unticked
     * until somebody says otherwise.
     */
    fun boxes(app: AppEntry): SeatBoxes = ticked[app.id] ?: facts[app.id]?.boxes ?: stored[app.pkg] ?: SeatBoxes()

    /** Read what the phone keeps; once, and cheap. */
    fun attach(context: Context) {
        if (stored.isEmpty()) stored = SeatBoxStore.all(context.applicationContext)
    }

    /**
     * Keep the two boxes for [app]. On the phone first, so they hold with no connection or an older
     * server; then sent to the server, which is what a seat is checked against.
     */
    fun setBoxes(
        context: Context,
        app: AppEntry,
        next: SeatBoxes,
    ) {
        val appContext = context.applicationContext
        SeatBoxStore.write(appContext, app.pkg, next)
        stored = stored + (app.pkg to next)
        ticked = ticked + (app.id to next)
        viewModelScope.launch {
            try {
                ApiAuth.ensure(appContext)
                val row = Api.editApp(app.id, AppEditIn(allCountries = next.countries, allDevices = next.devices))
                val saved = row.toSeatFacts()
                // The server has them now: its updated row replaces ours and is the one shown from here.
                if (saved.boxes != null && ticked[app.id] == next) {
                    apps = apps.map { if (it.id == row.id) row.toEntry() else it }
                    facts = facts + (row.id to saved)
                    ticked = ticked - app.id
                }
            } catch (_: Exception) {
                // An older server has no such call, or there is no connection: the phone holds them,
                // and the seat's own refusal says so if the server needed them after all.
            }
        }
    }

    /** The server refused a seat for unticked boxes: show them unticked, so ticking sends them again. */
    fun clearBoxes(
        context: Context,
        app: AppEntry,
    ) {
        SeatBoxStore.write(context.applicationContext, app.pkg, SeatBoxes())
        stored = stored + (app.pkg to SeatBoxes())
        ticked = ticked + (app.id to SeatBoxes())
    }

    /**
     * An app the server has just answered with, shown before the list is read again: the page
     * opened for a newly added app otherwise found nothing and said it had been deleted.
     */
    fun put(app: AppEntry) {
        apps = listOf(app) + apps.filterNot { it.id == app.id }
    }

    /** The server's newer [app], from outside this model: in its place at once, then the list is read again. */
    fun land(
        context: Context,
        app: ApiApp,
    ) {
        apps = apps.map { if (it.id == app.id) app.toEntry() else it }
        facts = facts + (app.id to app.toSeatFacts())
        load(context)
    }

    // The crews your apps are in and your own channel: seats, reviews, tix and apps all say so there.
    private val live =
        LiveReload("apps", viewModelScope) { event ->
            // Chat messages do not change the list: only the other crew and user news does.
            !event.type.startsWith("chat.") && (event.channel.startsWith("crew:") || event.channel.startsWith("user:"))
        }

    fun startLive(context: Context) {
        if (!signedOut) live.start { load(context) }
    }

    fun stopLive() = live.stop()

    /** Whether the server has said what the list is, even if it said there is nothing in it. */
    private var answered = false

    /** The application context from the first load, for reading again on news from elsewhere. */
    private var context: Context? = null

    /** The account the last load was started for. */
    private var askedFor: String? = null

    /** Loads overlap (news, a return to the tab, an action); only the latest started may land. */
    private var loads = 0

    // Your kept apps, for a failed load: the offline copy, whatever its age. None kept waits for the
    // server rather than say so.
    // Read off the main thread; [load] is the load that failed, and a newer one or a sign-out since wins.
    private suspend fun seedFromPhone(
        load: Int,
        afterFailure: Boolean = false,
    ) {
        val stamp = KeptStamp.take()
        val kept = withContext(Dispatchers.IO) { Api.lastApps(afterFailure) }
        if (kept != null && load == loads && stamp.holds() && !answered && apps.isEmpty()) showKept(kept)
    }

    private fun showKept(kept: AppsOut) {
        if (kept.apps.isEmpty()) {
            keptNone = true
            return
        }
        apps = kept.apps.map(ApiApp::toEntry)
        facts = kept.apps.associate { app -> app.id to app.toSeatFacts() }
        loading = false
    }

    init {
        // The kept list is read off the main thread and drawn at once, online too, unless the server
        // has already answered (or an app was just put in): the fresh answer always wins.
        viewModelScope.launch {
            val stamp = KeptStamp.take()
            val kept = withContext(Dispatchers.IO) { Api.recentApps() }
            if (kept != null && stamp.holds() && !answered && apps.isEmpty()) showKept(kept)
        }
        // A review answered on the Check page: its app has one fewer to check, even if the reload fails.
        viewModelScope.launch { ReviewAnswered.events.collect { apps = apps.after(it) } }
        // An app added, put in a crew or up for feedback on another screen: read again.
        viewModelScope.launch { MyAppsChanged.events.collect { context?.let(::load) } }
    }

    /** Read ahead for the account signed in now, unless its list is here or on its way. */
    fun warm(context: Context) {
        val who = Session.email
        if (who == null || (who != answeredFor && !(reading && who == askedFor))) load(context)
    }

    fun load(context: Context) {
        this.context = context.applicationContext
        // Another account than the list is for: nothing of the one before is shown while it is read.
        if (answeredFor != null && answeredFor != Session.email) clearLists()
        askedFor = Session.email
        // Only before the first answer. An empty list is an answer too: shimmering again on every
        // live update or return to the tab made "Nothing added yet" flicker in and out.
        if (!answered) loading = true
        val load = ++loads
        reading = true
        viewModelScope.launch {
            try {
                if (!ApiAuth.ensure(context)) {
                    forgetAccount()
                    return@launch
                }
                signedOut = false
                val who = Session.email
                val answer = Api.apps()
                val read = answer.apps.map(ApiApp::toEntry)
                // An older answer landing after a newer one would bring back an app just deleted.
                if (load != loads) return@launch
                apps = read
                facts = answer.apps.associate { it.id to it.toSeatFacts() }
                answered = true
                answeredAt = monotonicMs()
                answeredFor = who
                live.channels(apps.mapNotNull { it.crew?.crewId }.map { "crew:$it" }.toSet())
                offline = false
            } catch (e: ApiError) {
                if (e.isAuth) forgetAccount() else offline = true
            } catch (e: Exception) {
                offline = true
                // No connection and nothing shown yet: the kept apps stand in. Not for a server fault.
                if (e is java.io.IOException && !answered && apps.isEmpty()) seedFromPhone(load, afterFailure = true)
            } finally {
                // An older one ending says nothing about the list still on its way.
                if (load == loads) {
                    loading = false
                    reading = false
                }
            }
        }
    }

    /** Nobody is signed in: the last account's apps, facts and ticked boxes go, so the next never sees them. */
    private fun forgetAccount() {
        signedOut = true
        clearLists()
        live.channels(emptySet())
    }

    private fun clearLists() {
        answeredFor = null
        answered = false
        keptNone = false
        apps = emptyList()
        facts = emptyMap()
        ticked = emptyMap()
    }

    /** Mark an app live once Play's public page shows it. From then on: feedback, never a crew. */
    fun goLive(
        context: Context,
        id: String,
    ) = act(context, id, AppAction.LIVE) { Api.goLive(id) }

    /**
     * Ask Play about an app now: an unverified one, or one to move to the current group. Play's
     * refusal says what is still missing.
     */
    fun verify(
        context: Context,
        id: String,
        onRefused: (ApiError) -> Unit = {},
        onDone: () -> Unit = {},
    ) = act(context, id, AppAction.VERIFY, onDone, onRefused) { Api.verifyApp(id) }

    fun delete(
        context: Context,
        id: String,
        onDone: () -> Unit,
    ) = act(context, id, AppAction.DELETE, onDone) { Api.deleteApp(id) }

    /** Give an app a picture its owner chose, cropped square. */
    fun iconFromPicture(
        context: Context,
        id: String,
        uri: Uri,
    ) = act(context, id, AppAction.ICON) {
        Api.setAppIcon(id, IconIn(readIcon { AppIconData.ofPicture(context.applicationContext, uri) }))
    }

    /** Set an app's name and its two descriptions, from the sheet on its page. [onDone] once saved. */
    fun saveDetails(
        context: Context,
        id: String,
        name: String,
        short: String,
        full: String,
        onDone: () -> Unit,
    ) = act(context, id, AppAction.DETAILS, onDone) {
        Api.editApp(id, AppEditIn(name = name, shortDescription = short, fullDescription = full))
    }

    private suspend fun readIcon(read: () -> AppIconData.Encoded?): String =
        withContext(Dispatchers.Default) { runCatching(read).getOrNull() }?.base64 ?: throw UnusablePicture()

    /** A picture that could not be read or made small enough. Said as that, not as a lost connection. */
    private class UnusablePicture : Exception()

    private fun act(
        context: Context,
        id: String,
        what: AppAction,
        onDone: () -> Unit = {},
        onRefused: (ApiError) -> Unit = {},
        call: suspend () -> Unit,
    ) {
        if (acting != null) return
        acting = id
        actingOn = what
        clearActionError()
        viewModelScope.launch {
            try {
                // A pair the server stopped taking is traded for a new one here, not refused.
                ApiAuth.ensure(context)
                call()
                if (what == AppAction.VERIFY) failedChecks = failedChecks - id
                onDone()
                load(context)
            } catch (e: ApiError) {
                actionErrorKey = e.key
                actionError = e.message
                onRefused(e)
                // Play was asked and said no: the sheet says when, even if the server does not keep it.
                // Paused checks asked nothing.
                if (what == AppAction.VERIFY && !e.isAuth && e.key != CHECKS_PAUSED) {
                    failedChecks = failedChecks + (id to System.currentTimeMillis())
                }
            } catch (_: UnusablePicture) {
                actionError = tr(R.string.apps_bad_picture)
            } catch (_: Exception) {
                actionError = tr(R.string.apps_unreachable)
            } finally {
                acting = null
                actingOn = null
            }
        }
    }
}

/** The things done to an app from its page, each shown busy where it was asked for. */
enum class AppAction { LIVE, VERIFY, DELETE, ICON, DETAILS }

/** The server's app, as the screens draw it. */
fun ApiApp.toEntry(): AppEntry =
    AppEntry(
        id = id,
        pkg = packageName,
        name = name,
        icon = icon,
        developer = developer,
        shortDescription = shortDescription,
        fullDescription = fullDescription,
        live = live,
        verifiedBy = verifiedBy,
        crew =
            crew?.let {
                AppCrewStatus(
                    it.state,
                    it.crewId,
                    it.crewName,
                    it.day,
                    it.runDays.takeIf { n ->
                        n > 0
                    } ?: CrewRules.RUN_DAYS,
                )
            },
        crewsDone = crewsDone,
        feedback = feedback?.let { AppFeedbackStatus(it.state, it.postId, it.done, it.bought, it.toCheck, it.unlisted) },
        reviewsReceived = reviewsReceived,
        canCrew = canCrew,
        canFeedback = canFeedback,
        canDelete = canDelete,
        whyNotDelete = serverText(whyNotDelete, whyNotDeleteKey, whyNotDeleteArgs),
        testerGroup = testerGroup,
    )

/** What the server says about an app beyond its entry: its boxes, its last check, and why it can't go in. */
fun ApiApp.toSeatFacts(): SeatFacts =
    SeatFacts(
        boxes = if (allCountries != null || allDevices != null) SeatBoxes(allCountries == true, allDevices == true) else null,
        checkedAt = lastCheckAt?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() },
        checkedOk = lastCheckOk,
        blockReason = crewBlockReason,
        blockCrew = crewBlockCrew,
    )

/** The apps with one fewer to check on the app [decided] was waiting on. */
internal fun List<AppEntry>.after(decided: Decided): List<AppEntry> =
    map { app ->
        val feedback = app.feedback
        if (feedback == null || decided.waitingPackage.isBlank() || app.pkg != decided.waitingPackage) {
            app
        } else {
            app.copy(feedback = feedback.copy(toCheck = (feedback.toCheck - 1).coerceAtLeast(0)))
        }
    }
