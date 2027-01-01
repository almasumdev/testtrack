package com.eazyverse.testtrack.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which snack shows when several were posted. */
class SnacksTest {
    private val review = Snack("Saved. It sends once you are online.", SnackTone.OFFLINE, sticky = true, key = "review")
    private val checking = Snack("Checking Play", sticky = true, key = "play")

    private fun said() = Snacks.showing?.text

    @After fun quiet() = Snacks.clear()

    @Test fun `two that stay each come back when the other goes`() {
        Snacks.show(review)
        Snacks.show(checking)
        assertEquals(checking.text, said())
        // The answer takes the place of its own wait only.
        Snacks.show(Snack("Up to date", key = "play"))
        assertEquals("Up to date", said())
        Snacks.gone(Snacks.shown!!.id)
        assertEquals(review.text, said())

        Snacks.show(checking)
        Snacks.show(review)
        assertEquals(review.text, said())
        Snacks.dismiss("review")
        assertEquals(checking.text, said())
        Snacks.dismiss("play")
        assertNull(said())
    }

    @Test fun `the same one said again does not pile up`() {
        Snacks.show(review)
        Snacks.show(review)
        Snacks.dismiss("review")
        assertNull(said())
        Snacks.show(Snack("One", sticky = true))
        Snacks.show(Snack("Two", sticky = true))
        Snacks.gone(Snacks.shown!!)
        assertNull(said())
    }

    @Test fun `a passing one leaves those that stay alone`() {
        Snacks.show(checking)
        Snacks.info("Copied")
        assertEquals("Copied", said())
        Snacks.gone(Snacks.shown!!.id)
        assertEquals(checking.text, said())
    }
}
