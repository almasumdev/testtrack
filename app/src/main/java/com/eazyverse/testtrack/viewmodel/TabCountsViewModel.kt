package com.eazyverse.testtrack.viewmodel

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.domain.ChatSignals
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiActions
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.ui.MyAppsChanged
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The numbers on the bottom bar: what waits on this account, one sum a tab.
 *
 * Asked of the server rather than added up here, because each tab's screens load their own lists
 * only when they are opened, and a number that is right only after you have looked is no use on
 * a tab you have not opened. Asked again on every tab change, on every resume and whenever the
 * account's own or a crew's news arrives. Signed out, or from a server without the count, it is
 * nothing, and the bar shows no numbers.
 */
class TabCountsViewModel : ViewModel() {
    var actions by mutableStateOf<ApiActions?>(null)
        private set

    /** Counts our server's answers: one the same as the last does not change [actions]. */
    var answers by mutableIntStateOf(0)
        private set

    /** Unread chat over this account's unmuted crews: a dot on Crew when it has nothing else to do. */
    val crewChat: Int get() = actions?.parts?.crewChat ?: 0

    private val live =
        LiveReload("tabs", viewModelScope) { it.channel.startsWith("user:") || it.channel.startsWith("crew:") }

    // Which ask is the latest: an older answer arriving after a newer one is dropped.
    private var asks = 0

    // A chat push also says the count moved, for when the live socket is not up.
    private var chat: Job? = null

    // The ask on its way, and when the last one was answered, for [refresh] to not repeat itself.
    private var asking: Job? = null
    private var answeredAt = 0L

    init {
        // Something answered or put up on a page over the shell, which the bar's numbers count.
        viewModelScope.launch { MyAppsChanged.events.collect { refresh(force = true) } }
        // The same-day kept answer, so the numbers are there before the server's arrives.
        viewModelScope.launch {
            val kept = withContext(Dispatchers.IO) { Api.recentActions() }
            if (kept != null && actions == null && ApiSession.signedIn) actions = kept
        }
    }

    /**
     * [force] asks even when an ask is on its way or was answered under five seconds ago. News
     * from the server forces it; tab changes and resumes that land together do not.
     */
    fun refresh(force: Boolean = false) {
        if (!ApiSession.signedIn) {
            asks++
            answeredAt = 0L
            actions = null
            return
        }
        if (!force && (asking?.isActive == true || SystemClock.elapsedRealtime() - answeredAt < FRESH_MS)) return
        val mine = ++asks
        asking =
            viewModelScope.launch {
                try {
                    val answer = Api.actions()
                    if (mine == asks) {
                        actions = answer
                        answers++
                        answeredAt = SystemClock.elapsedRealtime()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Kept as it was: a number a minute old beats a bar that flickers empty.
                }
            }
    }

    /**
     * Which crews' channels to keep joined while the shell shows, whatever tab it is on, so a
     * crew's news moves the bar's numbers (and the screens listening) without opening Crew first.
     */
    fun watchCrews(channels: Set<String>) = live.channels(channels + FEED_CHANNEL)

    fun start() {
        live.start { refresh(force = true) }
        chat?.cancel()
        chat = viewModelScope.launch { ChatSignals.news.collect { refresh(force = true) } }
    }

    fun stop() {
        live.stop()
        chat?.cancel()
        chat = null
    }
}

private const val FRESH_MS = 5_000L

// The feed's channel: the server joins it anyway, named so the open crew's count news is never dropped.
private const val FEED_CHANNEL = "feed"
