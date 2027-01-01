package com.eazyverse.testtrack.net

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/*
 * Changing the Google account of one TestTrack account, over the wire.
 *
 * A call whose answer was lost is made again with the same body. The bodies hold sign-in tokens, so
 * they are plain classes (no toString that would print one) and are never kept.
 */

/** The two sign-ins and whose account it is: the check's body. */
@Serializable
class AccountProofsIn(
    @SerialName("old_id_token") val oldIdToken: String,
    @SerialName("new_id_token") val newIdToken: String,
    @SerialName("user_id") val userId: String,
)

@Serializable
class AccountChangeIn(
    @SerialName("old_id_token") val oldIdToken: String,
    @SerialName("new_id_token") val newIdToken: String,
    @SerialName("user_id") val userId: String,
    @SerialName("device_fp") val deviceFp: String,
    /** This phone's, so it is not told that it was signed out. */
    @SerialName("push_token") val pushToken: String,
)

@Serializable
class AccountUndoIn(
    @SerialName("id_token") val idToken: String,
    @SerialName("device_fp") val deviceFp: String,
    @SerialName("push_token") val pushToken: String,
    /** The account this phone means, where it knows: a change of another one is then refused. */
    @SerialName("user_id") val userId: String? = null,
)

/** What a change would do, before it is made. */
@Serializable
data class AccountCheck(
    @SerialName("new_email") val newEmail: String = "",
    /** The new Google account has an empty TestTrack account, which is closed. */
    @SerialName("closes_empty") val closesEmpty: Boolean = false,
    @SerialName("closed_tix") val closedTix: Int = 0,
    @SerialName("crews_running") val crewsRunning: Int = 0,
    /** The keys of the testers groups the new address would still have to join. */
    @SerialName("tester_groups") val testerGroups: List<String> = emptyList(),
    @SerialName("undo_days") val undoDays: Int = 14,
    @SerialName("wait_days") val waitDays: Int = 30,
)

/** A new session after a change or an undo, under the address the account has now. */
@Serializable
class AccountTokens(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Int = 0,
    val email: String = "",
    @SerialName("undo_until") val undoUntil: String? = null,
)

suspend fun Api.accountCheck(body: AccountProofsIn): AccountCheck = post("/auth/account/check", body, authed = false)

/** No answer within [limitMs] is a failed call, whatever the server made of it. */
suspend fun Api.accountChange(
    body: AccountChangeIn,
    limitMs: Long,
): AccountTokens = send(json.encodeToString(body).posted("/auth/account/change", limitMs), authed = false)

suspend fun Api.accountUndo(
    body: AccountUndoIn,
    limitMs: Long,
): AccountTokens = send(json.encodeToString(body).posted("/auth/account/undo", limitMs), authed = false)

/** Who this session is, for somebody waiting on the answer. */
suspend fun Api.meSoon(limitMs: Long): Me = send(CallLimit.on(Request.Builder().url(url("/me")).get(), limitMs))

private fun String.posted(
    path: String,
    limitMs: Long,
): Request.Builder = CallLimit.on(Request.Builder().url(Api.url(path)).post(toRequestBody(Api.JSON)), limitMs)
