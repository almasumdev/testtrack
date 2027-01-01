package com.eazyverse.testtrack.net

import com.eazyverse.testtrack.BuildConfig
import com.eazyverse.testtrack.domain.ServerClock
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor

/**
 * What this build understands that an older one does not, told to our server on every request.
 *
 * The server keeps new behaviour behind this header, so an app that never sends it goes on being
 * answered the old way. Add a name to [LIST] when the app learns a new one; never take one out
 * while builds that rely on it are still about.
 */
object ApiFeatures {
    const val HEADER = "X-TT-Features"

    /**
     * `multi-crew`: volunteering in several crews at once, and spots that are over left off the list.
     * `chat`: the crew chat with its reports, blocks and rules; the server shows no chat without it.
     * `install-hold`: a "can't install" report keeps the review on hold instead of ending it.
     * `chat-read2`: this build sets the chat read mark itself, so a send does not move it on the server.
     * `slot-hold`: a review taken holds its slot for an hour, and a request full only of holds stays
     * in the feed to say so.
     * `tester_groups`: this build asks for the group of each app, rather than one group for all.
     * `account_change`: this build can change the Google account, and knows a team account that can't.
     * `top-card`: this build shows the team's notices and a free volunteer spot as a card.
     * `volunteer_today`: this build says that a volunteer's first night is the day they join, and
     * shows an optional one as optional.
     * `volunteer-setup`: this build can set a volunteer spot up, installing the apps before joining.
     */
    val LIST =
        listOf(
            "multi-crew",
            "chat",
            "install-hold",
            "chat-read2",
            "slot-hold",
            "tester_groups",
            "account_change",
            "top-card",
            "volunteer_today",
            "volunteer-setup",
        )

    val VALUE: String = LIST.joinToString(",")

    private val apiHost: String by lazy { BuildConfig.API_BASE.toHttpUrl().host }

    /** Puts [HEADER] on requests to our API only; another host has no use for it. */
    val header =
        Interceptor { chain ->
            val request = chain.request()
            if (request.url.host != apiHost) return@Interceptor chain.proceed(request)
            val response = chain.proceed(request.newBuilder().header(HEADER, VALUE).build())
            // Every answer of ours is dated, which is how the app keeps to the server's clock. Not
            // one with an Age: that was kept somewhere on the way, and its date is when it was made.
            if (response.header("Age") == null) {
                response.headers.getDate("Date")?.let { ServerClock.heard(it.time, System.currentTimeMillis()) }
            }
            response
        }
}
