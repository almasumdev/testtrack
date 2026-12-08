package com.eazyverse.testtrack.domain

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
        line = "You both get $rewardNew tix when their first crew finishes",
        terms =
            listOf(
                "Share your link with a developer who is new to TestTrack.",
                "They sign up on a new phone and join their first crew within $startDays days.",
                "When that crew finishes with their app still in it, you both get $rewardNew tix.",
            ),
    )
