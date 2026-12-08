package com.eazyverse.testtrack.domain

import java.net.URLDecoder
import java.net.URLEncoder

/** TestTrack's own package on Google Play. The release one, also in a debug build. */
const val PLAY_PACKAGE = "com.eazyverse.testtrack"

/** The Play referrer key that carries the inviter's code. */
const val INVITE_PARAM = "tt_invite"

/**
 * The URL name of the Play custom store listing for invite links ("shared-links" in Play Console).
 * Blank would mean the link has no listing parameter.
 */
const val INVITE_LISTING = "shared-links"

private val CODE_SHAPE = Regex("^[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{8}$")

/**
 * The Play link a member shares. With a [code] it carries the invite in Play's referrer parameter,
 * so the new phone can read it once after install. Without one it is the plain listing link.
 * Pure on purpose (java.net only), so the desk tests cover it.
 */
fun inviteLink(
    packageName: String,
    code: String?,
    listing: String = INVITE_LISTING,
): String {
    val base = "https://play.google.com/store/apps/details?id=$packageName"
    if (code.isNullOrBlank()) return base
    val referrer = "utm_source=invite&utm_medium=app&utm_campaign=invite_a_developer&$INVITE_PARAM=$code"
    val encoded = URLEncoder.encode(referrer, "UTF-8")
    val tail = if (listing.isBlank()) "" else "&listing=$listing"
    return "$base&referrer=$encoded$tail"
}

/**
 * The invite code inside a Play install referrer, or null for an organic install, a blank string or
 * anything that is not a code. The server is the judge of the code; this only keeps junk off the wire.
 */
fun inviteCodeFrom(referrer: String?): String? {
    if (referrer.isNullOrBlank()) return null
    val text = if ('=' !in referrer && "%3D" in referrer.uppercase()) decodeOnce(referrer) ?: return null else referrer
    for (pair in text.split('&')) {
        val at = pair.indexOf('=')
        if (at < 0) continue
        if (pair.substring(0, at) != INVITE_PARAM) continue
        val value = pair.substring(at + 1).trim().uppercase()
        if (CODE_SHAPE.matches(value)) return value
    }
    return null
}

private fun decodeOnce(text: String): String? =
    try {
        URLDecoder.decode(text, "UTF-8")
    } catch (_: IllegalArgumentException) {
        null
    }

/**
 * The words that go with the link in the share sheet. They speak only about what the new person
 * gets, never what the sender gets, never mention installing, and never promise production access.
 * [rewardNew] is the new member's tix, or null when it is not known.
 */
fun inviteShareText(
    link: String,
    rewardNew: Int?,
): String {
    val intro = "I use TestTrack to run Google Play closed tests with other developers."
    return if (rewardNew != null) {
        "$intro Join with my link and you get $rewardNew tix when your first crew finishes: $link"
    } else {
        "$intro Get it here: $link"
    }
}
