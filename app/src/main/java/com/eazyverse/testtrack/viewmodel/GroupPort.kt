package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.data.DebugOverrides
import com.eazyverse.testtrack.data.GateResult
import com.eazyverse.testtrack.data.GroupGate
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.TesterGroups

/** What the view model needs from the outside: the account, the groups, the answer and where a yes is kept. */
internal interface GroupPort {
    val email: String?

    /** The key of the group new people are asked to join. */
    val current: String

    /** The keys of every group that is not retired. */
    val inUse: List<String>

    fun member(group: String): Boolean

    /** Ask the server which groups there are, so [current] and the addresses are up to date. */
    suspend fun refresh()

    /** The address of [group] is known, so the way to join can be shown at once. */
    fun hasAddress(group: String): Boolean

    /** [afterJoin]: this look follows the person acting on the join steps (not a gate, launch or quiet look). */
    suspend fun check(
        afterJoin: Boolean,
        group: String,
    ): GateResult

    fun saveMember(
        group: String,
        value: Boolean,
    )
}

/** The real thing. A yes reads as a no while the debug switch "Force not in testers group" is on. */
internal object LivePort : GroupPort {
    override val email: String? get() = Session.email
    override val current: String get() = TesterGroups.current
    override val inUse: List<String> get() = TesterGroups.inUse

    override fun member(group: String): Boolean = Session.isGroupMember(group)

    override suspend fun refresh() = TesterGroups.refresh()

    override fun hasAddress(group: String): Boolean = TesterGroups.emailOf(group).isNotEmpty()

    override suspend fun check(
        afterJoin: Boolean,
        group: String,
    ): GateResult = DebugOverrides.group(GroupGate.check(afterJoin, group))

    override fun saveMember(
        group: String,
        value: Boolean,
    ) = Session.updateMember(group, value)
}
