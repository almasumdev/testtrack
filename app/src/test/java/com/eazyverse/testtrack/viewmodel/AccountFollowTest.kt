package com.eazyverse.testtrack.viewmodel

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountFollowTest {
    @Test
    fun `a session that changed meanwhile does not end the watcher`() =
        runBlocking {
            var wentOn = false
            launch {
                carryOn { throw CancellationException("Session changed") }
                wentOn = true
            }.join()
            assertTrue(wentOn)
        }

    @Test
    fun `a real cancel still ends it`() =
        runBlocking {
            var wentOn = false
            val watcher =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    carryOn { awaitCancellation() }
                    wentOn = true
                }
            watcher.cancelAndJoin()
            assertFalse(wentOn)
        }
}
