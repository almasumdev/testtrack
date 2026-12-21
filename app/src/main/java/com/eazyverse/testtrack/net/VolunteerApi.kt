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

/** Leave a volunteer spot for good: that crew never takes this account back. */
suspend fun Api.leaveVolunteer(volunteerId: String) {
    sendText(Request.Builder().url(url("/volunteers/$volunteerId/leave")).post("{}".toRequestBody(JSON)))
}
