package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.CHECKS_PAUSED
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.ApiError
import java.net.URI
import java.net.URLDecoder

/*
 * Finding an app on Play by what somebody pasted: the package in a link, and what to say when Play
 * would not show it. Used by Add an app.
 */

/** Display information only; colours and actions stay in the screen. */
data class AskFailure(
    val title: String,
    val detail: String,
    val invalidLink: Boolean = false,
    /** Picking the app from this phone is offered instead: our lookup is down, or Play is slow to show it. */
    val pickInstead: Boolean = false,
    /** The fault is ours, not their app's, so it is said in amber rather than red. */
    val ours: Boolean = pickInstead,
)

/** A refused action under [title], unless [key] says Play checks are paused, which has a title of its own. */
fun actionFailure(
    title: String,
    message: String,
    key: String,
): AskFailure = if (key == CHECKS_PAUSED) pausedFailure(message) else AskFailure(title, message)

/** Paused Play checks, in the server's words: amber under a neutral title, wherever they come up. */
private fun pausedFailure(
    message: String,
    pickInstead: Boolean = false,
) = AskFailure(tr(R.string.apps_play_paused_title), message, pickInstead = pickInstead, ours = true)

fun lookupFailure(
    error: Throwable,
    closed: Boolean = false,
): AskFailure =
    when {
        error !is ApiError -> AskFailure(tr(R.string.apps_lookup_offline_title), tr(R.string.apps_lookup_offline_body))
        // The pause says itself, whatever its code: it is not Play being down. Picking a closed app
        // from the phone needs no Play, so that way stays open.
        error.key == CHECKS_PAUSED -> pausedFailure(error.message, pickInstead = closed)
        error.code == "package_unreadable" ->
            AskFailure(
                tr(R.string.apps_lookup_link_title),
                tr(R.string.apps_lookup_link_body),
                invalidLink = true,
            )
        error.code == "listing_not_found" ->
            AskFailure(
                tr(R.string.apps_lookup_not_found_title),
                tr(R.string.apps_lookup_not_found_body),
                invalidLink = true,
            )
        // Usually the testers group missing from the track, but Play can take hours to show a
        // closed track once the group is added, so the owner can still go on, warned.
        error.code == "listing_not_visible" ->
            AskFailure(
                tr(R.string.apps_lookup_hidden_title),
                tr(R.string.apps_lookup_hidden_body),
                pickInstead = true,
                ours = false,
            )
        error.code == "listing_unavailable" && closed ->
            AskFailure(
                tr(R.string.apps_lookup_down_title),
                tr(R.string.apps_lookup_down_body),
                pickInstead = true,
            )
        error.code == "listing_unavailable" -> AskFailure(tr(R.string.apps_lookup_unavailable_title), error.message)
        else -> AskFailure(tr(R.string.apps_lookup_other_title), error.message)
    }

private val PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

/**
 * The package name in what was pasted, accepted exactly as the server's app/services/packages.py
 * accepts it: a bare package name, or a play.google.com or market link carrying `?id=`.
 */
fun packageFrom(query: String): String? {
    val text = query.trim()
    if (PACKAGE_NAME.matches(text) && text.length <= 255) return text
    val uri = runCatching { URI(if ("//" in text) text else "https://$text") }.getOrNull() ?: return null
    if (uri.host !in setOf("play.google.com", "market.android.com") && uri.scheme != "market") return null
    val id =
        uri.rawQuery
            .orEmpty()
            .split('&')
            .firstOrNull { it.startsWith("id=") }
            ?.removePrefix("id=")
            ?.let { URLDecoder.decode(it, "UTF-8") }
            ?.trim()
            .orEmpty()
    return id.takeIf { PACKAGE_NAME.matches(it) && it.length <= 255 }
}
