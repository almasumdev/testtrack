package com.eazyverse.testtrack.net

import com.eazyverse.testtrack.BuildConfig
import com.eazyverse.testtrack.domain.ServerClock
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class ApiFeaturesTest {
    /** Runs [url] through [ApiFeatures.header] and answers locally, returning the request as it left. */
    private fun sent(
        url: String,
        headers: Headers = Headers.headersOf(),
    ): Request {
        var seen: Request? = null
        val answer =
            Interceptor { chain ->
                seen = chain.request()
                Response
                    .Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .headers(headers)
                    .body("".toResponseBody())
                    .build()
            }
        val client =
            OkHttpClient
                .Builder()
                .addInterceptor(ApiFeatures.header)
                .addInterceptor(answer)
                .build()
        client.newCall(Request.Builder().url(url).build()).execute().close()
        return seen!!
    }

    @Test fun valueIsTheCommaSeparatedList() {
        assertEquals(
            "multi-crew,chat,install-hold,chat-read2,slot-hold,tester_groups,account_change,top-card," +
                "volunteer_today,volunteer-setup",
            ApiFeatures.VALUE,
        )
        assertEquals(ApiFeatures.LIST.joinToString(","), ApiFeatures.VALUE)
    }

    @Test fun requestToOurApiCarriesTheHeader() {
        val request = sent(BuildConfig.API_BASE + "/volunteers/spots")
        assertEquals(ApiFeatures.VALUE, request.header("X-TT-Features"))
    }

    @Test fun otherHostsAreNotTold() {
        assertNull(sent("https://lh3.googleusercontent.com/a/picture").header(ApiFeatures.HEADER))
    }

    @Test fun theServersDateSetsTheClockOffset() {
        val serverAt = System.currentTimeMillis() + 3_600_000
        sent(BuildConfig.API_BASE + "/feed/posts", Headers.headersOf("Date", dated(serverAt)))
        assertTrue(ServerClock.ahead.toString(), ServerClock.ahead.toMinutes() in 59..60)

        // An answer kept on the way carries an old date, and another host's clock is not ours.
        sent(BuildConfig.API_BASE + "/feed/posts", Headers.headersOf("Date", dated(serverAt - 86_400_000), "Age", "30"))
        sent("https://lh3.googleusercontent.com/a", Headers.headersOf("Date", dated(serverAt - 86_400_000)))
        assertTrue(ServerClock.ahead.toString(), ServerClock.ahead.toMinutes() in 59..60)
        ServerClock.heard(0, 0)
    }

    private fun dated(millis: Long) = DateTimeFormatter.RFC_1123_DATE_TIME.format(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC))

    @Test fun sharedClientUsesIt() {
        assertTrue(ApiFeatures.header in Api.http.interceptors)
    }
}
