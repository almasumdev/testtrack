package com.eazyverse.testtrack.net

import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.TimeZone

/*
 * Volunteering in a running crew: the crews with spots, taking one, and leaving it.
 */

/**
 * Every running crew that has begun, and where the reader stands with each. `all=1` asks for the
 * full list with `state`; without it the server sends only joinable crews, for builds that ignore
 * `state`. `tz` is the zone the join sends, so the list counts the reader's own nights; a server
 * that does not read it ignores it.
 */
suspend fun Api.volunteerSpots(): ApiVolunteerSpots =
    get("/volunteers/spots?all=1&tz=${URLEncoder.encode(TimeZone.getDefault().id, "UTF-8")}")

/** Take a volunteer spot. Answers with the crew as the new volunteer now sees it. */
suspend fun Api.volunteer(body: VolunteerIn): ApiCrew = post("/volunteers", body)

/** Hold a spot and start setting it up. The same crew and phone again answer the one already open. */
suspend fun Api.startVolunteerSetup(body: VolunteerIn): ApiVolunteerSetup = post("/volunteers/setups", body)

/** The reader's open setup, or null. */
suspend fun Api.currentVolunteerSetup(): ApiVolunteerSetup? = get<ApiVolunteerSetupCurrent>("/volunteers/setups/current").setup

/** One of the reader's own setups, open or over. */
suspend fun Api.volunteerSetup(id: String): ApiVolunteerSetup = get("/volunteers/setups/$id")

/** Say what is on the phone now. Safe to repeat; once everything is in, the answer is `joined`. */
suspend fun Api.checkVolunteerSetup(
    id: String,
    body: VolunteerCheckIn,
): ApiVolunteerSetup = post("/volunteers/setups/$id/check", body)

/** Report an app that will not install here, so the setup does not wait for it. */
suspend fun Api.cantInstallInSetup(
    id: String,
    body: CantInstallIn,
): ApiVolunteerSetup = post("/volunteers/setups/$id/cant-install", body)

/** Let the held spot go. */
suspend fun Api.giveBackVolunteerSetup(id: String): ApiVolunteerSetup = post("/volunteers/setups/$id/give-back", Empty)

/** Leave a volunteer spot for good: that crew never takes this account back. */
suspend fun Api.leaveVolunteer(volunteerId: String) {
    sendText(Request.Builder().url(url("/volunteers/$volunteerId/leave")).post("{}".toRequestBody(JSON)))
}
