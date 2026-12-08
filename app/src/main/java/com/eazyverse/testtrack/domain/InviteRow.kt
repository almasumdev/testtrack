package com.eazyverse.testtrack.domain

/**
 * What the You page says about inviting: the row's one line, and the plain terms the sender reads
 * before the share sheet opens. [terms] is the opening sentence first, then the rules under it.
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
    rewardInviter: Int,
    monthlyCap: Int,
    paidRecent: Int,
    capDays: Int,
    startDays: Int,
): InviteRow {
    val capped = monthlyCap > 0 && paidRecent >= monthlyCap
    val line =
        when {
            capped -> "Friends still get $rewardNew tix when their first crew starts"
            rewardNew == rewardInviter -> "$rewardNew tix each when their first crew starts"
            else -> "You get $rewardInviter tix and they get $rewardNew when their first crew starts"
        }
    val pay =
        if (rewardNew == rewardInviter) {
            "You both get $rewardNew tix when their first crew starts."
        } else {
            "You get $rewardInviter tix and they get $rewardNew tix when their first crew starts."
        }
    val limit =
        if (capped) {
            "You can be paid for at most $monthlyCap invites in any $capDays days. You have reached that for now, so only they get tix this time."
        } else {
            "You can be paid for at most $monthlyCap invites in any $capDays days. They still get their tix."
        }
    return InviteRow(
        line,
        listOf(
            "Send your link to a developer friend.",
            "$pay Installing or signing up earns nothing.",
            "They have $startDays days after joining to start a crew.",
            limit,
            "Each phone can be invited once.",
        ),
    )
}
