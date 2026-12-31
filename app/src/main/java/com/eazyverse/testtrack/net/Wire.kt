package com.eazyverse.testtrack.net

import com.eazyverse.testtrack.domain.ANSWER_TIME_UNKNOWN
import com.eazyverse.testtrack.domain.FIRST_GROUP
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/*
 * What the API sends and expects, as Kotlin.
 *
 * Hand written, and checked against the real API by ApiContractTest so the two sides cannot
 * drift apart unnoticed.
 */

/** One testers group, as `GET /tester-groups` lists it. */
@Serializable
data class ApiTesterGroup(
    val key: String,
    val email: String,
    val url: String,
    /** current or active; retired ones are left out. */
    val state: String = "",
)

@Serializable
data class ApiTesterGroups(
    /** The key of the group new apps are checked against. */
    val current: String,
    val groups: List<ApiTesterGroup> = emptyList(),
)

@Serializable
data class SessionIn(
    @SerialName("id_token") val idToken: String,
    @SerialName("device_fp") val deviceFp: String = "",
    val timezone: String = "UTC",
    /** The invite code a friend's link left on this phone. Blank is not sent. */
    @SerialName("invite_code") val inviteCode: String = "",
)

@Serializable
data class RefreshIn(
    @SerialName("refresh_token") val refreshToken: String,
)

@Serializable
data class Tokens(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Int,
    /** Sign-in only: given, phone_used (this phone gave the starter tix to another account) or none. */
    val starter: String = "none",
    /** Sign-in only: linked (this new account came in through an invite) or none. */
    val invite: String = "none",
    /** The tix the invite pays this account once its first crew finishes. Only with linked. */
    @SerialName("invite_tix") val inviteTix: Int = 0,
)

@Serializable
data class LookupIn(
    val query: String,
    /** Only on a closed testing track, so only the signed-in browser can see it. */
    val closed: Boolean = false,
)

/**
 * What Play shows for one app, read by the server through a signed-in browser.
 *
 * Scraped rather than fetched from an API, because a closed testing listing is invisible to
 * anybody who is not on the tester group and Play publishes no API for it. So it is shown to the
 * submitter to confirm rather than taken as fact: the page it came from can be restyled whenever
 * Google likes.
 */
@Serializable
data class Listing(
    val `package`: String,
    val name: String,
    val icon: String = "",
    val developer: String = "",
    /** The listing's own words. Absent from an older server's answer. */
    @SerialName("short_description") val shortDescription: String = "",
    @SerialName("full_description") val fullDescription: String = "",
)

@Serializable
data class GroupIn(
    val email: String,
    // Only sent when true (the default is not encoded): this check follows the tester acting on
    // the join steps. Older servers ignore the field.
    @SerialName("after_join") val afterJoin: Boolean = false,
    /** The key of the group asked about. Older servers ignore it. */
    val group: String? = null,
)

/**
 * What the server knows about this account's place on the Google Group.
 *
 * `added` is always false and is kept because the server still sends it. Nobody can be added to
 * the group by us; joining is the tester's own tap. See docs/group-membership.md in the backend.
 */
@Serializable
data class GroupOut(
    val group: String,
    val email: String,
    @SerialName("is_member") val isMember: Boolean,
    val added: Boolean = false,
    /** The key of the group that was read, and of every group the account is on; absent from an older server. */
    val key: String? = null,
    @SerialName("tester_groups") val testerGroups: List<String> = emptyList(),
)

@Serializable
data class Me(
    val id: String,
    val email: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("photo_url") val photoUrl: String,
    val tix: Int,
    val timezone: String,
    @SerialName("is_admin") val isAdmin: Boolean,
    // Whether this account is on the Google Group Play checks testers against. Answered from the
    // server's own copy of the member list, so it costs nothing and is here on every launch.
    @SerialName("in_group") val inGroup: Boolean = false,
    // Experience is the same number the board ranks by, which is the work this account has done.
    // Nothing spends it. Defaulted so a phone on this build still parses an older server's answer
    // rather than failing the whole call over four integers.
    val exp: Int = 0,
    val level: Int = 1,
    // How far into the level, and how wide the level is. The pair rather than totals, so the bar
    // is the two numbers it draws and the phone does no arithmetic the server could disagree with.
    @SerialName("exp_into_level") val expIntoLevel: Int = 0,
    @SerialName("exp_for_next") val expForNext: Int = 0,
)

@Serializable
data class PostIn(
    @SerialName("app_name") val appName: String,
    @SerialName("package_name") val packageName: String,
    val ask: String,
    val reward: Int,
    @SerialName("is_live") val isLive: Boolean,
    @SerialName("reviews_bought") val reviewsBought: Int = 3,
    @SerialName("request_id") val requestId: String? = null,
    @SerialName("app_id") val appId: String? = null,
    /** What each reviewer gives: stars, written or detailed (FeedRules.Feedback). */
    val feedback: String = "stars",
    /** Detailed only: ready-written reviews, each handed to one reviewer to use or not. */
    @SerialName("ready_texts") val readyTexts: List<String> = emptyList(),
)

@Serializable
data class ApiPost(
    val id: String,
    @SerialName("app_name") val appName: String,
    @SerialName("package_name") val packageName: String,
    /** The app's icon as its owner's My apps has it; empty where it has none yet, or from an older server. */
    val icon: String = "",
    val ask: String,
    @SerialName("is_live") val isLive: Boolean,
    val reward: Int,
    @SerialName("reviews_bought") val reviewsBought: Int,
    @SerialName("reviews_done") val reviewsDone: Int,
    /** Still there to take; null from an older server, where bought less done stands in. */
    @SerialName("slots_open") val slotsOpen: Int? = null,
    @SerialName("owner_name") val ownerName: String,
    val mine: Boolean,
    @SerialName("my_review_id") val myReviewId: String? = null,
    @SerialName("my_state") val myState: String? = null,
    @SerialName("created_at") val createdAt: String,
    /** What the request asks for (stars, written or detailed) and the characters of text that takes. */
    val feedback: String = "stars",
    @SerialName("needs_chars") val needsChars: Int = 0,
    /** Every slot is taken or held by others. Null from an older server, which holds no slots. */
    @SerialName("full_now") val fullNow: Boolean? = null,
    /** The testers group it takes to install this app. */
    @SerialName("tester_group") val testerGroup: String = FIRST_GROUP,
)

/** A review of one of the reader's own requests, as its owner sees it afterwards. */
@Serializable
data class ApiOwnerReview(
    val id: String,
    val state: String,
    @SerialName("proof_ref") val proofRef: String = "",
    val written: String = "",
    val reason: String = "",
    @SerialName("reviewer_name") val reviewerName: String = "",
    val outcome: String? = null,
    @SerialName("decide_by") val decideBy: String? = null,
    /** Whether they used the ready-written review they were given: used, changed or own. */
    @SerialName("text_use") val textUse: String? = null,
    /** Sent in TestTrack because Play showed no review box: pays half. */
    @SerialName("no_box") val noBox: Boolean = false,
    /** The owner could not find it on Play: when, by when a new screenshot is due, and the one sent. */
    @SerialName("checked_at") val checkedAt: String? = null,
    @SerialName("check_by") val checkBy: String? = null,
    @SerialName("rechecked_ref") val recheckedRef: String = "",
    @SerialName("owner_proof_ref") val ownerProofRef: String = "",
    val reply: String = "",
    @SerialName("reply_proof_ref") val replyProofRef: String = "",
    @SerialName("first_proof_ref") val firstProofRef: String = "",
    @SerialName("proof_updated_at") val proofUpdatedAt: String? = null,
    @SerialName("update_note") val updateNote: String = "",
    /** As on [ApiReview]. */
    @SerialName("answer_until") val answerUntil: String? = ANSWER_TIME_UNKNOWN,
    @SerialName("reason_key") val reasonKey: String = "",
    @SerialName("reviewer_name_key") val reviewerNameKey: String = "",
)

/** A tester who could not install an app: one of the fixed reasons, and a note for "other". */
@Serializable
data class PostReportIn(
    val reason: String,
    val note: String,
)

@Serializable
data class ClosedPost(
    val post: ApiMyPost,
    val refunded: Int,
)

@Serializable
data class PostPage(
    val posts: List<ApiPost>,
    @SerialName("next_cursor") val nextCursor: String? = null,
    /** The shuffled feed's own cursor, sent back as `after`; null from a server that does not shuffle. */
    val next: String? = null,
)

/** What waits on this account, one number a tab: each the sum of things to do now. */
@Serializable
data class ApiActions(
    val crew: Int = 0,
    val circle: Int = 0,
    val apps: Int = 0,
    val parts: ApiActionParts = ApiActionParts(),
    val notices: List<ApiNotice> = emptyList(),
    @SerialName("volunteer_need") val volunteerNeed: ApiVolunteerNeed? = null,
) {
    /** What Circle has to do here. An older server also counts cases to judge, which the app no longer shows. */
    val circleHere: Int get() = (circle - parts.casesToVote).coerceAtLeast(0)
}

/** The pieces each tab's number is made of. */
@Serializable
data class ApiActionParts(
    @SerialName("crew_tonight") val crewTonight: Int = 0,
    @SerialName("crew_verdicts") val crewVerdicts: Int = 0,
    @SerialName("reviews_going") val reviewsGoing: Int = 0,
    @SerialName("to_approve") val toApprove: Int = 0,
    @SerialName("cases_to_vote") val casesToVote: Int = 0,
    @SerialName("apps_to_verify") val appsToVerify: Int = 0,
    @SerialName("requests_unlisted") val requestsUnlisted: Int = 0,
    /** Unread chat over this account's unmuted crews; not part of [ApiActions.crew]. */
    @SerialName("crew_chat") val crewChat: Int = 0,
)

@Serializable
data class SubmitIn(
    @SerialName("proof_ref") val proofRef: String = "",
    val written: String = "",
    /** Play showed no review box: the screenshot is of that page and [written] is the feedback. */
    @SerialName("no_box") val noBox: Boolean = false,
)

/** A new screenshot of the review on Play, after its owner could not find it. */
@Serializable
data class RecheckIn(
    @SerialName("proof_ref") val proofRef: String,
)

@Serializable
data class KeptIn(
    val installed: Boolean,
)

@Serializable
data class RejectIn(
    val reason: String,
    /** An optional picture with the refusal, by the id it was sent to TestTrack under. */
    @SerialName("proof_ref") val proofRef: String = "",
)

/** The reviewer's one answer to a refusal: words, a picture, or both. */
@Serializable
data class ReplyIn(
    val text: String = "",
    @SerialName("proof_ref") val proofRef: String = "",
)

@Serializable
data class ApiReview(
    val id: String,
    @SerialName("post_id") val postId: String,
    val state: String,
    /** Why it ended when its reviewer did not give it up: reported, request_deleted, member_deleted, team. */
    @SerialName("ended_reason") val endedReason: String? = null,
    @SerialName("used_ms") val usedMs: Long,
    @SerialName("needed_ms") val neededMs: Long,
    @SerialName("proof_ref") val proofRef: String,
    val written: String,
    val reason: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("submitted_at") val submittedAt: String? = null,
    @SerialName("decided_at") val decidedAt: String? = null,
    /** A live review waiting on its second day of use: when the app may be used again for it. */
    @SerialName("returns_at") val returnsAt: String? = null,
    /** When the app was first used for it, as the server heard; null before then, or from an older server. */
    @SerialName("first_used_at") val firstUsedAt: String? = null,
    /** A live review sent: from when the phone is asked whether the app is still installed. */
    @SerialName("keep_from") val keepFrom: String? = null,
    /** What the phone answered, once it has. */
    val kept: Boolean? = null,
    /** Calendar days the app has been used on for it, as this phone counted them. */
    @SerialName("days_used") val daysUsed: Int = 0,
    // Only on /reviews/mine: the app the review is for, so the list needs no second call.
    @SerialName("app_name") val appName: String = "",
    @SerialName("package_name") val packageName: String = "",
    /** The app's icon as its owner's My apps has it; empty where it has none, or from an older server. */
    val icon: String = "",
    @SerialName("is_live") val isLive: Boolean = false,
    val reward: Int = 0,
    // Only on /reviews/waiting: who sent it, and when it accepts itself.
    @SerialName("reviewer_name") val reviewerName: String = "",
    @SerialName("decide_by") val decideBy: String? = null,
    /** The owner's ready-written review handed to this reviewer alone; empty when there is none. */
    val offered: String = "",
    /** How the sent text compares with [offered]: used, changed or own. */
    @SerialName("text_use") val textUse: String? = null,
    /** Sent in TestTrack because Play showed no review box: pays half. */
    @SerialName("no_box") val noBox: Boolean = false,
    /** The owner could not find it on Play: when, by when a new screenshot is due, and the one sent. */
    @SerialName("checked_at") val checkedAt: String? = null,
    @SerialName("check_by") val checkBy: String? = null,
    @SerialName("rechecked_ref") val recheckedRef: String = "",
    @SerialName("owner_proof_ref") val ownerProofRef: String = "",
    val reply: String = "",
    @SerialName("reply_proof_ref") val replyProofRef: String = "",
    @SerialName("replied_at") val repliedAt: String? = null,
    /** Refused and not answered: until when it can be. Null once that is over, left out by an older server. */
    @SerialName("answer_until") val answerUntil: String? = ANSWER_TIME_UNKNOWN,
    // A reviewer's one swapped screenshot: the first one, when, and the note; can_update is theirs to use.
    @SerialName("first_proof_ref") val firstProofRef: String = "",
    @SerialName("proof_updated_at") val proofUpdatedAt: String? = null,
    @SerialName("update_note") val updateNote: String = "",
    @SerialName("can_update") val canUpdate: Boolean = false,
    /** What the request asks for (stars, written or detailed) and the characters of text that takes. */
    val feedback: String = "stars",
    @SerialName("needs_chars") val needsChars: Int = 0,
    /**
     * The pacing a live review runs on: 2 when this app asked for it, 1 otherwise and from an older
     * server. Under 2: when the first visit was done, from when the second visit counts, the earliest
     * the review opens, and the second visit's time so far and needed (0 under timing 1).
     */
    val timing: Int = 1,
    @SerialName("step1_done_at") val step1DoneAt: String? = null,
    @SerialName("use_again_from") val useAgainFrom: String? = null,
    @SerialName("review_from") val reviewFrom: String? = null,
    @SerialName("step2_ms") val step2Ms: Long = 0,
    @SerialName("step2_needed_ms") val step2NeededMs: Long = 0,
    /** A claimed review put on hold because its tester could not install the app; null otherwise, and from an older server. */
    @SerialName("install_blocked_at") val installBlockedAt: String? = null,
    /** When this review's tester told the developer it would not install; stays after the developer fixes it. */
    @SerialName("install_reported_at") val installReportedAt: String? = null,
    /** How many more "can't install" reports this tester may file here (two in all); null when not claimed, and from an older server. */
    @SerialName("install_reports_left") val installReportsLeft: Int? = null,
    /** Claimed only: "held" or "ended" (see domain SlotHold); null from an older server or with no hold. */
    @SerialName("slot_hold") val slotHold: String? = null,
    /** The end of the shown hour. */
    @SerialName("install_by") val installBy: String? = null,
    /** An ended hold only: "ok", "full" or "wait", and for "wait" until when. */
    @SerialName("can_restart") val canRestart: String? = null,
    @SerialName("restart_at") val restartAt: String? = null,
    @SerialName("reason_key") val reasonKey: String = "",
    @SerialName("reviewer_name_key") val reviewerNameKey: String = "",
    /** The testers group it takes to install this app. */
    @SerialName("tester_group") val testerGroup: String = FIRST_GROUP,
)

/**
 * The one error shape the API uses, everywhere.
 *
 * [code] is stable and is what the app branches on. [message] is written for a person and may be
 * reworded at any time, so nothing here ever parses it.
 */
@Serializable
data class ApiErrorBody(
    val code: String,
    val message: String,
    val details: Map<String, JsonElement> = emptyMap(),
    /** The sentence's wording key and its args, for the app's own words; blank from an older server. */
    val key: String = "",
    val args: JsonElement? = null,
) {
    /** The details that are plain values, as text; nested ones and nulls are left out. */
    fun plainDetails(): Map<String, String> =
        details.mapNotNull { (key, value) -> (value as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { key to it.content } }.toMap()
}

@Serializable
data class ApiErrorOut(
    val error: ApiErrorBody,
)

@Serializable
data class MeIn(
    @SerialName("display_name") val displayName: String,
    /** The photo to keep, by its URL. Empty clears it back to the initial. */
    @SerialName("photo_ref") val photoRef: String = "",
)

@Serializable
data class PushTokenIn(
    val token: String,
    /** This build can show chat pushes. No default: the shared Json does not write defaults. */
    val chat: Boolean,
)

// ------------------------------------------------------- standing, apps and the profile

@Serializable
data class BoardRow(
    val id: String,
    val name: String,
    @SerialName("photo_url") val photoUrl: String = "",
    /** Where they sit, counted from one. */
    val place: Int,
    /** Apps opened on a testing night. The work. */
    val opens: Int,
    /** Reviews of theirs a developer accepted. */
    val reviews: Int,
    /** What those two come to, weighted. */
    val points: Int,
    @SerialName("name_key") val nameKey: String = "",
)

@Serializable
data class ApiBoard(
    val rows: List<BoardRow> = emptyList(),
    /** This account's own row, whether or not it is in [rows]. */
    val mine: BoardRow? = null,
    /**
     * What each kind of work is worth.
     *
     * Sent rather than held here, so changing what a review is worth is one change on the server
     * and not a release of the app.
     */
    @SerialName("open_points") val openPoints: Int = 1,
    @SerialName("review_points") val reviewPoints: Int = 5,
)

@Serializable
data class ApiProfile(
    val id: String,
    val email: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("photo_url") val photoUrl: String = "",
    val timezone: String,
    val tix: Int,
    val opens: Int,
    val reviews: Int,
    val points: Int,
    /** Zero before this account has done anything, since nobody is ranked before they start. */
    val place: Int,
    @SerialName("crews_running") val crewsRunning: Int,
    /** Of those, the ones that have filled, which is what the nightly work is counted from. */
    @SerialName("crews_filled") val crewsFilled: Int = 0,
    @SerialName("crews_finished") val crewsFinished: Int,
    @SerialName("joined_at") val joinedAt: String,
    /** The You tab offers to change the Google account. Absent from a server without it, like the three below. */
    @SerialName("can_change_account") val canChangeAccount: Boolean = false,
    /** The Google account was changed too recently: when it can be changed again. */
    @SerialName("next_at") val accountNextAt: String? = null,
    /** The last change can still be undone, from the old Google account, until then. */
    @SerialName("undo_until") val accountUndoUntil: String? = null,
    /** When that change was made. */
    @SerialName("account_changed_at") val accountChangedAt: String? = null,
    /** Why this account's Google sign-in cannot be changed (super_admin, banned); null when it can. */
    @SerialName("fixed") val accountFixed: String? = null,
)

/**
 * A body with nothing in it.
 *
 * Several endpoints take no arguments but are still POSTs, because they change something. Sending
 * `{}` rather than nothing keeps one code path through [Api.post] instead of a branch on whether
 * there is a body.
 */
@Serializable
class Empty

@Serializable
data class FeedbackOptions(
    val version: Int,
    @SerialName("min_reviews") val minReviews: Int,
    @SerialName("max_reviews") val maxReviews: Int,
)
