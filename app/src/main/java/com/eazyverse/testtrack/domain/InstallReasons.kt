package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.R

/*
 * The reasons a tester gives for an app that will not install, in a few words for a chip.
 *
 * The server sends each reason's code and a short label. A code this app knows is said in its own
 * words, so the chips follow the app's language; the server's label stands in for a newer code.
 */

private val shortLabels =
    mapOf(
        "not_in_group" to R.string.circle_install_not_in_group,
        "no_install_button" to R.string.circle_install_no_button,
        "not_in_country" to R.string.circle_install_country,
        "not_for_phone" to R.string.circle_install_phone,
        "not_found" to R.string.circle_install_not_found,
        "device" to R.string.circle_install_android,
        "stuck_install" to R.string.circle_install_stuck,
        "crashes" to R.string.circle_install_crashes,
        "sign_in" to R.string.circle_install_sign_in,
        "other" to R.string.common_reason_other,
        // No longer offered, but old reports carry it.
        "not_available" to R.string.circle_install_unavailable,
    )

/**
 * The short label of a report: the app's own for its [reason] code, else what the server [sent],
 * else the full [label]. Never blank.
 */
fun installShortLabel(
    reason: String,
    label: String,
    sent: String = "",
): String = shortLabels[reason]?.let { tr(it) } ?: sent.ifBlank { label }
