package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who is asked to move to the new testers group, for what, and when the dialog opens. */
class GroupMoveTest {
    private fun opening(
        moment: MoveMoment = MoveMoment.AFTER,
        join: JoinFact = JoinFact.OUT,
        appsKnown: Boolean = true,
        appsToMove: Boolean = false,
        memory: MoveMemory = MoveMemory(),
    ) = moveOpening(moment, join, appsKnown, appsToMove, memory)

    @Test
    fun theTargetIsTheNewCurrentGroupOrTheNewerOneBeforeTheSwitch() {
        assertNull(moveTarget("g1", listOf("g1")))
        assertEquals("g2", moveTarget("g1", listOf("g1", "g2")))
        assertEquals("g10", moveTarget("g1", listOf("g1", "g10", "g9")))
        assertEquals("g2", moveTarget("g2", listOf("g1", "g2", "g3")))
        assertEquals("g3", moveTarget("g3", listOf("g2", "g3")))
        assertEquals(MoveMoment.BEFORE, moveMoment("g2", "g1"))
        assertEquals(MoveMoment.AFTER, moveMoment("g2", "g2"))
    }

    @Test
    fun onlyGroupsBeforeTheTargetAreOlder() {
        assertEquals(listOf("g1"), olderGroups("g2", listOf("g1", "g2", "g3")))
        assertEquals(listOf("g1", "g9"), olderGroups("g10", listOf("g1", "g9", "g10")))
        // The first group retired: nobody is told about it.
        assertEquals(emptyList<String>(), olderGroups("g2", listOf("g2")))
    }

    @Test
    fun onlyAFreshStartOrALongAbsenceIsAnOpen() {
        assertTrue(isNewOpen(leftAt = null, now = 5, begun = false))
        assertFalse(isNewOpen(leftAt = null, now = 5, begun = true))
        assertFalse(isNewOpen(leftAt = 100, now = 100 + MOVE_AWAY_MS - 1, begun = true))
        assertTrue(isNewOpen(leftAt = 100, now = 100 + MOVE_AWAY_MS, begun = true))
        // The process was ended and the app brought back soon after.
        assertFalse(isNewOpen(leftAt = 100, now = 200, begun = false))
    }

    @Test
    fun theAppStepHoldsVerifiedClosedOldAppsNotInARunningCrew() {
        val old = MoveAppFacts("a", verified = true, live = false, behind = true)
        assertTrue(old.toMove)
        assertTrue(old.copy(crew = "waiting").toMove)
        assertFalse(old.copy(crew = "starting").toMove)
        assertFalse(old.copy(crew = "testing").toMove)
        assertFalse(old.copy(verified = false).toMove)
        assertFalse(old.copy(live = true).toMove)
        assertFalse(old.copy(behind = false).toMove)
    }

    @Test
    fun aListedAppThatMovedStaysAsDoneInItsPlace() {
        val old = MoveAppFacts("a", verified = true, live = false, behind = true)
        val apps =
            listOf(
                old.copy(behind = false),
                old.copy(id = "b"),
                old.copy(id = "c", behind = false),
                old.copy(id = "d", crew = "testing"),
            )
        assertEquals(listOf("a" to true, "b" to false), moveList(apps, setOf("a", "b", "d")))
    }

    @Test
    fun anUnknownAnswerOpensNothing() {
        assertEquals(MoveOpening.NOTHING, opening(join = JoinFact.UNKNOWN, appsToMove = true))
        // Before the switch there is no app step to wait for.
        assertEquals(MoveOpening.ASK, opening(moment = MoveMoment.BEFORE, appsKnown = false))
        assertEquals(MoveOpening.ASK, opening())
        assertEquals(MoveOpening.ASK, opening(join = JoinFact.IN, appsToMove = true))
        assertEquals(MoveOpening.NOTHING, opening(moment = MoveMoment.BEFORE, join = JoinFact.IN, appsToMove = true))
    }

    @Test
    fun appsThatCouldNotBeReadLeaveOnlyTheJoinToAskFor() {
        assertEquals(MoveOpening.ASK, opening(appsKnown = false))
        assertEquals(MoveOpening.ASK, opening(appsKnown = false, appsToMove = true))
        assertEquals(MoveOpening.NOTHING, opening(join = JoinFact.UNKNOWN, appsKnown = false))
        // Joined: what is left is not known, so the apps are not asked about and nothing is finished.
        val seen = MoveMemory().shown(listOf("a"))
        assertEquals(MoveOpening.NOTHING, opening(join = JoinFact.IN, appsKnown = false, appsToMove = true, memory = seen))
        assertEquals(MoveOpening.NOTHING, opening(join = JoinFact.IN, appsKnown = false, memory = seen))
        // A stop of the join holds, whatever the apps are.
        val stopped = seen.stop(setOf(MoveStep.JOIN), MoveMoment.AFTER)
        assertEquals(MoveOpening.NOTHING, opening(appsKnown = false, appsToMove = true, memory = stopped))
    }

    @Test
    fun aStopBeforeTheSwitchOnlySilencesTheJoin() {
        val stopped = MoveMemory().shown(emptyList()).stop(setOf(MoveStep.JOIN), MoveMoment.BEFORE)
        assertEquals(MoveOpening.NOTHING, opening(moment = MoveMoment.BEFORE, memory = stopped))
        assertEquals(MoveOpening.NOTHING, opening(memory = stopped))
        assertEquals(MoveOpening.ASK, opening(appsToMove = true, memory = stopped))
        val both = stopped.stop(setOf(MoveStep.JOIN, MoveStep.APPS), MoveMoment.AFTER)
        assertEquals(MoveOpening.NOTHING, opening(appsToMove = true, memory = both))
    }

    @Test
    fun finishedShowsOnceAndOnlyToSomebodyWhoSawTheDialogAndDidNotStopIt() {
        val done = { memory: MoveMemory -> opening(join = JoinFact.IN, memory = memory) }
        assertEquals(MoveOpening.NOTHING, done(MoveMemory()))
        val seen = MoveMemory().shown(listOf("a"))
        assertEquals(MoveOpening.FINISHED, done(seen))
        assertEquals(MoveOpening.NOTHING, done(seen.finish()))
        assertEquals(MoveOpening.NOTHING, done(seen.stop(setOf(MoveStep.JOIN), MoveMoment.BEFORE)))
        assertEquals(setOf("a"), seen.apps)
    }
}
