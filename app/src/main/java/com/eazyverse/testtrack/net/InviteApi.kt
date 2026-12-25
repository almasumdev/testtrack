package com.eazyverse.testtrack.net

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The member's invite link and what the server pays for it. The numbers come from the server, so a
 * change there needs no app build. See the backend's app/schemas/invite.py.
 */

/** Their code, the tix each side gets, and how their invites stand. Old cap fields are ignored. */
@Serializable
data class InviteInfo(
    val code: String = "",
    @SerialName("reward_new") val rewardNew: Int = 0,
    @SerialName("reward_inviter") val rewardInviter: Int = 0,
    /** Days a new member has to start a first crew; the server's default until it sends it. */
    @SerialName("start_days") val startDays: Int = 60,
    /** How long a crew runs; the server's default until it sends it. */
    @SerialName("crew_days") val crewDays: Int = 14,
    /** Everyone who joined from this member's link. */
    val invited: Int = 0,
    /** Invites that joined and have no crew running yet. */
    val waiting: Int = 0,
    /** Invites whose first crew is running now. */
    @SerialName("in_crew") val inCrew: Int = 0,
    /** The tix this member has been paid for invites. */
    val earned: Int = 0,
)

/** One person who joined from the member's link, and where their invite stands. */
@Serializable
data class InvitedWire(
    val id: String = "",
    val name: String = "",
    val photo: String = "",
    @SerialName("joined_at") val joinedAt: String = "",
    val deadline: String = "",
    val status: String = "",
    /** The day of their crew, 1 to [crewDays], while the status is in_crew; otherwise null. */
    @SerialName("crew_day") val crewDay: Int? = null,
    @SerialName("crew_days") val crewDays: Int = 14,
    @SerialName("you_got") val youGot: Int = 0,
    @SerialName("they_got") val theyGot: Int = 0,
    @SerialName("closed_at") val closedAt: String? = null,
    @SerialName("name_key") val nameKey: String = "",
)

/** The people the member invited, newest first; [more] is true when the server cut the list short. */
@Serializable
data class InvitedList(
    val people: List<InvitedWire> = emptyList(),
    val more: Boolean = false,
)

/** The signed-in member's invite code and terms. The server makes the code on first use. */
suspend fun Api.invite(): InviteInfo = get("/me/invite")

/** The people who joined from the signed-in member's link. */
suspend fun Api.invited(): InvitedList = get("/me/invites")
