package com.eazyverse.testtrack.net

/** The server's sentence keys the app looks for, whatever code they come with. */
const val MOVE_NOT_VISIBLE = "app.move_not_visible"
const val CHECKS_PAUSED = "play.checks_paused"

/**
 * Something the API refused, with the reason it gave.
 *
 * Carries the stable code as well as the sentence, because a screen that wants to react to one
 * particular refusal should match on the code. Matching on the message means a reworded string
 * silently changes behaviour.
 */
class ApiError(
    val status: Int,
    val code: String,
    override val message: String,
    /** What else the server said about the refusal, such as `crew_name` or `have`; empty when nothing. */
    val details: Map<String, String> = emptyMap(),
    /** The server's own English, where [message] is in the phone's language. */
    val english: String = message,
    /** The sentence's wording key; blank where the server sent none. */
    val key: String = "",
) : Exception(message) {
    /** What logs and crash reports print: English, whatever the phone's language. */
    override fun getLocalizedMessage(): String = english

    /** The session is gone or was never valid. The one case worth handling everywhere. */
    val isAuth: Boolean get() = status == 401 || code == "unauthenticated" || code == AccountGone.CODE
}
