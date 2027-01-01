package com.eazyverse.testtrack.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.data.FeedbackStore
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.FeedbackIn
import com.eazyverse.testtrack.ui.Snacks
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.io.File
import java.io.IOException

/** The feedback pictures waiting to be sent: replaced, signed out, read back after the process died. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class CrewFeedbackUploadsTest {
    private val context = RuntimeEnvironment.getApplication()
    private var server = FakeServer()

    private class FakeServer : FeedbackServer {
        val uploads = mutableListOf<String>()
        val started = mutableListOf<String>()
        val landed = mutableListOf<String>()

        /** The pictures that said Play has no feedback box. */
        val noBox = mutableListOf<String>()
        var uploadGate: CompletableDeferred<Unit>? = null
        var feedbackGate: CompletableDeferred<Unit>? = null
        var refuse = false

        /** The team has refused "no box" twice for the app. */
        var noBoxRefused = false

        /** No server to be reached. */
        var down = false

        override suspend fun upload(
            seatId: String,
            pictureId: String,
            remint: (String) -> Unit,
            bytes: () -> ByteArray,
        ): String {
            check(bytes().isNotEmpty())
            uploadGate?.await()
            if (refuse) throw ApiError(409, "closed", "No")
            if (down) throw IOException("no route")
            uploads += pictureId
            return pictureId
        }

        override suspend fun feedback(
            seatId: String,
            pictureId: String,
            noBox: Boolean,
        ) {
            started += pictureId
            feedbackGate?.await()
            if (noBox && noBoxRefused) {
                throw ApiError(409, "conflict", "Refused twice", mapOf("reason" to "no_box_refused"))
            }
            if (noBox) this.noBox += pictureId
            landed += pictureId
        }
    }

    @Before
    fun setUp() {
        EnglishWords()
        Session.init(context)
        Session.updateEmail(ME)
        CrewFeedbackUploads.forgetMemory()
        FeedbackStore.wipe(context)
        CrewFeedbackUploads.disk = Dispatchers.Unconfined
        use(FakeServer())
    }

    @After
    fun tearDown() {
        CrewFeedbackUploads.forgetMemory()
        CrewFeedbackUploads.server = FeedbackServer.Ours
        CrewFeedbackUploads.disk = Dispatchers.IO
    }

    private fun use(next: FakeServer) {
        server = next
        CrewFeedbackUploads.server = next
    }

    private fun bitmap() = Bitmap.createBitmap(40, 60, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF336699.toInt()) }

    private fun shot(): File = requireNotNull(FeedbackStore.save(context, bitmap()))

    private fun send(
        seat: String,
        file: File = shot(),
        noBox: Boolean = false,
    ): File {
        CrewFeedbackUploads.replace(context, seat, seat, Uri.fromFile(file), noBox)
        idle()
        return file
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun of(seat: String) = CrewFeedbackUploads.of(seat)

    /** The process dies and starts again: nothing left in memory, the phone's copy read back. */
    private fun restart() {
        CrewFeedbackUploads.forgetMemory()
        idle()
        use(FakeServer())
        CrewFeedbackUploads.resume(context)
        idle()
    }

    @Test
    fun aPictureIsSentAndKeptToShow() {
        val file = send("s1")
        assertEquals(UploadState.SENT, of("s1")?.state)
        assertEquals(server.uploads, server.landed)
        assertTrue(file.exists())
        CrewFeedbackUploads.clearSent(setOf("s1"))
        assertNull(of("s1"))
        assertFalse(file.exists())
        assertTrue(FeedbackStore.read(context).isEmpty())
    }

    @Test
    fun aRetakeWhileTheOlderOneGoesUpStopsTheOlder() {
        server.uploadGate = CompletableDeferred()
        val first = send("s1")
        val firstId = of("s1")!!.pictureId
        val gate = server.uploadGate!!
        server.uploadGate = null
        val second = send("s1")
        gate.complete(Unit)
        idle()
        val secondId = of("s1")!!.pictureId
        assertNotEquals(firstId, secondId)
        assertEquals(listOf(secondId), server.landed)
        assertEquals(Uri.fromFile(second), of("s1")?.uri)
        assertFalse(first.exists())
        assertTrue(second.exists())
    }

    @Test
    fun aRetakeAfterTheOlderFeedbackIsOnItsWayLandsAfterIt() {
        server.feedbackGate = CompletableDeferred()
        send("s1")
        val firstId = of("s1")!!.pictureId
        val gate = server.feedbackGate!!
        server.feedbackGate = null
        send("s1")
        send("s1")
        val lastId = of("s1")!!.pictureId
        // Nothing newer starts while the first is still on its way.
        assertEquals(listOf(firstId), server.started)
        gate.complete(Unit)
        idle()
        assertEquals(listOf(firstId, lastId), server.landed)
        assertEquals(UploadState.SENT, of("s1")?.state)
        assertEquals(lastId, of("s1")?.pictureId)
    }

    @Test
    fun aLaterCaptureNeverDeletesAPictureStillWaiting() {
        server.uploadGate = CompletableDeferred()
        val one = send("s1")
        val two = send("s2")
        assertNotEquals(one.name, two.name)
        assertTrue(one.exists())
        assertTrue(two.exists())
    }

    @Test
    fun signingOutForgetsThePicturesOnThePhoneToo() {
        server.uploadGate = CompletableDeferred()
        val file = send("s1")
        CrewFeedbackUploads.clear()
        server.uploadGate!!.complete(Unit)
        idle()
        assertNull(of("s1"))
        assertFalse(file.exists())
        assertTrue(FeedbackStore.read(context).isEmpty())
        assertTrue(server.landed.isEmpty())
        restart()
        assertNull(of("s1"))
    }

    @Test
    fun anUnsentPictureIsSentAgainAfterTheProcessDied() {
        server.uploadGate = CompletableDeferred()
        send("s1")
        val id = of("s1")!!.pictureId
        restart()
        assertEquals(listOf(id), server.landed)
        assertEquals(UploadState.SENT, of("s1")?.state)
        // Asked again, nothing goes twice.
        CrewFeedbackUploads.resume(context)
        idle()
        assertEquals(listOf(id), server.landed)
    }

    @Test
    fun aMissingFileDropsTheEntry() {
        server.uploadGate = CompletableDeferred()
        send("s1").delete()
        restart()
        assertNull(of("s1"))
        assertTrue(FeedbackStore.read(context).isEmpty())
        assertTrue(server.uploads.isEmpty())
    }

    @Test
    fun aRefusedPictureIsShownFailedAndGoesOnRetry() {
        server.refuse = true
        send("s1")
        assertEquals(UploadState.FAILED, of("s1")?.state)
        server.refuse = false
        CrewFeedbackUploads.retryAll(context)
        idle()
        assertEquals(UploadState.SENT, of("s1")?.state)
    }

    @Test
    fun aRefusedPictureIsNotSentAgainAtTheNextStart() {
        server.refuse = true
        send("s1")
        restart()
        assertEquals(UploadState.FAILED, of("s1")?.state)
        assertTrue(server.uploads.isEmpty())
        CrewFeedbackUploads.retry(context, "s1")
        idle()
        assertEquals(UploadState.SENT, of("s1")?.state)
    }

    @Test
    fun aPictureThatFoundNoServerGoesAgainAtTheNextStart() {
        server.down = true
        send("s1")
        assertEquals(UploadState.FAILED, of("s1")?.state)
        val id = of("s1")!!.pictureId
        restart()
        assertEquals(listOf(id), server.landed)
        assertEquals(UploadState.SENT, of("s1")?.state)
    }

    @Test
    fun aFailedPictureIsDroppedAfterAWeek() {
        server.refuse = true
        val old = send("s1")
        val undated = send("s2")
        val now = System.currentTimeMillis()
        val written =
            FeedbackStore.read(context).map {
                it.copy(failedAt = if (it.seatId == "s1") now - 8 * DAY_MS else 0L)
            }
        CrewFeedbackUploads.forgetMemory()
        FeedbackStore.write(context, written)
        restart()
        assertNull(of("s1"))
        assertFalse(old.exists())
        // Written down before failures had an age: it counts from now.
        assertEquals(UploadState.FAILED, of("s2")?.state)
        assertTrue(undated.exists())
        assertTrue(FeedbackStore.read(context).single().failedAt >= now)
    }

    @Test
    fun onlyTheAccountThatTookItSeesOrSendsIt() {
        server.uploadGate = CompletableDeferred()
        send("s1")
        Session.updateEmail("other@example.com")
        restart()
        assertNull(of("s1"))
        assertTrue(server.uploads.isEmpty())
        CrewFeedbackUploads.rekey(ME, "new@example.com")
        assertEquals(listOf("new@example.com"), FeedbackStore.read(context).map { it.account })
    }

    @Test
    fun aPickedPictureIsCopiedBeforeItIsSent() {
        val picked = File(context.cacheDir, "picked.jpg")
        picked.outputStream().use { bitmap().compress(Bitmap.CompressFormat.JPEG, 90, it) }
        server.uploadGate = CompletableDeferred()
        send("s1", picked)
        val kept = File(of("s1")!!.uri.path!!)
        assertTrue(FeedbackStore.ours(context, kept))
        picked.delete()
        restart()
        assertEquals(UploadState.SENT, of("s1")?.state)
    }

    @Test
    fun noFeedbackBoxGoesWithItsPicture() {
        send("s1", noBox = true)
        send("s2")
        assertEquals(listOf(of("s1")!!.pictureId), server.noBox)
        // Feedback after all: the new picture is an ordinary one.
        send("s1")
        assertEquals(1, server.noBox.size)
        assertFalse(of("s1")!!.noBox)
    }

    @Test
    fun noFeedbackBoxIsStillSaidAfterTheProcessDiedAndOnRetry() {
        server.refuse = true
        send("s1", noBox = true)
        val id = of("s1")!!.pictureId
        assertTrue(FeedbackStore.read(context).single().noBox)
        restart()
        assertTrue(of("s1")!!.noBox)
        CrewFeedbackUploads.retry(context, "s1")
        idle()
        assertEquals(listOf(id), server.noBox)
    }

    @Test
    fun noFeedbackBoxRefusedForGoodIsDroppedAndSaid() {
        server.noBoxRefused = true
        val file = send("s1", noBox = true)
        assertNull(of("s1"))
        assertFalse(file.exists())
        assertTrue(FeedbackStore.read(context).isEmpty())
        assertEquals("Refused twice", Snacks.showing?.text)
        // Ordinary feedback for the same app still goes.
        assertTrue(CrewFeedbackUploads.send(context, "s1", "s1", Uri.fromFile(shot())))
        idle()
        assertEquals(UploadState.SENT, of("s1")?.state)
    }

    @Test
    fun noFeedbackBoxIsWrittenToTheServerOnlyWhenTrue() {
        assertEquals("""{"proof_ref":"p1"}""", Json.encodeToString(FeedbackIn("p1")))
        assertEquals("""{"proof_ref":"p1","no_box":true}""", Json.encodeToString(FeedbackIn("p1", noBox = true)))
    }

    @Test
    fun aPictureTheRunStillShowsIsNotDeletedOnceTheCrewsHaveIt() {
        ShadowSettings.setCanDrawOverlays(true)
        val stops = listOf("s1", "s2").map { FeedbackStop(it, "crew", it, "com.example.$it", null) }
        FeedbackRun.start(context, stops, 0, Intent())
        assertTrue(FeedbackRun.running)
        val file = send("s1")
        CrewFeedbackUploads.clearSent(setOf("s1"))
        assertTrue(file.exists())
        FeedbackRun.signedOut()
        CrewFeedbackUploads.clearSent(setOf("s1"))
        assertFalse(file.exists())
    }

    @Test
    fun anAppWithNoFeedbackBoxIsARunOfItsOwn() {
        ShadowSettings.setCanDrawOverlays(true)
        val stops = listOf("s1", "s2").map { FeedbackStop(it, "crew", it, "com.example.$it", null, noBox = it == "s2") }
        FeedbackRun.start(context, stops, 0, Intent())
        assertEquals("s2", FeedbackRun.state?.stop?.seatId)
        assertTrue(FeedbackRun.state!!.single)
        FeedbackRun.signedOut()
    }

    private companion object {
        const val ME = "me@example.com"
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
