package com.eazyverse.testtrack.viewmodel

import androidx.lifecycle.SavedStateHandle
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.domain.SyncChange
import com.eazyverse.testtrack.domain.SyncField
import com.eazyverse.testtrack.domain.SyncLook
import com.eazyverse.testtrack.net.ApiApp
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.ui.SnackTone
import com.eazyverse.testtrack.ui.Snacks
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.time.Instant

/** The sync with Play: every answer here is held open by the test, so the order things happen in is the test's. */
class PlaySyncViewModelTest {
    private val words = EnglishWords()

    private data class Save(
        val appId: String,
        val fields: List<SyncField>,
        val kept: List<SyncField>,
        val answer: CompletableDeferred<ApiApp> = CompletableDeferred(),
    )

    private class FakePort : PlaySyncPort {
        override var account: String? = "a@example.com"
        val looks = mutableListOf<Pair<String, CompletableDeferred<SyncLook>>>()
        val saves = mutableListOf<Save>()

        override suspend fun look(appId: String): SyncLook {
            val answer = CompletableDeferred<SyncLook>()
            looks += appId to answer
            return answer.await()
        }

        override suspend fun save(
            appId: String,
            fields: List<SyncField>,
            kept: List<SyncField>,
        ): ApiApp = Save(appId, fields, kept).also { saves += it }.answer.await()
    }

    private val port = FakePort()
    private var saved = SavedStateHandle()

    private var clock = 1_000_000L

    private fun model() = PlaySyncViewModel(port, saved, CoroutineScope(Dispatchers.Unconfined + SupervisorJob()), now = { clock })

    private val icon = SyncChange(SyncField.ICON, "https://a/old", "https://a/new")
    private val name = SyncChange(SyncField.NAME, "Daily Tasks", "Daily Tasks & Habits")
    private val both = SyncLook(listOf(icon, name))
    private val row = ApiApp(id = "one", packageName = "com.example.dailytasks", name = "Daily Tasks & Habits")

    private fun refusal(
        status: Int,
        code: String,
        message: String = "said",
        details: Map<String, String> = emptyMap(),
    ) = ApiError(status, code, message, details)

    private fun said() = Snacks.showing?.text

    private fun tapSnack() = requireNotNull(Snacks.showing?.action).onClick()

    @After fun quiet() = Snacks.clear()

    /** A look asked on the app's page, answered with [look] while that page is still in front. */
    private fun opened(look: SyncLook = both): PlaySyncViewModel =
        model().apply {
            pageShown("one", clear = true)
            check("one")
            port.looks
                .last()
                .second
                .complete(look)
            deliver()
            sheetShown(true)
        }

    private fun answered(
        error: Exception,
        front: Boolean = true,
    ) = model().apply {
        pageShown("one", clear = front)
        check("one")
        port.looks
            .last()
            .second
            .completeExceptionally(error)
        deliver()
    }

    @Test fun `the wait is said until the answer, and a second tap asks nothing`() {
        val vm = model()
        vm.check("one")
        vm.check("one")
        assertEquals(1, port.looks.size)
        assertTrue(vm.working("one"))
        assertEquals("Checking Play. This can take a minute.", said())
        assertTrue(Snacks.showing!!.sticky)
    }

    @Test fun `another app waits for the first one's answer`() {
        val vm = model()
        vm.check("one")
        vm.check("two")
        assertEquals(listOf("one"), port.looks.map { it.first })
        assertFalse(vm.working("two"))
        assertTrue(vm.busy)
        port.looks[0].second.complete(SyncLook(emptyList()))
        // Answered, but nobody has heard it yet.
        vm.check("two")
        assertEquals(1, port.looks.size)
        vm.deliver()
        vm.check("two")
        assertEquals(listOf("one", "two"), port.looks.map { it.first })
    }

    @Test fun `on the page the sheet opens by itself, everything ticked`() {
        val vm = opened()
        assertTrue(vm.sheet!!.open)
        assertEquals(setOf(SyncField.ICON, SyncField.NAME), vm.sheet!!.ticked)
        assertNull(Snacks.showing)
        assertNull(vm.checking)
    }

    @Test fun `left the page, See opens the changes there`() {
        val vm = model()
        vm.pageShown("one", clear = true)
        vm.check("one")
        vm.pageShown("one", clear = false)
        port.looks[0].second.complete(both)
        vm.deliver()
        assertFalse(vm.sheet!!.open)
        assertEquals("Play has changes", said())
        tapSnack()
        val place = SyncPlace("one", SyncOpens.CHANGES)
        assertEquals(place, vm.goTo)
        vm.arrived(place)
        assertNull(vm.goTo)
        assertTrue(vm.sheet!!.open)
    }

    @Test fun `the icon opens changes already found, once their snack has gone`() {
        val vm = model()
        vm.check("one")
        port.looks[0].second.complete(both)
        vm.deliver()
        vm.check("one")
        assertEquals(1, port.looks.size)
        assertTrue(vm.sheet!!.open)
        assertNull(Snacks.showing)
        vm.close()
        // Closed by its owner: that one is over, so Play is asked again.
        vm.check("one")
        assertEquals(2, port.looks.size)
    }

    @Test fun `the icon does not open another app's changes, or another account's`() {
        val vm = model()
        vm.check("one")
        port.looks[0].second.complete(both)
        vm.deliver()
        vm.check("two")
        assertEquals(listOf("one", "two"), port.looks.map { it.first })
        port.looks[1].second.complete(both)
        vm.deliver()
        port.account = "b@example.com"
        vm.check("two")
        assertEquals(3, port.looks.size)
        assertNull(vm.sheet)
    }

    @Test fun `another app's page in front does not get the sheet`() {
        val vm = model()
        vm.check("one")
        vm.pageShown("two", clear = true)
        port.looks[0].second.complete(both)
        vm.deliver()
        assertFalse(vm.sheet!!.open)
        assertEquals("Play has changes", said())
    }

    @Test fun `an old page going away does not take the front from the new one`() {
        val vm = model()
        vm.pageShown("two", clear = true)
        vm.pageShown("one", clear = false)
        assertEquals("two", vm.front)
    }

    @Test fun `nothing changed, and public now`() {
        opened(SyncLook(emptyList()))
        assertEquals("Up to date with Play", said())
        val vm = opened(SyncLook(emptyList(), nowPublic = true))
        assertEquals("Play shows it as public now", said())
        tapSnack()
        assertEquals(SyncPlace("one", SyncOpens.MARK_LIVE), vm.goTo)
    }

    @Test fun `update sends the ticked ones and keeps the rest, once`() {
        val vm = opened()
        vm.toggle(SyncField.NAME)
        vm.save()
        vm.save()
        assertEquals(1, port.saves.size)
        assertEquals(listOf(SyncField.ICON), port.saves[0].fields)
        assertEquals(listOf(SyncField.NAME), port.saves[0].kept)
        vm.toggle(SyncField.NAME)
        assertEquals(setOf(SyncField.ICON), vm.sheet!!.ticked)
        port.saves[0].answer.complete(row)
        assertNull(vm.sheet)
        assertEquals(SyncNews.Saved(row), vm.news)
        // Said once the sheet has slid away.
        assertNull(Snacks.showing)
        vm.sheetShown(false)
        assertEquals("Updated", said())
    }

    @Test fun `keep mine writes nothing and keeps every listed one`() {
        val vm = opened()
        vm.toggle(SyncField.ICON)
        vm.toggle(SyncField.NAME)
        assertTrue(vm.sheet!!.keepsAll)
        vm.save()
        assertEquals(emptyList<SyncField>(), port.saves[0].fields)
        assertEquals(listOf(SyncField.ICON, SyncField.NAME), port.saves[0].kept)
        port.saves[0].answer.complete(row)
        vm.sheetShown(false)
        assertEquals("Kept as it is", said())
    }

    @Test fun `updated and public now are said together`() {
        val vm = opened(both.copy(nowPublic = true))
        vm.save()
        port.saves[0].answer.complete(row)
        vm.sheetShown(false)
        assertEquals("Updated. Play shows it as public now", said())
        assertEquals("Mark it live", Snacks.showing!!.action!!.label)
    }

    @Test fun `closing the sheet sends nothing`() {
        val vm = opened()
        vm.close()
        vm.sheetShown(false)
        assertNull(vm.sheet)
        assertTrue(port.saves.isEmpty())
        assertNull(Snacks.showing)
    }

    @Test fun `no connection keeps the choice, and a new choice clears the line`() {
        val vm = opened()
        vm.toggle(SyncField.NAME)
        vm.save()
        port.saves[0].answer.completeExceptionally(IOException())
        val sheet = vm.sheet!!
        assertEquals("Not saved. Check your connection.", sheet.problem)
        assertFalse(sheet.saving)
        assertEquals(setOf(SyncField.ICON), sheet.ticked)
        vm.toggle(SyncField.NAME)
        assertNull(vm.sheet!!.problem)
        vm.save()
        assertEquals(2, port.saves.size)
    }

    @Test fun `a save closed over fails in a snack that tries again`() {
        val vm = opened()
        vm.save()
        vm.close()
        vm.sheetShown(false)
        assertTrue(vm.working("one"))
        vm.check("two")
        assertEquals(1, port.looks.size)
        port.saves[0].answer.completeExceptionally(IOException())
        assertEquals("Not saved. Check your connection.", said())
        tapSnack()
        port.saves[1].answer.complete(row)
        assertEquals("Updated", said())
    }

    @Test fun `the icon opens a choice that was not saved behind a closed sheet`() {
        val vm = opened()
        vm.toggle(SyncField.NAME)
        vm.save()
        vm.close()
        vm.sheetShown(false)
        port.saves[0].answer.completeExceptionally(IOException())
        vm.check("one")
        assertEquals(1, port.looks.size)
        val sheet = vm.sheet!!
        assertTrue(sheet.open)
        assertEquals("Not saved. Check your connection.", sheet.problem)
        assertEquals(setOf(SyncField.ICON), sheet.ticked)
    }

    @Test fun `the icon opens newer changes found behind a closed sheet`() {
        val vm = opened()
        vm.save()
        vm.close()
        vm.sheetShown(false)
        port.saves[0].answer.completeExceptionally(refusal(409, "sync_expired"))
        port.looks[1].second.complete(SyncLook(listOf(icon)))
        assertEquals("Play has changes", said())
        vm.check("one")
        assertEquals(2, port.looks.size)
        assertTrue(vm.sheet!!.open)
        assertTrue(vm.sheet!!.renewed)
    }

    @Test fun `an expired look is asked again by itself and the same choice saved`() {
        val vm = opened()
        vm.save()
        port.saves[0].answer.completeExceptionally(refusal(409, "sync_expired"))
        assertEquals(2, port.looks.size)
        assertTrue(vm.sheet!!.saving)
        port.looks[1].second.complete(both)
        assertEquals(port.saves[0].fields, port.saves[1].fields)
        port.saves[1].answer.complete(row)
        vm.sheetShown(false)
        assertEquals("Updated", said())
    }

    @Test fun `expired twice is said, not asked a third time`() {
        val vm = opened()
        vm.save()
        port.saves[0].answer.completeExceptionally(refusal(409, "sync_expired"))
        port.looks[1].second.complete(both)
        port.saves[1].answer.completeExceptionally(refusal(409, "sync_expired", "Tap Sync again."))
        assertEquals(2, port.looks.size)
        assertNull(vm.sheet)
        vm.sheetShown(false)
        assertEquals("Tap Sync again.", said())
        assertNull(vm.news)
    }

    @Test fun `expired, and Play has changed since, asks the owner again`() {
        val vm = opened()
        vm.toggle(SyncField.ICON)
        vm.save()
        port.saves[0].answer.completeExceptionally(refusal(409, "sync_expired"))
        val short = SyncChange(SyncField.SHORT, "", "Plan your day")
        port.looks[1].second.complete(SyncLook(listOf(icon, name.copy(play = "Habits"), short)))
        val sheet = vm.sheet!!
        assertEquals(1, port.saves.size)
        assertTrue(sheet.renewed)
        assertFalse(sheet.saving)
        // Unticked stays unticked, and the new one comes ticked.
        assertEquals(setOf(SyncField.NAME, SyncField.SHORT), sheet.ticked)
    }

    @Test fun `every refusal in its own words`() {
        answered(IOException())
        assertEquals("Couldn't reach TestTrack. Check your connection.", said())
        answered(SocketTimeoutException())
        assertEquals("Play didn't answer", said())
        answered(InterruptedIOException("timeout"))
        assertEquals("Play didn't answer", said())
        answered(refusal(503, "listing_unavailable"))
        assertEquals("Play didn't answer", said())
        assertEquals("Try again", Snacks.showing!!.action!!.label)
        answered(refusal(503, "listing_unavailable", details = mapOf("reason" to "checks_paused")))
        assertEquals("Play checks are paused. Try again later.", said())
        assertNull(Snacks.showing!!.action)
        answered(refusal(404, "listing_not_found"))
        assertEquals("Can't find it on Play right now", said())
        answered(refusal(429, "rate_limited", "Wait a minute.", mapOf("reason" to "sync_wait")))
        assertEquals("Wait a minute.", said())
        assertEquals(SnackTone.INFO, Snacks.showing!!.tone)
    }

    @Test fun `the hour's limit says how long`() {
        fun limit(seconds: Long) =
            refusal(
                429,
                "rate_limited",
                "Try later.",
                mapOf("reason" to "limit", "next_at" to Instant.now().plusSeconds(seconds).toString()),
            )
        answered(limit(3_599))
        assertEquals("Lots of checks. Try again in 1 hour.", said())
        answered(limit(20))
        assertEquals("Lots of checks. Try again in 1 minute.", said())
        answered(limit(1_190))
        assertEquals("Lots of checks. Try again in 20 minutes.", said())
        answered(refusal(429, "rate_limited", "Try later."))
        assertEquals("Try later.", said())
    }

    @Test fun `the group missing opens the steps`() {
        val vm = answered(refusal(404, "listing_not_visible"))
        assertEquals("Play isn't showing it to our testers group", said())
        tapSnack()
        assertTrue(vm.howTo)
        vm.howToClosed()
        assertFalse(vm.howTo)
    }

    @Test fun `no longer verified reads the apps again`() {
        assertEquals(SyncNews.Stale, answered(refusal(409, "not_verified")).news)
        assertEquals(SyncNews.Stale, answered(refusal(404, "not_found")).news)
        assertNull(answered(refusal(404, "listing_not_found")).news)
    }

    @Test fun `another account never gets the answer`() {
        val vm = model()
        vm.pageShown("one", clear = true)
        vm.check("one")
        port.account = "b@example.com"
        port.looks[0].second.complete(both)
        assertNull(vm.answer)
        assertNull(vm.checking)
        assertNull(Snacks.showing)
    }

    @Test fun `signed out while asking ends the wait at once`() {
        val vm = model()
        vm.check("one")
        port.account = null
        vm.accountSeen()
        assertFalse(vm.busy)
        assertNull(Snacks.showing)
    }

    @Test fun `a deleted app's look is dropped`() {
        val vm = model()
        vm.check("one")
        vm.forget("two")
        assertTrue(vm.busy)
        vm.forget("one")
        assertFalse(vm.busy)
        port.looks[0].second.complete(both)
        assertNull(vm.answer)
    }

    @Test fun `process death while asking asks again, once`() {
        model().check("one")
        Snacks.clear()
        val next = model()
        assertEquals("one", next.checking)
        next.resume()
        next.resume()
        assertEquals(2, port.looks.size)
        assertNotNull(Snacks.showing)
        next.pageShown("one", clear = true)
        port.looks[1].second.complete(both)
        next.deliver()
        assertTrue(next.sheet!!.open)
    }

    @Test fun `a check from long ago is not asked again`() {
        model().check("one")
        Snacks.clear()
        clock += 121_000
        val next = model()
        next.resume()
        assertEquals(1, port.looks.size)
        assertNull(next.checking)
        assertNull(Snacks.showing)
        // And the next process hears nothing of it either.
        assertNull(model().checking)
    }

    @Test fun `process death with the sheet open brings it back with its ticks`() {
        val vm = opened()
        vm.toggle(SyncField.NAME)
        vm.save()
        val next = model()
        next.accountSeen()
        next.resume()
        val sheet = next.sheet!!
        assertTrue(sheet.open)
        assertFalse(sheet.saving)
        assertEquals(setOf(SyncField.ICON), sheet.ticked)
        assertEquals(1, port.looks.size)
        next.save()
        assertEquals(listOf(SyncField.ICON), port.saves[1].fields)
    }
}
