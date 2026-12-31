package com.eazyverse.testtrack.net

import com.eazyverse.testtrack.domain.FIRST_GROUP
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * A request's own side of Circle as the API sends it, with the testers' "can't install" reports.
 *
 * Every field the install hold added reads as nothing from a server that does not send it yet, so
 * an older server is answered as it always was. See docs/plans/circle-install-hold-plan.md.
 */

/** One of the reader's own requests, with every review it has had. */
@Serializable
data class ApiMyPost(
    val id: String,
    @SerialName("app_name") val appName: String,
    @SerialName("package_name") val packageName: String = "",
    /** The testers group it takes to install this app. */
    @SerialName("tester_group") val testerGroup: String = FIRST_GROUP,
    /** The app's icon as its owner's My apps has it; empty where it has none, or from an older server. */
    val icon: String = "",
    @SerialName("is_live") val isLive: Boolean = true,
    val reward: Int = 0,
    @SerialName("reviews_bought") val reviewsBought: Int = 0,
    @SerialName("reviews_done") val reviewsDone: Int = 0,
    @SerialName("slots_open") val slotsOpen: Int = 0,
    val closed: Boolean = false,
    val refundable: Int = 0,
    val reviews: List<ApiOwnerReview> = emptyList(),
    /** Set while it is off the feed because enough testers could not install it. */
    @SerialName("unlisted_at") val unlistedAt: String? = null,
    /** Why testers could not install it, newest first, without who said so. */
    val reports: List<ApiPostReport> = emptyList(),
    /** How many of [reports] the developer has not fixed yet; null from an older server. */
    @SerialName("open_reports") val openReports: Int? = null,
    /** How many open reports take it off the feed; null from an older server, which pauses at two. */
    @SerialName("reports_to_pause") val reportsToPause: Int? = null,
    /** What the request asks for (stars, written or detailed) and the characters of text that takes. */
    val feedback: String = "stars",
    @SerialName("needs_chars") val needsChars: Int = 0,
    @SerialName("ready_texts") val readyTexts: List<String> = emptyList(),
    /** When it was asked for. */
    @SerialName("created_at") val createdAt: String? = null,
    /** When it was closed or filled; null while open, or from an older server. */
    @SerialName("closed_at") val closedAt: String? = null,
    /** The tix that came back when it closed; null while open, or from an older server. */
    val refunded: Int? = null,
    /** Its text for testers. */
    val ask: String = "",
    /** How often [ask] can still be changed today; null from an older server. */
    @SerialName("note_changes_left") val noteChangesLeft: Int? = null,
)

@Serializable
data class ApiPostReport(
    val reason: String,
    val label: String,
    /** The reason in a few words for a chip; blank from an older server, which the app fills itself. */
    @SerialName("short_label") val shortLabel: String = "",
    val note: String = "",
    val at: String = "",
    /** False once the developer has fixed it; an older server never clears one. */
    val open: Boolean = true,
)
