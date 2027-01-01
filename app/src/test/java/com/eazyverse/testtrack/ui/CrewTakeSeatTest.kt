package com.eazyverse.testtrack.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** The crew box and the Add menu's Take a seat read one decision. */
class CrewTakeSeatTest {
    private fun face(
        inOpen: Boolean = false,
        blockedCrew: String? = null,
        blocked: String? = null,
        missing: List<JoinStep> = emptyList(),
        moveRow: Boolean = false,
    ) = crewBoxFace(inOpen, blockedCrew, blocked, missing, moveRow)

    @Test
    fun `nothing missing takes the seat as the box's button does`() {
        assertEquals(CrewBoxFace.Terms, face())
        assertEquals(TakeSeatMove.TAKE_SEAT, takeSeatMove(face()))
    }

    @Test
    fun `already in the filling crew goes to the lobby, whatever else holds`() {
        val mine = face(inOpen = true, blockedCrew = "7", blocked = "Wait", missing = listOf(JoinStep.APP))
        assertEquals(CrewBoxFace.InCrew, mine)
        assertEquals(TakeSeatMove.LOBBY, takeSeatMove(mine))
    }

    @Test
    fun `blocked by a crew comes before the server's sentence and the steps`() {
        val waits = face(blockedCrew = "7", blocked = "Wait", missing = listOf(JoinStep.APP))
        assertEquals(CrewBoxFace.WaitsIn("7"), waits)
        assertEquals(TakeSeatMove.SHOW_BOX, takeSeatMove(waits))
    }

    @Test
    fun `an older server's sentence shows the box`() {
        val waits = face(blocked = "Wait", missing = listOf(JoinStep.GROUP))
        assertEquals(CrewBoxFace.Waiting("Wait"), waits)
        assertEquals(TakeSeatMove.SHOW_BOX, takeSeatMove(waits))
    }

    @Test
    fun `only the app missing opens the sheet of apps`() {
        assertEquals(TakeSeatMove.TAKE_SEAT, takeSeatMove(face(missing = listOf(JoinStep.APP))))
    }

    @Test
    fun `only the group missing runs the group check`() {
        assertEquals(TakeSeatMove.JOIN_GROUP, takeSeatMove(face(missing = listOf(JoinStep.GROUP))))
    }

    @Test
    fun `anything else missing shows the checklist`() {
        listOf(
            listOf(JoinStep.SIGN_IN),
            listOf(JoinStep.TIX),
            listOf(JoinStep.GROUP, JoinStep.APP),
            listOf(JoinStep.APP, JoinStep.TIX),
        ).forEach { steps ->
            assertEquals(CrewBoxFace.Missing(steps), face(missing = steps))
            assertEquals(TakeSeatMove.SHOW_BOX, takeSeatMove(face(missing = steps)))
        }
    }

    @Test
    fun `with the move row up the group is its to ask, not the box's`() {
        // The box then offers the seat, and its button asks for the group first.
        assertEquals(CrewBoxFace.Terms, face(missing = listOf(JoinStep.GROUP), moveRow = true))
        assertEquals(
            CrewBoxFace.Missing(listOf(JoinStep.APP)),
            face(missing = listOf(JoinStep.GROUP, JoinStep.APP), moveRow = true),
        )
    }
}
