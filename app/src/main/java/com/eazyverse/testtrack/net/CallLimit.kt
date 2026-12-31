package com.eazyverse.testtrack.net

import okhttp3.Call
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** How long one request may take in all, where the shared client's own limit is too long to be waited on. */
internal class CallLimit private constructor(
    private val ms: Long,
) {
    companion object {
        fun on(
            builder: Request.Builder,
            ms: Long,
        ): Request.Builder = builder.tag(CallLimit::class.java, CallLimit(ms))

        fun apply(call: Call): Call =
            call.apply { request().tag(CallLimit::class.java)?.let { timeout().timeout(it.ms, TimeUnit.MILLISECONDS) } }
    }
}
