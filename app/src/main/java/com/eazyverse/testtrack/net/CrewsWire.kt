package com.eazyverse.testtrack.net

import com.eazyverse.testtrack.domain.FIRST_GROUP
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/*
 * Crews, as the server says them: a crew, its seats, and what a member sends about one.
 * See the backend's app/services/crews.py for the rules these fields carry.
 */

@Serializable
data class SeatIn(
    /** Optional. Empty takes the name Play shows for the app. */
    @SerialName("app_name") val appName: String = "",
    /** A package name or a Play link carrying one. The server reads either. */
    @SerialName("package_name") val packageName: String,
    val notes: String = "",
    @SerialName("device_fp") val deviceFp: String,
    val timezone: String = "UTC",
    @SerialName("app_id") val appId: String? = null,
    /** The owner has ticked the app's two boxes in Play Console; the server enforces them only when this is sent. */
    @SerialName("confirm_boxes") val confirmBoxes: Boolean = false,
    /** The owner's installed copy, if any. The server keeps the version as the crew's baseline only for a Play install. */
    @SerialName("version_code") val versionCode: Long? = null,
    @SerialName("version_name") val versionName: String? = null,
    val installer: String? = null,
)

@Serializable
data class VisitIn(
    /** Real foreground milliseconds, measured on this phone. The server holds it to its floor. */
    @SerialName("used_ms") val usedMs: Long,
    /**
     * This build takes a picture of each app: the visit counts once its picture is in.
     * No default, or it would be left off the wire and the server would read false.
     */
    val pictures: Boolean,
    /** The version on this phone, and who installed it: an open of a copy Play did not put here does not count. */
    @SerialName("version_code") val versionCode: Long? = null,
    val installer: String? = null,
)

/** The owner's own copy, as Android reads it, to tell the crew a newer version is out. */
@Serializable
data class VersionIn(
    @SerialName("version_code") val versionCode: Long,
    @SerialName("version_name") val versionName: String = "",
    val installer: String = "",
)

/** A member's private feedback on Play for one app: its picture, by the id it was sent under. */
@Serializable
data class FeedbackIn(
    @SerialName("proof_ref") val proofRef: String,
    /** The picture shows the app's page on Play with no feedback box on it. A default is never written, so it goes only when true. */
    @SerialName("no_box") val noBox: Boolean = false,
)

/** A visit's picture, by the id it was sent to TestTrack under. */
@Serializable
data class PictureIn(
    @SerialName("proof_ref") val proofRef: String,
    /** Picked from the phone after TestTrack's own picture failed. */
    @SerialName("by_hand") val byHand: Boolean = false,
    /** The visitor's own night it was taken on, so a late picture lands there; null when unknown. */
    val day: Int? = null,
)

/** One member's pictures of the reader's own app, night by night. */
@Serializable
data class ApiNightPicture(
    val day: Int,
    val at: String,
    @SerialName("used_ms") val usedMs: Long = 0,
    /** The picture's ref, or empty for a visit from before pictures or one still waiting on its own. */
    val proof: String = "",
    @SerialName("by_hand") val byHand: Boolean = false,
    val counts: Boolean = true,
)

@Serializable
data class ApiTesterPictures(
    /** Their seat; blank for a volunteer, who has [volunteerId] instead. */
    @SerialName("seat_id") val seatId: String = "",
    @SerialName("volunteer_id") val volunteerId: String = "",
    val name: String,
    /** Their own day of the run, and whether their app has left it. */
    val day: Int = 0,
    val out: Boolean = false,
    val nights: List<ApiNightPicture> = emptyList(),
    /** They reported the app as not installing, so they owe it nothing. */
    val excused: Boolean = false,
    @SerialName("first_night") val firstNight: Int = 1,
    /** Nights the team let them off everything. */
    @SerialName("free_days") val freeDays: List<Int> = emptyList(),
    /** Nights a quiet skip covered the reader's app for them: not owed, so never a miss. */
    @SerialName("skipped_days") val skippedDays: List<Int> = emptyList(),
    /** Nights a report they sent during the run excused the reader's app for them, that night alone. */
    @SerialName("reported_days") val reportedDays: List<Int> = emptyList(),
    /** Their face, as an address, and their email; both empty when the server does not send them. */
    val photo: String = "",
    val email: String = "",
    /** The night their app was taken out of the run, in their own calendar; null while it is in. */
    @SerialName("out_day") val outDay: Int? = null,
    @SerialName("name_key") val nameKey: String = "",
)

/** Every member's pictures of the reader's own app in one crew: the owner's grid. */
@Serializable
data class ApiCrewPictures(
    @SerialName("seat_id") val seatId: String,
    @SerialName("app_name") val appName: String,
    @SerialName("run_days") val runDays: Int = 14,
    /** Nights the app was let off for everybody. */
    @SerialName("off_days") val offDays: List<Int> = emptyList(),
    val testers: List<ApiTesterPictures> = emptyList(),
    /** Volunteers' nights with the reader's app, in the same shape; empty from an older server. */
    val volunteers: List<ApiTesterPictures> = emptyList(),
)

/** The owner's sign-in for testers, in full; empty for none needed. */
@Serializable
data class SeatNotesIn(
    val notes: String,
)

@Serializable
data class SeatVoteIn(
    val installed: Boolean,
    val reason: String = "",
)

@Serializable
data class ReportIn(
    /** What went wrong, for the app's owner. Required. */
    val reason: String,
)

/** One report on an app: only what it said. Any night or day an older server sends is ignored. */
@Serializable
data class ApiSeatReport(
    val reason: String,
)

@Serializable
data class ApiSeat(
    val id: String,
    @SerialName("crew_id") val crewId: String,
    @SerialName("app_name") val appName: String,
    @SerialName("package_name") val packageName: String,
    /** Play's icon for the app, when it was added through My apps; empty otherwise. */
    val icon: String = "",
    val notes: String = "",
    @SerialName("owner_name") val ownerName: String,
    /** The owner's face, as an address; empty when they have none or the server does not send it. */
    @SerialName("owner_photo") val ownerPhoto: String = "",
    /** The owner's email, empty unless the server is set to share it with the crew. */
    @SerialName("owner_email") val ownerEmail: String = "",
    /** checking, confirmed, rejected, withdrawn or removed. */
    val state: String,
    val mine: Boolean,
    /** Reports filed against it so far. */
    val reports: Int = 0,
    /** This account reported it: tonight's report, or before the run any report (which excuses nothing). */
    val reported: Boolean = false,
    /** For a volunteer: they reported it on an earlier night or while setting up, and not tonight. */
    @SerialName("reported_earlier") val reportedEarlier: Boolean = false,
    /** For an app the Play check could not look at: members' answers so far, and this account's. */
    val yes: Int = 0,
    val no: Int = 0,
    @SerialName("my_vote") val myVote: Boolean? = null,
    /** What the reports said. Only ever sent to the seat's owner, without who said it. */
    val reasons: List<String> = emptyList(),
    /** The same reports with when each was filed, newest first. Only on the owner's own seat. */
    @SerialName("report_notes") val reportNotes: List<ApiSeatReport> = emptyList(),
    /** Why it left the crew. Only ever sent to the seat's owner. */
    @SerialName("out_reason") val outReason: String = "",
    /** Opened by this account on its own current day. */
    @SerialName("opened_today") val openedToday: Boolean = false,
    /** The owner's own day of the fortnight, in their calendar. Zero before their midnight. */
    val day: Int = 0,
    /** What the owner has opened today, out of what they owe today. */
    @SerialName("done_today") val doneToday: Int = 0,
    @SerialName("owed_today") val owedToday: Int = 0,
    /** The owner has opened everything they owe today. */
    @SerialName("night_done") val nightDone: Boolean = false,
    /** Finished days the owner left short. */
    val missed: Int = 0,
    /** The owner's yesterday was one of them: one more and their app is out. */
    @SerialName("missed_yesterday") val missedYesterday: Boolean = false,
    /** This member opened the reader's own app on their current day, and when (ISO time). */
    @SerialName("opened_mine_today") val openedMineToday: Boolean = false,
    @SerialName("opened_mine_at") val openedMineAt: String? = null,
    /** On how many of their days this member has opened the reader's app. */
    @SerialName("opened_mine_days") val openedMineDays: Int = 0,
    /** Tonight's picture of the reader's own app from this member, and whether it was picked by hand. */
    @SerialName("opened_mine_picture") val openedMinePicture: String = "",
    @SerialName("opened_mine_by_hand") val openedMineByHand: Boolean = false,
    /** The reader opened this app tonight and its picture is not in yet, so it has not counted. */
    @SerialName("picture_due") val pictureDue: Boolean = false,
    /** The owner's newest version, when they told the crew, and whether its 24 hours are over. */
    @SerialName("version_code") val versionCode: Long? = null,
    @SerialName("version_name") val versionName: String = "",
    @SerialName("version_at") val versionAt: String? = null,
    @SerialName("update_required") val updateRequired: Boolean = false,
    /** The reader's Play feedback on this app: sent, and the last of their nights to send it by. */
    @SerialName("feedback_sent") val feedbackSent: Boolean = false,
    @SerialName("feedback_due_day") val feedbackDueDay: Int = 0,
    /** Nobody owes this app the reader's tonight: marked down by its owner, or let off. */
    @SerialName("off_tonight") val offTonight: Boolean = false,
    /** It came back to the run tonight, or the reader's own did: nothing owed, and open to test. */
    @SerialName("optional_tonight") val optionalTonight: Boolean = false,
    /** Nights its owner can still mark it down; on the owner's own seat only. */
    @SerialName("downs_left") val downsLeft: Int = 0,
    /** How often its owner can still change [notes] today; on their own seat only, null when not known. */
    @SerialName("sign_in_changes_left") val signInChangesLeft: Int? = null,
    /** Quiet skips this account has of this app, from nights its owner left this account's unopened. */
    val skips: Int = 0,
    /** The day this seat's own run starts on: 1 unless the team put it in part-way through. */
    @SerialName("first_night") val firstNight: Int = 1,
    /** Tix taken for this seat and given back for it; -1 from an older server that does not say. */
    val charged: Int = -1,
    val refunded: Int = -1,
    /** When it was taken out of the run (ISO time), for every member; null while it is in. */
    @SerialName("out_at") val outAt: String? = null,
    /** The owner's appeal to get it back, on their own seat only; null when there is none. */
    val appeal: ApiAppeal? = null,
    /**
     * Whether the owner of a seat taken out may still ask to get it back, and why not in words:
     * the run is over for them, the app is in another crew now, or an appeal already exists.
     * True from an older server that does not say.
     */
    @SerialName("can_appeal") val canAppeal: Boolean = true,
    @SerialName("appeal_blocked") val appealBlocked: String = "",
    @SerialName("created_at") val createdAt: String,
    @SerialName("owner_name_key") val ownerNameKey: String = "",
    @SerialName("out_reason_key") val outReasonKey: String = "",
    @SerialName("out_reason_args") val outReasonArgs: JsonElement? = null,
    @SerialName("appeal_blocked_key") val appealBlockedKey: String = "",
    @SerialName("appeal_blocked_args") val appealBlockedArgs: JsonElement? = null,
    /** The testers group it takes to install this app. */
    @SerialName("tester_group") val testerGroup: String = FIRST_GROUP,
)

@Serializable
data class ApiAppeal(
    /** waiting, accepted, refused, or closed (the run ended before an answer). */
    val state: String,
    val text: String = "",
    /** The team's reason, when it refused. */
    val answer: String = "",
    @SerialName("answer_key") val answerKey: String = "",
    @SerialName("answer_args") val answerArgs: JsonElement? = null,
)

@Serializable
data class AppealIn(
    val text: String,
)

@Serializable
data class ApiCrew(
    val id: String,
    val number: Int,
    val name: String,
    val state: String,
    /** Confirmed seats. A seat still being checked is somebody's intention, not a place filled. */
    val filled: Int,
    /** Seats holding a place either way, which is what decides whether there is room. */
    val taken: Int,
    /** Those seats' app icons, confirmed first; empty where an app has none. Never names. */
    val icons: List<String> = emptyList(),
    /** The crew's own size: 16 for a new one, 15 for one from before the server said. Never assumed. */
    val seats: Int = 15,
    /** The crew's own length: 14 unless the team extended it. Never assumed. */
    @SerialName("run_days") val runDays: Int = 14,
    /** This account's own day of the fortnight. Zero before their own midnight. */
    val day: Int = 0,
    /** The day this account's own run starts on: 1 unless the team put its app in part-way through. */
    @SerialName("first_night") val firstNight: Int = 1,
    @SerialName("starts_in_ms") val startsInMs: Long = 0,
    @SerialName("my_seat_id") val mySeatId: String? = null,
    @SerialName("filled_at") val filledAt: String? = null,
    @SerialName("created_at") val createdAt: String,
    /** Only sent for a crew this account is in. */
    val members: List<ApiSeat> = emptyList(),
    /** When a filling crew will probably be full (an ISO time); null with no estimate or an older server. */
    @SerialName("likely_full_at") val likelyFullAt: String? = null,
    /** What the estimate rests on: "pace" (recent crews) or "new" (no history yet); null from an older server. */
    @SerialName("likely_basis") val likelyBasis: String? = null,
    /** For a done crew: until when its full detail (nights, pictures) is kept, and whether it is gone. */
    @SerialName("details_until") val detailsUntil: String? = null,
    val pruned: Boolean = false,
    /** The crew's chat: off, open, read_only or gone; off from a server without chat. */
    @SerialName("chat_state") val chatState: String = "off",
    /** Others' messages not read yet; bot lines never count. */
    @SerialName("chat_unread") val chatUnread: Int = 0,
    @SerialName("chat_muted") val chatMuted: Boolean = false,
    /** The crew's volunteers, for its members; never in [members], so older builds never see them. */
    val volunteers: List<ApiVolunteerRow> = emptyList(),
    /** The reader's own volunteer spot here, when that is how they are in it. */
    val volunteer: ApiVolunteerMe? = null,
    /** Somebody holds a volunteer spot while they install the apps, never who; and how many do. */
    @SerialName("setting_up") val settingUp: Boolean = false,
    @SerialName("setting_up_count") val settingUpCount: Int? = null,
    /** Sent to a volunteer: whether they may report apps here. Null from an older server, which means no. */
    @SerialName("can_report") val canReport: Boolean? = null,
)

@Serializable
data class CrewList(
    val mine: List<ApiCrew> = emptyList(),
    /** The crew a new seat would go into, or null if there is nowhere to go. */
    val open: ApiCrew? = null,
    /** Why a seat cannot be taken right now, in words the screen can show as they arrive. */
    val blocked: String? = null,
    /** The crew this account's waiting app is in, when that is why a seat is blocked; null from an older server. */
    @SerialName("blocked_crew") val blockedCrew: String? = null,
    /** Crews this account volunteers in, each with its [ApiCrew.volunteer]; empty from an older server. */
    val volunteering: List<ApiCrew> = emptyList(),
    @SerialName("blocked_key") val blockedKey: String = "",
    @SerialName("blocked_args") val blockedArgs: JsonElement? = null,
)
