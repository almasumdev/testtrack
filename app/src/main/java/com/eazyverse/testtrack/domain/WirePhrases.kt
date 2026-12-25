package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.R

/*
 * The fixed reasons this app sends, and shows to other members. What is sent and stored is always
 * the English in [WireReason.wire], whatever language the phone is in, so it reads the same to the
 * server and to the team; what is on screen is [WireReason.label].
 */

enum class WireReason(
    /** Sent to the server and matched when read back. Never translated, never reworded. */
    val wire: String,
    private val shown: Int,
) {
    NO_REVIEW("No review on Google Play", R.string.common_reason_no_review),
    WRONG_SCREENSHOT("The screenshot is of something else", R.string.common_reason_wrong_screenshot),
    TEXT_DIFFERS("The text isn't what's on Play", R.string.common_reason_text_differs),
    TEXT_WEAK("The text is too short or off topic", R.string.common_reason_text_weak),
    WONT_INSTALL("It won't install from Play", R.string.common_reason_wont_install),
    UNAVAILABLE("Play says it isn't available", R.string.common_reason_unavailable),
    EMPTY_LINK("The testers link shows nothing", R.string.common_reason_empty_link),
    OLD_ANDROID("It needs a newer Android", R.string.common_reason_old_android),
    CRASHES("It crashes when it opens", R.string.common_reason_crashes),
    SIGN_IN("The sign-in details don't work", R.string.common_reason_sign_in),
    FREEZES("It freezes or never loads", R.string.common_reason_freezes),
    WRONG_APP("It's not the app that was listed", R.string.common_reason_wrong_app),

    /** A choice on a list only: a report of it is its details alone. */
    OTHER("Something else", R.string.common_reason_other),
    ;

    /** The words on this phone. */
    val label: String get() = tr(shown)

    companion object {
        /** What a refused review can be missing. */
        val REFUSAL = listOf(NO_REVIEW, WRONG_SCREENSHOT, TEXT_DIFFERS, TEXT_WEAK)

        /** Why an app in a crew did not install. */
        val INSTALL = listOf(WONT_INSTALL, UNAVAILABLE, EMPTY_LINK, OLD_ANDROID)

        /** What can be wrong with an app in a crew. */
        val REPORT = INSTALL + listOf(CRASHES, SIGN_IN, FREEZES, WRONG_APP)
    }
}

/**
 * [said] in this phone's words where it is made of the app's own reasons, and as it was written
 * otherwise. A report is one reason, with any details after ": ". A refusal is the problems ticked,
 * then any words of the owner's own, joined with ". ".
 */
fun shownPhrase(said: String): String {
    WireReason.REPORT.forEach { reason ->
        if (said == reason.wire) return reason.label
        if (said.startsWith("${reason.wire}: ")) {
            return tr(R.string.common_reason_with_note, reason.label, said.substring(reason.wire.length + 2))
        }
    }
    return shownRefusal(said)
}

private fun shownRefusal(said: String): String {
    WireReason.REFUSAL.forEach { reason ->
        if (said == reason.wire) return reason.label
        if (said.startsWith("${reason.wire}. ")) {
            return tr(R.string.common_reason_then, reason.label, shownRefusal(said.substring(reason.wire.length + 2)))
        }
    }
    return said
}
