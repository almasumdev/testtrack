package com.eazyverse.testtrack.net

import okhttp3.Request

/**
 * Change an app: PATCH /apps/{id}, with only the fields in [body] that are not null. The boxes
 * before a seat and the name and descriptions from the app's page both go through here. Answers
 * with the app as it is now.
 */
suspend fun Api.editApp(
    appId: String,
    body: AppEditIn,
): ApiApp = patch("/apps/$appId", body)

/**
 * What Play shows for a pasted package name or link.
 *
 * The server does the looking, through a browser signed in as an account that is on the
 * tester group, because a closed testing listing is invisible to everybody else. Whatever
 * the owner pasted goes up whole: picking the package out of a Play Console URL is work a
 * regular expression does perfectly and a person should not be asked to do.
 */
suspend fun Api.lookupApp(
    query: String,
    closed: Boolean,
): Listing = post("/apps/lookup", LookupIn(query = query, closed = closed))

suspend fun Api.addApp(body: AppIn): AppAdded = post("/apps", body)

suspend fun Api.goLive(appId: String): ApiApp = post("/apps/$appId/live", Empty())

suspend fun Api.verifyApp(appId: String): ApiApp = post("/apps/$appId/verify", Empty())

/** Give an app the icon on this phone, or a picture its owner chose. */
suspend fun Api.setAppIcon(
    appId: String,
    body: IconIn,
): ApiApp = put("/apps/$appId/icon", body)

suspend fun Api.deleteApp(appId: String) = sendEmpty(Request.Builder().url(url("/apps/$appId")).delete())
