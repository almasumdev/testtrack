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
)

/** The signed-in member's invite code and terms. The server makes the code on first use. */
suspend fun Api.invite(): InviteInfo = get("/me/invite")
