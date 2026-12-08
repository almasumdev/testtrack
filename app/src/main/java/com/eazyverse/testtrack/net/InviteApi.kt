package com.eazyverse.testtrack.net

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The member's invite link and what the server pays for it. The numbers come from the server, so a
 * change there needs no app build. See the backend's app/schemas/invite.py.
 */

/** Their code, the tix each side gets, the sender's cap, and how many rewards the cap has used. */
@Serializable
data class InviteInfo(
    val code: String = "",
    @SerialName("reward_new") val rewardNew: Int = 0,
    @SerialName("reward_inviter") val rewardInviter: Int = 0,
    @SerialName("monthly_cap") val monthlyCap: Int = 0,
    @SerialName("paid_recent") val paidRecent: Int = 0,
    /** Invites that joined and have not started a crew yet. */
    val waiting: Int = 0,
    /** The rolling days the cap counts over; the server's default until it sends it. */
    @SerialName("cap_days") val capDays: Int = 30,
    /** Days a new member has to start a crew; the server's default until it sends it. */
    @SerialName("start_days") val startDays: Int = 60,
    /** Everyone who joined from this member's link. */
    val invited: Int = 0,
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
    @SerialName("you_got") val youGot: Int = 0,
    @SerialName("they_got") val theyGot: Int = 0,
    @SerialName("closed_at") val closedAt: String? = null,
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
