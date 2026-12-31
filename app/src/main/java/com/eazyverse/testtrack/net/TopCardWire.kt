package com.eazyverse.testtrack.net

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/*
 * The cards our server has for this account, sent with GET /me/actions. Every field has a default, so
 * a server from before them reads as having none.
 */

/** A notice from the team that is showing now and this account has not closed, newest first. */
@Serializable
data class ApiNotice(
    val id: String = "",
    val title: String = "",
    val body: String = "",
    @SerialName("ends_at") val endsAt: String? = null,
    /** The button's words, and a page of the app or an https link; both blank without one. */
    @SerialName("button_label") val buttonLabel: String = "",
    @SerialName("button_target") val buttonTarget: String = "",
)

/** The running crew that needs a volunteer most, of those this account can join. */
@Serializable
data class ApiVolunteerNeed(
    @SerialName("crew_id") val crewId: String = "",
    val name: String = "",
    val apps: Int = 0,
    val nights: Int = 0,
    @SerialName("tix_night") val tixNight: Int = 0,
    @SerialName("tix_total") val tixTotal: Int = 0,
    val free: Int = 0,
)

/** What was last heard of both, kept on the phone so a card is there with the first frame. */
@Serializable
data class KeptCards(
    val at: Long = 0,
    val notices: List<ApiNotice> = emptyList(),
    val need: ApiVolunteerNeed? = null,
)

/** The reader closed this notice: it is not handed to them again, on any phone. */
suspend fun Api.closeNotice(id: String) {
    sendEmpty(Request.Builder().url(url("/me/notices/$id/close")).post(ByteArray(0).toRequestBody()))
}
