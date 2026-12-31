package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.content.Context
import androidx.core.content.edit
import com.eazyverse.testtrack.data.Session
import com.google.android.play.core.review.ReviewManagerFactory
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/**
 * When TestTrack asks for a rating: only after a value moment, and
 * only when every limit allows it. Play decides whether a card is shown and whether it counts; this
 * decides only when it is worth spending the one chance we get.
 *
 * TestTrack's value moments are a test cycle completed (a crew of yours reaching the end of its
 * fourteen nights, [noteFinished]), a full tix refund ([noteRefunded]) and a Circle review of yours
 * accepted ([noteAccepted]). Each is fed from the list that shows it and remembers the ids it has
 * already counted; the first list it ever sees is taken as the starting point, so an update does
 * not count everything that happened before it.
 *
 * The limits are Remote Config values with the doc's defaults compiled in, so a cold start with no
 * network behaves correctly and a limit can be changed without a release.
 */
object ReviewMoment {
    private const val PREFS = "testtrack.review"
    private const val SESSIONS = "review_session_count"
    private const val VALUE_EVENTS = "review_value_events"
    private const val LAST_ASKED = "review_last_asked_at"
    private const val ASKS = "review_asks"
    private const val ASKED = "review_asked"
    private const val OPTED_OUT = "review_opted_out"
    private const val OWED = "review_owed"
    private const val SEEN = "review_seen_finished"
    private const val SEEN_REFUNDED = "review_seen_refunded"
    private const val SEEN_ACCEPTED = "review_seen_accepted"

    private const val DAY = 24L * 60 * 60 * 1000

    private val defaults: Map<String, Any> =
        mapOf(
            "review_enabled" to true,
            "review_min_sessions" to 5L,
            "review_min_days_installed" to 3L,
            // One is enough: every value moment (a finished crew, a full refund, an accepted review) is
            // a real one, and there is no Remote Config template, so this default is what users get.
            "review_min_value_events" to 1L,
            "review_cooldown_days" to 120L,
            "review_max_per_year" to 2L,
        )

    private val due = MutableStateFlow(false)

    /** True when a value moment has earned an ask that every limit allows; the shell shows it. */
    val askDue = due.asStateFlow()

    /** Something failed this session, which is no moment to ask for anything. */
    @Volatile private var troubled = false

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val config: FirebaseRemoteConfig? by lazy {
        runCatching {
            FirebaseRemoteConfig.getInstance().apply {
                setConfigSettingsAsync(remoteConfigSettings { minimumFetchIntervalInSeconds = 12 * 60 * 60 })
                setDefaultsAsync(defaults)
            }
        }.getOrNull()
    }

    private fun long(key: String) = config?.getLong(key) ?: (defaults[key] as Long)

    /** Once per process start: a session, and the limits fetched for next time. */
    fun onSessionStart(context: Context) {
        val store = prefs(context)
        store.edit { putInt(SESSIONS, store.getInt(SESSIONS, 0) + 1) }
        runCatching { config?.fetchAndActivate() }
    }

    /**
     * The moment's ask had to stand back for a card at the top of a list. It is kept over the end of
     * the process, and [recall] brings it back.
     */
    fun standBack(context: Context) = prefs(context).edit { putBoolean(OWED, true) }

    /** Once the session is known: an ask that stood back is due again, if the limits still allow it. */
    fun recall(context: Context) {
        val store = prefs(context)
        if (!store.getBoolean(OWED, false)) return
        store.edit { remove(OWED) }
        if (allowed(context)) due.value = true
    }

    /** Whether the due ask may still be made. One that may not is dropped, so nothing waits behind it. */
    fun stillDue(context: Context): Boolean = allowed(context).also { if (!it) due.value = false }

    /** A page could not load or an action failed: no ask for the rest of this session. */
    fun noteTrouble() {
        troubled = true
    }

    /** The finished crews in the latest crew list; any not seen before is a value moment. */
    fun noteFinished(
        context: Context,
        finished: Set<String>,
    ) = count(context, SEEN, finished, ask = true)

    /**
     * The seat ids of this account's crew seats that got every tix back, in the latest crew list.
     * Counted as a value moment, but never asks on the spot: the refund came because the app left a
     * crew, which is no moment for a card. It stays counted for the next good one.
     */
    fun noteRefunded(
        context: Context,
        refunded: Set<String>,
    ) = count(context, SEEN_REFUNDED, refunded, ask = false)

    /** The ids of this account's Circle reviews a developer accepted, in the latest list. */
    fun noteAccepted(
        context: Context,
        accepted: Set<String>,
    ) = count(context, SEEN_ACCEPTED, accepted, ask = true)

    /** Each id is counted once, ever, however often a list names it again. */
    private fun count(
        context: Context,
        key: String,
        ids: Set<String>,
        ask: Boolean,
    ) {
        val store = prefs(context)
        val seen = store.getStringSet(key, null)
        if (seen == null) {
            // The first list is the starting point, not a burst of moments.
            store.edit { putStringSet(key, ids) }
            return
        }
        val fresh = ids - seen
        if (fresh.isEmpty()) return
        store.edit {
            putStringSet(key, seen + fresh)
            putInt(VALUE_EVENTS, store.getInt(VALUE_EVENTS, 0) + fresh.size)
        }
        if (ask && allowed(context)) due.value = true
    }

    /** Every condition in the doc's "never ask when" list, and every threshold. */
    private fun allowed(context: Context): Boolean {
        if (config?.getBoolean("review_enabled") == false) return false
        if (troubled || !Session.onboardingDone) return false
        val store = prefs(context)
        if (store.getBoolean(ASKED, false) || store.getBoolean(OPTED_OUT, false)) return false
        if (store.getInt(SESSIONS, 0) < long("review_min_sessions")) return false
        if (store.getInt(VALUE_EVENTS, 0) < long("review_min_value_events")) return false
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull() ?: return false
        val now = System.currentTimeMillis()
        if (now - info.firstInstallTime < long("review_min_days_installed") * DAY) return false
        if (now - info.lastUpdateTime < DAY) return false
        val last = store.getLong(LAST_ASKED, 0L)
        if (last > 0 && now - last < long("review_cooldown_days") * DAY) return false
        val asks = store.getStringSet(ASKS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }
        return asks.count { now - it < 365 * DAY } < long("review_max_per_year")
    }

    /**
     * Play's own card, with nothing asked before it. True if the flow ran cleanly, which is the only
     * signal there is and counts as asked; false means no card could be had, and the caller shows the
     * app's own dialog instead.
     */
    suspend fun askWithCard(activity: Activity): Boolean {
        due.value = false
        if (!allowed(activity)) return true
        return runCatching {
            val manager = ReviewManagerFactory.create(activity)
            manager.launchReviewFlow(activity, manager.requestReviewFlow().await()).await()
            markAsked(activity)
            true
        }.getOrElse {
            // Leaving the screen is not "no card": let the cancellation through.
            if (it is CancellationException) throw it
            false
        }
    }

    /**
     * Sent to the listing: the fifth star or the Rate row. Somebody who went there to rate is never
     * asked automatically again.
     */
    fun markRated(context: Context) {
        prefs(context).edit { putBoolean(ASKED, true) }
        recordAsk(context)
    }

    /**
     * Asked, but not sent to rate: Play's card, `Not now`, a low-star mail. Counts toward the cooldown
     * and the yearly limit, so somebody who has just written in does not meet a card a week later.
     */
    fun markAsked(context: Context) = recordAsk(context)

    /** `Never`, in the dialog that came unbidden: nothing automatic asks again. */
    fun optOut(context: Context) {
        prefs(context).edit {
            putBoolean(ASKED, true)
            putBoolean(OPTED_OUT, true)
        }
        recordAsk(context)
    }

    private fun recordAsk(context: Context) {
        val now = System.currentTimeMillis()
        val store = prefs(context)
        val asks = store.getStringSet(ASKS, emptySet()).orEmpty().filter { (it.toLongOrNull() ?: 0) > now - 365 * DAY }
        store.edit {
            remove(OWED)
            putLong(LAST_ASKED, now)
            putStringSet(ASKS, (asks + now.toString()).toSet())
        }
    }
}
