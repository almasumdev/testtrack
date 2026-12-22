package com.eazyverse.testtrack.viewmodel

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.HeaderSnapshot
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * What the header shows, on every screen.
 *
 * The first inhabitant of `viewmodel/`, which is where the rest of them are going. Everything in
 * `ui/` is barred from reaching the network, and until now every view model sat in `ui/` and did
 * exactly that: forty three of those are written down in the architecture baseline as work owed.
 * A new one had a choice of joining that queue or starting the package that empties it.
 *
 * Held by the shell rather than by a screen, because the header outlives all five tabs. A model
 * per screen would mean five requests for the same two numbers and five chances for them to
 * disagree about the balance somebody is looking at.
 */
class HudViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val restored =
        run {
            ApiSession.load(application)
            // Drawn online too: the kept header is what the server last said, and the answer that
            // follows replaces it. Display only, nothing here is trusted as the balance.
            ApiSession.cachedHeader(account())
        }

    /** Restored synchronously before the first frame from the kept header, then replaced by the server. */
    var level by mutableStateOf<Int?>(restored?.level)
        private set

    var intoLevel by mutableStateOf(restored?.intoLevel ?: 0)
        private set

    /** How wide the current level is. Never drawn as a denominator until it is known to be above zero. */
    var forNext by mutableStateOf(restored?.forNext ?: 0)
        private set

    var tix by mutableStateOf(restored?.tix ?: 0)
        private set

    /** Nobody is signed in, so there is no level and no balance to show. */
    var signedOut by mutableStateOf(!ApiSession.signedIn && FirebaseAuth.getInstance().currentUser == null)
        private set

    /**
     * The crew filling right now, for somebody who has not signed in.
     *
     * The header would otherwise be a ring with no progress in it, which answers nothing and asks
     * nothing. This is the one true thing a stranger can be told, and it happens to be the only
     * question they have: whether anybody is actually in here. Null when no crew is filling, and
     * then the header says nothing rather than inventing something.
     */
    var openCrew by mutableStateOf<String?>(null)
        private set

    var openTaken by mutableStateOf(0)
        private set

    var openSeats by mutableStateOf(0)
        private set

    /**
     * Read it again.
     *
     * Called on every resume rather than once, because tix move while somebody is inside another
     * app being tested, and coming back to a stale balance is the screen telling them their last
     * ten seconds did not count.
     */
    private var loadJob: Job? = null

    // When the last read finished well, so a tab change a moment after another read is not a third.
    private var lastLoadedAt = 0L

    init {
        viewModelScope.launch {
            ApiSession.signedInState.collect { signedIn ->
                signedOut = !signedIn && FirebaseAuth.getInstance().currentUser == null
                // Signing in or out is a new account to read for: never answered by the old one's dedupe.
                loadJob?.cancel()
                lastLoadedAt = 0L
                if (!signedIn) {
                    level = null
                    intoLevel = 0
                    forNext = 0
                    tix = 0
                }
            }
        }
    }

    /*
     * Level, exp and tix are only ever the server's arithmetic; nothing on the phone moves them.
     * So the header listens for the three things that do: a balance moving (earned, spent,
     * refunded, paid out by a sweep or a decision), an app open being counted, and a review being
     * accepted. Any of them, and it reads itself again, which is what plays the tix count up.
     */
    private val live =
        LiveReload("hud", viewModelScope) { it.channel.startsWith("user:") && it.type in MOVES }

    /** While the app is in front: the header is on every screen, so it listens on every screen. */
    fun startLive(context: Context) {
        if (!signedOut) live.start { load(context, force = true) }
    }

    fun stopLive() = live.stop()

    /**
     * [force] reads even when a read is in flight or one finished under five seconds ago. Live
     * events force it; the arrivals and resumes that fire together on a cold start do not.
     */
    fun load(
        context: Context,
        force: Boolean = false,
    ) {
        if (!force && (loadJob?.isActive == true || SystemClock.elapsedRealtime() - lastLoadedAt < FRESH_MS)) return
        loadJob?.cancel()
        loadJob =
            viewModelScope.launch {
                try {
                    if (!ApiAuth.ensure(context)) {
                        signedOut = true
                        val open = Api.crews().open
                        openCrew = open?.name
                        openTaken = open?.taken ?: 0
                        openSeats = open?.seats ?: 0
                        lastLoadedAt = SystemClock.elapsedRealtime()
                        return@launch
                    }
                    signedOut = false
                    val generation = ApiSession.generation
                    val account = account() ?: return@launch
                    val me = Api.me()
                    if (generation != ApiSession.generation ||
                        !ApiSession.signedIn ||
                        account() != account
                    ) {
                        return@launch
                    }
                    ApiSession.rememberHeader(HeaderSnapshot(account, me.level, me.expIntoLevel, me.expForNext, me.tix), generation)
                    level = me.level
                    intoLevel = me.expIntoLevel
                    forNext = me.expForNext
                    tix = me.tix
                    lastLoadedAt = SystemClock.elapsedRealtime()
                } catch (error: CancellationException) {
                    throw error
                } catch (e: IOException) {
                    // No connection and nothing shown yet: the kept header stands in. Auth is a separate state.
                    if (level == null) {
                        ApiSession.cachedHeader(account())?.let {
                            level = it.level
                            intoLevel = it.intoLevel
                            forNext = it.forNext
                            tix = it.tix
                        }
                    }
                } catch (_: Exception) {
                    // A server fault leaves the header as it was; auth is a separate state.
                }
            }
    }

    /**
     * Whose header this is: the Firebase account, or the signed-in address when the API session
     * outlives a Firebase session that has lapsed. The header comes from our own server, so it
     * should not go blank only because the Google side needs signing in again.
     */
    private fun account(): String? = FirebaseAuth.getInstance().currentUser?.uid ?: Session.email
}

/** How long a finished read stands in for a new one, unless something forces it. */
private const val FRESH_MS = 5_000L

/** The server's events that change what the header shows. */
private val MOVES = setOf("tix.changed", "visit.recorded", "review.approved")
