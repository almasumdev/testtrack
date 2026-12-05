package com.eazyverse.testtrack.domain

/*
 * The reasons a tester gives for an app that will not install, in a few words for a chip.
 *
 * The server sends each reason's short label. This map stands in for a server that does not yet,
 * so the developer's chips read the same either way.
 */

private val shortLabels =
    mapOf(
        "not_in_group" to "Testers link doesn't let me in",
        "no_install_button" to "No Install button on Play",
        "not_in_country" to "Not available in my country",
        "not_for_phone" to "Not available for my phone",
        "not_found" to "Play can't find the app",
        "device" to "Needs a newer Android",
        "stuck_install" to "Stuck on pending",
        "crashes" to "Crashes when it opens",
        "sign_in" to "Sign-in doesn't work",
        "other" to "Something else",
        // No longer offered, but old reports carry it.
        "not_available" to "Not available on Play",
    )

/**
 * The short label of a report: what the server sent, else the local one for its [reason] code, else
 * the full [label]. Never blank.
 */
fun installShortLabel(
    reason: String,
    label: String,
    sent: String = "",
): String = sent.ifBlank { shortLabels[reason] ?: label }
