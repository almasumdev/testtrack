package com.eazyverse.testtrack.net

import kotlinx.serialization.encodeToString
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** This phone can be reached at this token, by whoever is signed in on it now. */
suspend fun Api.keepPushToken(token: String) =
    sendEmpty(
        Request
            .Builder()
            .url(url("/me/push-token"))
            .put(json.encodeToString(PushTokenIn(token, chat = true)).toRequestBody(JSON)),
    )

/** Stop sending to this phone. Called on sign-out, before the session goes. */
suspend fun Api.dropPushToken(token: String) =
    sendEmpty(
        Request
            .Builder()
            .url(url("/me/push-token?token=" + java.net.URLEncoder.encode(token, "UTF-8")))
            .delete(),
    )
