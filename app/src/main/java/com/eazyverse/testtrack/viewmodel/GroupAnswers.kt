package com.eazyverse.testtrack.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eazyverse.testtrack.data.GateResult

/** What the server's answers have said about the groups of the signed in account, for [MembershipViewModel]. */
internal class GroupAnswers(
    private val port: GroupPort,
    private val clock: () -> Long,
) {
    /** The groups the server said this account is not on, this run. A no is never kept on the phone. */
    private var out by mutableStateOf(emptySet<String>())
    private var outFor by mutableStateOf<String?>(null)
    private val outAt = HashMap<String, Long>()

    /**
     * The server said this account is not on [group], at [since] or later on the model's clock, and
     * no yes has come since.
     */
    fun knownOut(
        group: String,
        since: Long = Long.MIN_VALUE,
    ): Boolean = group in out && sameAccount(outFor, port.email) && !port.member(group) && (outAt[group] ?: since) >= since

    /** Keep what an answer for the signed in account says about who is outside. */
    fun note(
        asked: String,
        answer: GateResult,
    ) {
        if (!sameAccount(outFor, port.email)) {
            outFor = port.email
            out = emptySet()
        }
        if (answer is GateResult.NotMember) outAt[asked] = clock()
        when (answer) {
            is GateResult.NotMember -> out = out - answer.others + asked
            is GateResult.Member -> out = out - answer.others - asked
            is GateResult.Failed -> Unit
        }
    }

    fun keepOthers(answer: GateResult) {
        val others =
            when (answer) {
                is GateResult.Member -> answer.others
                is GateResult.NotMember -> answer.others
                is GateResult.Failed -> emptySet()
            }
        others.forEach { port.saveMember(it, true) }
    }

    /** Signed out: every no is forgotten. */
    fun clear() {
        out = emptySet()
        outFor = null
    }
}
