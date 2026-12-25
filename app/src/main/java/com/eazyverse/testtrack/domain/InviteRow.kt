package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.R

/**
 * What the You page and the Invite a developer page say about inviting: the row's one line, and the
 * three plain lines under "How invites pay".
 */
data class InviteRow(
    val line: String,
    val terms: List<String>,
)

/**
 * The row and its terms from the numbers the server sends, so a change there needs no app build.
 * Pure on purpose, so the desk tests cover the wording.
 */
fun inviteRow(
    rewardNew: Int,
    startDays: Int,
): InviteRow =
    InviteRow(
        line = tr(R.string.you_invite_row_line, trn(R.plurals.common_tix, rewardNew)),
        terms =
            listOf(
                tr(R.string.you_invite_term_share),
                trn(R.plurals.you_invite_term_join, startDays),
                tr(R.string.you_invite_term_pay, trn(R.plurals.common_tix, rewardNew)),
            ),
    )
