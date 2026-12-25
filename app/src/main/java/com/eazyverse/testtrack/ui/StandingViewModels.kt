package com.eazyverse.testtrack.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.serverText
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiProfile
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.BoardRow
import com.eazyverse.testtrack.net.MeIn
import com.eazyverse.testtrack.net.ProfileCache
import com.eazyverse.testtrack.viewmodel.LiveReload
import com.eazyverse.testtrack.viewmodel.ProfileUpload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * The three read-only tabs.
 *
 * Each does one thing: fetch, hold what came back, and say whether it is still waiting or has
 * given up. None of them computes anything, which is why there is no arithmetic here to test:
 * the figures are the server's and the screens draw them.
 *
 * Two flags rather than one, and the split is the point. "Offline" used to mean both "we could
 * not reach the server" and "nobody is signed in", which was harmless while every endpoint needed
 * a token and both meant an empty screen. The board now answers without one, so conflating them
 * would tell somebody to check their connection while the server was answering perfectly well.
 *
 * The loading and offline pair is repeated rather than shared, because a base class that only
 * removes six lines each is a class somebody has to read before they can read the six.
 */

class RanksViewModel : ViewModel() {
    var rows by mutableStateOf<List<BoardRow>>(emptyList())
        private set

    /** Null for a reader with no account, which is what the server sends back for a stranger. */
    var mine by mutableStateOf<BoardRow?>(null)
        private set

    /*
     * The weighting the server sends is not held here any more.
     *
     * It was read by a card at the top of the board explaining the arithmetic, which is a
     * reference page pretending to be a leaderboard. Nothing reads it now, and a view model
     * holding a value for nobody is a value that drifts.
     */

    var loading by mutableStateOf(true)
        private set

    /**
     * A refresh somebody asked for by pulling, as opposed to one the screen started by itself.
     *
     * Separate from [loading] because the indicator is bound to this one. Arriving on the tab and
     * coming back to it both reload, and playing the gesture's own arc for a pull nobody made is
     * the spinner claiming somebody asked.
     */
    var pulling by mutableStateOf(false)
        private set

    var offline by mutableStateOf(false)
        private set

    // Points move when a review is approved or a refused one is decided, and on your own channel. Crew
    // visits move them too and are not announced one by one, so the minute covers those.
    private val live =
        LiveReload("ranks", viewModelScope, every = 60_000) {
            it.channel.startsWith("user:") ||
                it.type == "post.changed" ||
                it.type == "dispute.changed"
        }

    fun startLive(context: Context) = live.start { load(context) }

    fun stopLive() = live.stop()

    // The kept board, only without a connection; online it shimmers until the server answers. Only
    // one with people on it: an empty one waits for the server, since "nobody yet" is a claim about
    // now and could be wrong by the next frame.
    // Read off the main thread, and dropped if the server has answered in the meantime.
    private suspend fun seedFromPhone(afterFailure: Boolean = false) {
        val kept = withContext(Dispatchers.IO) { Api.lastBoard(afterFailure) }
        if (answered) return
        kept?.takeIf { it.rows.isNotEmpty() }?.let {
            rows = it.rows.map(::worded)
            mine = it.mine?.let(::worded)
            loading = false
        }
    }

    init {
        viewModelScope.launch { seedFromPhone() }
    }

    /** The newest load, so an older answer or failure arriving late cannot overwrite the board or the flag. */
    private var loads = 0
    private var answered = false

    /**
     * The board, signed in or not.
     *
     * No session check before the call. A stranger gets the same rows and no row of their own,
     * which is the honest answer and the reason to show them a board at all: it is the only
     * evidence on the whole screen that there are people in here doing the work.
     */
    fun load(
        context: Context,
        fromPull: Boolean = false,
    ) {
        val thisLoad = ++loads
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            if (fromPull) pulling = true
            try {
                // The board is public: a session that cannot be made must not stop it.
                ApiAuth.ensureIfPossible(context)
                val answer = Api.board()
                if (thisLoad != loads) return@launch
                answered = true
                rows = answer.rows.map(::worded)
                mine = answer.mine?.let(::worded)
                offline = false
            } catch (_: ApiError) {
                // A 401 here is no longer the ordinary signed-out case, so it is a real fault.
                if (thisLoad == loads) offline = true
            } catch (e: Exception) {
                if (thisLoad != loads) return@launch
                offline = true
                // No connection and nothing shown yet: the kept board stands in. Not for a server fault.
                if (e is java.io.IOException && rows.isEmpty()) seedFromPhone(afterFailure = true)
            } finally {
                loading = false
                // Long enough for the arc to be a thing that happened rather than a flicker. Only
                // on a pull: nothing else here shows an indicator worth holding.
                if (fromPull) {
                    holdShimmer(startedAt)
                    pulling = false
                }
            }
        }
    }
}

class MeViewModel : ViewModel() {
    var profile by mutableStateOf<ApiProfile?>(null)
        private set

    var loading by mutableStateOf(true)
        private set

    var offline by mutableStateOf(false)
        private set

    var signedOut by mutableStateOf(false)
        private set

    var busy by mutableStateOf(false)
        private set

    var message by mutableStateOf<String?>(null)
        private set

    fun clearMessage() {
        message = null
    }

    // Everything on the record is the server's: points, opens, reviews, crews. Anything said on
    // your own channel (tix, a counted open, a review accepted, your seat) can move one of them.
    private val live = LiveReload("me", viewModelScope) { it.channel.startsWith("user:") }

    fun startLive(context: Context) {
        if (!signedOut) live.start { load(context) }
    }

    fun stopLive() = live.stop()

    /**
     * Change the name, and the face if a new one was chosen.
     *
     * The photo, already cropped square, goes to TestTrack first because the second call needs the
     * URL it is kept at. Leaving the photo alone sends back what is already there, since the
     * endpoint takes both fields and a missing one would read as "clear it". Whatever goes wrong
     * lands in [message], which the dialog shows: it used to land there and be shown nowhere.
     */
    fun save(
        context: Context,
        name: String,
        photo: Bitmap?,
        onDone: () -> Unit,
    ) {
        if (busy) return
        busy = true
        message = null
        viewModelScope.launch {
            try {
                val generation = ApiSession.generation
                val ref = if (photo == null) profile?.photoUrl.orEmpty() else ProfileUpload.photo(photo)
                val me = Api.updateMe(MeIn(displayName = name.trim(), photoRef = ref))
                // A load already on its way was asked before the change and would put the old name back.
                loads++
                // The page and the kept copy take the change now; the reload below fills in the rest.
                profile?.copy(displayName = me.displayName, photoUrl = me.photoUrl)?.let {
                    profile = it
                    ProfileCache.keep(it, generation)
                }
                load(context)
                onDone()
            } catch (e: ApiError) {
                message = e.message
            } catch (_: Exception) {
                message = tr(R.string.you_edit_unreachable)
            } finally {
                busy = false
            }
        }
    }

    // The kept profile, shown at once whether online or not, and replaced quietly when the server
    // answers. Only with nothing kept (the first sign-in) does the page shimmer. See [ProfileCache].
    // Read off the main thread; dropped if a load or save came meanwhile, as it is then older than the page.
    private suspend fun seedFromPhone() {
        val at = loads
        val kept = withContext(Dispatchers.IO) { ProfileCache.read() }
        if (at != loads || profile != null) return
        kept?.let {
            profile = it
            loading = false
        }
    }

    init {
        viewModelScope.launch { seedFromPhone() }
    }

    /** Which load is the latest: an older answer, or one from before a save, is dropped. */
    private var loads = 0

    fun load(context: Context) {
        val mine = ++loads
        viewModelScope.launch {
            try {
                if (!ApiAuth.ensure(context)) {
                    if (mine != loads) return@launch
                    // Nothing of the last account stays in memory for the next one to see.
                    signedOut = true
                    profile = null
                    return@launch
                }
                if (mine != loads) return@launch
                signedOut = false
                // Signed in on this page just now: whatever is kept for the account shows first.
                if (profile == null) seedFromPhone()
                if (mine != loads) return@launch
                val generation = ApiSession.generation
                val fresh = Api.profile()
                // Signed out or switched while it was on its way: it is not this account's. Or a
                // newer load or a save came after it: what it says is older than the page.
                if (generation != ApiSession.generation || mine != loads) return@launch
                profile = fresh
                ProfileCache.keep(fresh, generation)
                offline = false
            } catch (e: ApiError) {
                if (mine != loads) return@launch
                if (e.isAuth) {
                    signedOut = true
                    profile = null
                } else {
                    offline = true
                }
            } catch (_: Exception) {
                if (mine != loads) return@launch
                // The kept profile, if any, is already showing. Nothing kept: the offline robot.
                offline = true
            } finally {
                if (mine == loads) loading = false
            }
        }
    }
}

/** A board row with a name the server gave (a developer, a deleted account) in the phone's words. */
private fun worded(row: BoardRow) = row.copy(name = serverText(row.name, row.nameKey))
