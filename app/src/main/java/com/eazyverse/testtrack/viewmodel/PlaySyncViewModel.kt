package com.eazyverse.testtrack.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.SyncField
import com.eazyverse.testtrack.domain.SyncLook
import com.eazyverse.testtrack.domain.SyncSheet
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.ApiApp
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.ui.Snack
import com.eazyverse.testtrack.ui.Snacks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

private const val SAVED_CHECKING = "play_sync_checking"
private const val SAVED_ASKED = "play_sync_asked"
private const val SAVED_ACCOUNT = "play_sync_account"
private const val SAVED_SHEET = "play_sync_sheet"

/** A check older than this is not asked again after the process died: nobody waits for it any more. */
private const val CHECK_KEEPS_MS = 120_000L

/** What a look came back with, kept until the app is in front to hear it. [refused] or [look], never both. */
class SyncAnswer internal constructor(
    val appId: String,
    internal val look: SyncLook? = null,
    internal val refused: Exception? = null,
)

/** An app's page that a snack's button leads to, and what to open there. */
data class SyncPlace(
    val appId: String,
    val opens: SyncOpens,
)

enum class SyncOpens { CHANGES, MARK_LIVE }

/** Something the rest of the app has to show. */
sealed interface SyncNews {
    /** The server changed the app. */
    data class Saved(
        val app: ApiApp,
    ) : SyncNews

    /** What the phone shows of the app is out of date: it is gone, or not verified any more. */
    data object Stale : SyncNews
}

/**
 * Sync with Play: one look at Play at a time, whose answer is waited for wherever the owner goes.
 *
 * One per activity, above every page, so a rotation or a page left does not lose the wait. The page
 * says when it is in front with nothing over it ([pageShown]); the host over all pages hands over
 * the answer once the app is in front ([deliver]), follows [goTo] and passes on [news]. A look the
 * system ended with the process is asked again ([resume]), and an open sheet comes back with its ticks.
 */
class PlaySyncViewModel internal constructor(
    private val port: PlaySyncPort,
    private val saved: SavedStateHandle = SavedStateHandle(),
    private val injected: CoroutineScope? = null,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val scope: CoroutineScope get() = injected ?: viewModelScope

    private var checkingState by mutableStateOf(saved.get<String>(SAVED_CHECKING))

    /** The app Play is being asked about, until its answer has been said. */
    var checking: String?
        get() = checkingState
        private set(value) {
            checkingState = value
            saved[SAVED_CHECKING] = value
        }

    private var sheetState by mutableStateOf(kept(saved))

    /** The changes to choose from, seen or not. */
    var sheet: SyncSheet?
        get() = sheetState
        private set(value) {
            sheetState = value
            saved[SAVED_SHEET] = value?.takeIf { it.open }?.let { Json.encodeToString(it) }
        }

    /** Waiting for [deliver]. */
    var answer by mutableStateOf<SyncAnswer?>(null)
        private set

    var goTo by mutableStateOf<SyncPlace?>(null)
        private set

    var news by mutableStateOf<SyncNews?>(null)
        private set

    /** The steps for adding the testers group, opened by "How to fix". */
    var howTo by mutableStateOf(false)
        private set

    /** The app whose page is in front with nothing over it. */
    var front by mutableStateOf<String?>(null)
        private set

    /** Nothing else can be asked or saved while this is. */
    val busy: Boolean get() = checking != null || sheet?.saving == true

    /** [appId] is being asked about, or being saved behind a closed sheet: its icon shows it. */
    fun working(appId: String): Boolean = checking == appId || sheet?.let { it.appId == appId && it.saving && !it.open } == true

    /** Whose look and sheet these are. */
    private var account: String?
        get() = saved[SAVED_ACCOUNT]
        set(value) {
            saved[SAVED_ACCOUNT] = value
        }

    private var job: Job? = null

    /** The sheet is on screen, so what follows it waits until it has gone. */
    private var sheetUp = false
    private var afterSheet: Snack? = null

    // ------------------------------------------------------------------------------ the look

    /**
     * Ask Play about [appId]. A second tap, or another app before this one is answered, asks nothing.
     * Changes found before and not dealt with yet open instead: their snack may be long gone.
     */
    fun check(appId: String) {
        if (busy) return
        val waiting = sheet?.takeIf { it.appId == appId && account == port.account }
        if (waiting != null) {
            sheet = waiting.copy(open = true)
            Snacks.dismiss(PLAY_SYNC_KEY)
            return
        }
        sheet = null
        account = port.account
        saved[SAVED_ASKED] = now()
        ask(appId)
    }

    /** A look the last process did not live to hear: asked again, unless that was too long ago. */
    fun resume() {
        val appId = checking ?: return
        if (job != null || answer != null) return
        val age = saved.get<Long>(SAVED_ASKED)?.let { now() - it }
        if (age != null && age in 0..CHECK_KEEPS_MS) ask(appId) else checking = null
    }

    private fun ask(appId: String) {
        checking = appId
        goTo = null
        Snacks.show(checkingPlay())
        job =
            scope.launch {
                val said =
                    try {
                        SyncAnswer(appId, look = port.look(appId))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        SyncAnswer(appId, refused = e)
                    }
                if (stillTheirs()) answer = said
            }
    }

    /** The app is in front: say what Play answered, or open its changes when that page is there for it. */
    fun deliver() {
        val said = answer ?: return
        answer = null
        checking = null
        job = null
        val look = said.look
        if (look != null) {
            offer(said.appId, look)
        } else {
            val error = said.refused ?: return
            if (error is ApiError && error.endsSync) news = SyncNews.Stale
            Snacks.show(refusal(said.appId, error))
        }
    }

    private fun refusal(
        appId: String,
        error: Exception,
    ) = lookRefused(error, onRetry = { check(appId) }, onHowTo = { howTo = true })

    private fun offer(
        appId: String,
        look: SyncLook,
    ) {
        if (look.changes.isEmpty()) {
            Snacks.show(nothingNew(appId, look))
            return
        }
        val here = front == appId
        sheet = SyncSheet(appId, look.changes, nowPublic = look.nowPublic, open = here)
        if (here) Snacks.dismiss(PLAY_SYNC_KEY) else Snacks.show(playHasChanges { goTo = SyncPlace(appId, SyncOpens.CHANGES) })
    }

    private fun nothingNew(
        appId: String,
        look: SyncLook,
    ) = if (look.nowPublic) publicNow { markLive(appId) } else upToDate()

    private fun markLive(appId: String) {
        goTo = SyncPlace(appId, SyncOpens.MARK_LIVE)
    }

    // ------------------------------------------------------------------------------ the sheet

    fun toggle(field: SyncField) {
        sheet = sheet?.toggled(field)
    }

    /** Update, Keep mine and Try again: write what is ticked, and remember the rest as the owner's own. */
    fun save() {
        val asked = sheet?.takeUnless { it.saving } ?: return
        val now = asked.copy(saving = true, problem = null, renewed = false)
        sheet = now
        scope.launch { send(now, lookAgain = true) }
    }

    private suspend fun send(
        asked: SyncSheet,
        lookAgain: Boolean,
    ) {
        val app =
            try {
                port.save(asked.appId, asked.fields, asked.kept)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!stillWanted(asked)) return
                if (lookAgain && e is ApiError && e.code == "sync_expired") renew(asked) else notSaved(asked.appId, e)
                return
            }
        if (!stillWanted(asked)) return
        news = SyncNews.Saved(app)
        finish(
            when {
                asked.nowPublic -> publicNow(updated = !asked.keepsAll) { markLive(asked.appId) }
                else -> synced(keptAll = asked.keepsAll)
            },
        )
    }

    /** The server let go of its look, so it is asked for a new one, once. The same changes are saved as chosen. */
    private suspend fun renew(asked: SyncSheet) {
        val look =
            try {
                port.look(asked.appId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!stillWanted(asked)) return
                if (e is ApiError) finish(refusal(asked.appId, e)) else notSaved(asked.appId, e)
                return
            }
        if (!stillWanted(asked)) return
        when {
            look.changes.isEmpty() -> finish(nothingNew(asked.appId, look))
            look.changes == asked.changes -> send(asked.copy(nowPublic = look.nowPublic), lookAgain = false)
            // Play has changed since: what was chosen was chosen over other words, so it is asked again.
            else -> {
                sheet = sheet?.renewed(look)
                if (sheet?.open == false) Snacks.show(playHasChanges { goTo = SyncPlace(asked.appId, SyncOpens.CHANGES) })
            }
        }
    }

    private fun notSaved(
        appId: String,
        error: Exception,
    ) {
        if (error is ApiError && (error.endsSync || error.code == "sync_expired")) {
            if (error.endsSync) news = SyncNews.Stale
            finish(syncFailed(error.message))
            return
        }
        val why = if (error is ApiError) error.message else tr(R.string.sync_not_saved)
        val now = sheet?.copy(saving = false, problem = why) ?: return
        sheet = now
        if (!now.open) Snacks.show(syncFailed(why) { if (sheet?.appId == appId) save() })
    }

    /** The sheet's work is over: it goes, and then [snack] is said. */
    private fun finish(snack: Snack) {
        val up = sheetUp && sheet?.open == true
        sheet = null
        if (up) afterSheet = snack else Snacks.show(snack)
    }

    /** Swiped away or tapped outside. Nothing is sent; a save on its way runs on, and says how it went. */
    fun close() {
        val now = sheet ?: return
        when {
            now.saving -> sheet = now.copy(open = false)
            now.nowPublic -> finish(publicNow { markLive(now.appId) })
            else -> sheet = null
        }
    }

    /** The sheet came on screen, or has left it. */
    fun sheetShown(shown: Boolean) {
        sheetUp = shown
        if (shown) return
        afterSheet?.let(Snacks::show)
        afterSheet = null
    }

    // ------------------------------------------------------------------------------ the pages

    /** [appId]'s page is in front, or something covers it or it has gone. */
    fun pageShown(
        appId: String,
        clear: Boolean,
    ) {
        if (clear) {
            front = appId
        } else if (front == appId) {
            front = null
        }
    }

    /** The page [goTo] named is in front. What it has to open itself is the answer. */
    fun arrived(place: SyncPlace) {
        if (goTo != place) return
        goTo = null
        if (place.opens == SyncOpens.CHANGES) sheet = sheet?.takeIf { it.appId == place.appId }?.copy(open = true) ?: sheet
    }

    fun newsHeard(heard: SyncNews) {
        if (news == heard) news = null
    }

    fun howToClosed() {
        howTo = false
    }

    /** Somebody else is signed in, or nobody: the look and the sheet were the last account's. */
    fun accountSeen() {
        if ((checking != null || sheet != null) && account != port.account) forget()
    }

    /** [appId] was deleted here: its look is nobody's business now. */
    fun forget(appId: String) {
        if (checking == appId || sheet?.appId == appId) forget()
    }

    private fun stillTheirs(): Boolean {
        if (account == port.account) return true
        forget()
        return false
    }

    /** A save's answer still has its sheet: not another account's, and the app not deleted meanwhile. */
    private fun stillWanted(asked: SyncSheet): Boolean = stillTheirs() && sheet?.appId == asked.appId

    private fun forget() {
        val running = job
        job = null
        checking = null
        answer = null
        sheet = null
        goTo = null
        afterSheet = null
        Snacks.dismiss(PLAY_SYNC_KEY)
        running?.cancel()
    }

    private companion object {
        /** The sheet as the last process left it. A save cut off with it may have landed; saving it again is harmless. */
        fun kept(saved: SavedStateHandle): SyncSheet? =
            saved.get<String>(SAVED_SHEET)?.let { text ->
                runCatching { Json.decodeFromString<SyncSheet>(text) }.getOrNull()?.copy(saving = false)
            }
    }
}
