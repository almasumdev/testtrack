package com.eazyverse.testtrack.net

import androidx.annotation.StringRes
import com.eazyverse.testtrack.domain.tr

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

    /** An older server without this route: a 404 or 405 with no code of ours, which reads as "unknown". */
    val isMissingRoute: Boolean get() = code == "unknown" && status in setOf(404, 405)
}

/** Runs [call]; an older server without its route is said in the words of [line] rather than its own. */
internal suspend fun <T> saidIfMissing(
    @StringRes line: Int,
    call: suspend () -> T,
): T =
    try {
        call()
    } catch (e: ApiError) {
        throw if (e.isMissingRoute) ApiError(e.status, e.code, tr(line)) else e
    }
