package com.eazyverse.testtrack.domain

/**
 * What the You page says about inviting: the row's one line, and the plain terms the sender reads
 * before the share sheet opens. [terms] is the opening sentence first, then the rules under it.
 */
data class InviteRow(
    val line: String,
    val terms: List<String>,
    /** "3 joined, 1 waiting for a first crew" for the list row; null when nobody has joined. */
    val people: String? = null,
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
    invited: Int = 0,
    waiting: Int = 0,
): InviteRow {
    val capped = monthlyCap > 0 && paidRecent >= monthlyCap
    val line =
        when {
            capped -> "Friends still get $rewardNew tix when their first crew starts"
            rewardNew == rewardInviter -> "They get $rewardNew tix when their first crew starts, and so can you"
            else -> "They get $rewardNew tix when their first crew starts, and you can get $rewardInviter"
        }
    val pay =
        when {
            capped -> "When their first crew starts, they get $rewardNew tix."
            rewardNew == rewardInviter ->
                "When their first crew starts, they get $rewardNew tix, and so do you if you are under your invite limit."
            else ->
                "When their first crew starts, they get $rewardNew tix, and you get $rewardInviter tix if you are under your invite limit."
        }
    val limit =
        if (capped) {
            "You can be paid for at most $monthlyCap invites in any $capDays days. You have reached that for now, so only they get tix this time."
        } else {
            "You can be paid for at most $monthlyCap invites in any $capDays days. They still get their tix."
        }
    val people =
        when {
            invited <= 0 -> null
            waiting <= 0 -> "$invited joined"
            else -> "$invited joined, $waiting waiting for a first crew"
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
        people,
    )
}
