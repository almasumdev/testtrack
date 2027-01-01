package com.eazyverse.testtrack.viewmodel

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import com.eazyverse.testtrack.data.Connectivity
import com.eazyverse.testtrack.data.FeedbackStore
import com.eazyverse.testtrack.data.ServerUpload
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.domain.sameEmail
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.FeedbackIn
import com.eazyverse.testtrack.net.SessionBound
import com.eazyverse.testtrack.net.sendFeedback
import com.eazyverse.testtrack.ui.Snacks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Where a private feedback picture is on its way to the server. */
enum class UploadState { SENDING, FAILED, SENT }

/** A private feedback picture on its way, shown on its app's tile until the crews say it landed. */
data class FeedbackUpload(
    val uri: Uri,
    val label: String,
    val state: UploadState,
    /** The signed-in account it belongs to: nobody else sees it or sends it again. */
    val account: String?,
    /** The picture's id, made before the first try so a lost answer is tried again under the same one. */
    val pictureId: String,
    /** The server holds the picture, so another try sends only the feedback. */
    val uploaded: Boolean = false,
    /** When it was sent, so a sent one never outlives its night. */
    val sentAt: Long = 0L,
    /** It failed for lack of a server, not by its refusal: it goes again by itself. */
    val offline: Boolean = false,
    /** When it first failed, so one nobody retries goes after a week. */
    val failedAt: Long = 0L,
    /** Play shows no feedback box for the app: the picture says so, and the team checks it. */
    val noBox: Boolean = false,
) {
    val failed get() = state == UploadState.FAILED
    val sent get() = state == UploadState.SENT
}

/** The two calls a picture takes, apart so a test can stand in for the server. */
internal interface FeedbackServer {
    /** The picture, answering with the id it is now kept under. */
    suspend fun upload(
        seatId: String,
        pictureId: String,
        remint: (String) -> Unit,
        bytes: () -> ByteArray,
    ): String

    /** The feedback itself, with its picture's id; [noBox] when the picture shows that Play has no box for it. */
    suspend fun feedback(
        seatId: String,
        pictureId: String,
        noBox: Boolean,
    )

    object Ours : FeedbackServer {
        override suspend fun upload(
            seatId: String,
            pictureId: String,
            remint: (String) -> Unit,
            bytes: () -> ByteArray,
        ) = ServerUpload.send(pictureId, ServerUpload.CREW_FEEDBACK, "image/jpeg", seatId = seatId, remint = remint, bytes = bytes)

        override suspend fun feedback(
            seatId: String,
            pictureId: String,
            noBox: Boolean,
        ) {
            Api.sendFeedback(seatId, FeedbackIn(pictureId, noBox))
        }
    }
}

/**
 * The private feedback pictures being sent. Leaving a crew's page never stops one, and the Run tab
 * and a crew's page both see the same ones. Each is written down with a copy of its picture
 * ([FeedbackStore]), so one still unsent when the process dies goes again at the next start
 * ([resume]). One the server refused waits for Retry instead, for a week, except a "no box" picture
 * the team will no longer take, which goes at once and says why. A sent one stays until the crews
 * read that the seat has its feedback ([clearSent]), or a day passes. Each belongs to the account
 * that took it and goes with it ([clear] at sign out).
 */
object CrewFeedbackUploads {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val jobs = HashMap<String, Job>()
    private val ticks = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Ticks each time a picture's feedback has landed, so a screen reads the crews again. */
    val landed: SharedFlow<Unit> = ticks.asSharedFlow()

    private const val SENT_KEPT_MS = 24 * 60 * 60 * 1000L
    private const val FAILED_KEPT_MS = 7 * 24 * 60 * 60 * 1000L

    /** The server's reason once the team has refused "no box" twice for an app. */
    private const val NO_BOX_REFUSED = "no_box_refused"

    private val uploads = mutableStateMapOf<String, FeedbackUpload>()

    /** The application context, once the list has been read. */
    private var home: Context? = null

    private var watching: Job? = null

    internal var server: FeedbackServer = FeedbackServer.Ours
    internal var disk: CoroutineDispatcher = Dispatchers.IO

    /** The upload for [seatId] that belongs to the signed-in account, or null. */
    fun of(seatId: String): FeedbackUpload? = uploads[seatId]?.takeIf { it.account == Session.email }

    /** The seats with a sent picture, so a screen can read the crews against them. */
    fun sentSeats(): Set<String> = uploads.filterValues { it.sent && it.account == Session.email }.keys

    /** Reads what was written down and sends what had not gone. Safe to call again: it acts once. */
    fun resume(context: Context) {
        if (home != null) return
        load(context)
        // What had not gone, or found no server. A refused one waits for Retry.
        uploads.filterValues { !it.sent && (!it.failed || it.offline) }.keys.toList().forEach { seat ->
            uploads[seat] = uploads.getValue(seat).copy(state = UploadState.SENDING)
            run(seat)
        }
    }

    /** Starts sending [uri] for [seatId]; turned away while that seat already has one going, failed or sent. */
    fun send(
        context: Context,
        seatId: String,
        label: String,
        uri: Uri,
    ): Boolean {
        resume(context)
        if (of(seatId) != null) return false
        put(seatId, label, uri)
        return true
    }

    /**
     * Sends [uri] for [seatId] in place of whatever that seat had, going, failed or sent. The
     * picture it had is a new one to the server, with a new id, and never lands after this one.
     */
    fun replace(
        context: Context,
        seatId: String,
        label: String,
        uri: Uri,
        noBox: Boolean = false,
    ) {
        resume(context)
        put(seatId, label, uri, noBox)
    }

    private fun put(
        seatId: String,
        label: String,
        uri: Uri,
        noBox: Boolean = false,
    ) {
        val app = home ?: return
        val old = uploads[seatId]?.uri?.takeIf { it != uri }
        uploads[seatId] =
            FeedbackUpload(uri, label, UploadState.SENDING, Session.emailOn(app), ServerUpload.newId(), noBox = noBox)
        save()
        run(seatId, superseded = old)
    }

    /** Another try at a picture that did not go, from the copy kept on the phone. */
    fun retry(
        context: Context,
        seatId: String,
    ) {
        resume(context)
        val up = of(seatId)?.takeIf { it.failed } ?: return
        uploads[seatId] = up.copy(state = UploadState.SENDING, offline = false)
        save()
        run(seatId)
    }

    /** Another try at every picture of this account that did not go. */
    fun retryAll(context: Context) {
        resume(context)
        uploads
            .filterValues { it.failed }
            .keys
            .toList()
            .forEach { retry(context, it) }
    }

    /**
     * Takes away the sent ones the crews now show with their feedback ([landed]), or a day old. The
     * ones of a run under way, and on its closing page till it is left, stay: both show their pictures.
     */
    fun clearSent(landed: Set<String>) {
        val now = System.currentTimeMillis()
        val showing = FeedbackRun.showing()
        var changed = false
        uploads.filterValues { it.sent }.forEach { (seat, up) ->
            if (seat !in showing && (seat in landed || now - up.sentAt > SENT_KEPT_MS)) {
                uploads.remove(seat)
                discard(up.uri)
                changed = true
            }
        }
        if (changed) save()
    }

    /** The same account under a new address. */
    fun rekey(
        from: String,
        to: String,
    ) {
        uploads.filterValues { sameEmail(it.account, from) }.forEach { (seat, up) -> uploads[seat] = up.copy(account = to) }
        home?.let { FeedbackStore.rekeyStopped(it, from, to) }
        save()
    }

    /** Signed out: every picture still on its way is stopped and forgotten, on the phone too. */
    fun clear() {
        FeedbackRun.signedOut()
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        uploads.clear()
        home?.let(FeedbackStore::wipe)
    }

    /** As the process starting again would find it, for a test. */
    internal fun forgetMemory() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        watching?.cancel()
        watching = null
        uploads.clear()
        home = null
    }

    private fun load(context: Context) {
        val app = context.applicationContext
        home = app
        val now = System.currentTimeMillis()
        FeedbackStore.read(app).forEach { kept ->
            val file = File(kept.path)
            // An unsent picture whose file is gone has nothing left to send.
            if (kept.sentAt == 0L && !kept.uploaded && !file.isFile) return@forEach
            // Written down before a failure had an age: it counts from now.
            val failedAt = if (kept.failed && kept.failedAt == 0L) now else kept.failedAt
            if (kept.failed && now - failedAt > FAILED_KEPT_MS) {
                FeedbackStore.delete(app, file)
                return@forEach
            }
            val state =
                when {
                    kept.sentAt > 0L -> UploadState.SENT
                    kept.failed -> UploadState.FAILED
                    else -> UploadState.SENDING
                }
            uploads[kept.seatId] =
                FeedbackUpload(
                    Uri.fromFile(file),
                    kept.label,
                    state,
                    kept.account,
                    kept.pictureId,
                    kept.uploaded,
                    kept.sentAt,
                    kept.offline,
                    failedAt,
                    kept.noBox,
                )
        }
        save()
        val referred = uploads.values.mapNotNullTo(HashSet()) { it.uri.path }
        scope.launch { withContext(disk) { FeedbackStore.sweep(app, referred) } }
    }

    private fun save() {
        val app = home ?: return
        FeedbackStore.write(
            app,
            uploads.map { (seat, up) ->
                val path = up.uri.takeIf { it.scheme == "file" }?.path ?: up.uri.toString()
                FeedbackStore.Kept(
                    seat,
                    up.label,
                    path,
                    up.account,
                    up.pictureId,
                    up.uploaded,
                    up.failed,
                    up.sentAt,
                    up.offline,
                    up.failedAt,
                    up.noBox,
                )
            },
        )
    }

    private fun discard(uri: Uri) {
        val app = home ?: return
        if (uri.scheme == "file") uri.path?.let { FeedbackStore.delete(app, File(it)) }
    }

    /**
     * Changes the entry only while it is still this picture's, so a stopped or replaced upload never
     * brings one back or touches the newer one.
     */
    private fun change(
        seatId: String,
        pictureId: String,
        edit: (FeedbackUpload) -> FeedbackUpload,
    ): FeedbackUpload? {
        val now = uploads[seatId]?.takeIf { it.pictureId == pictureId } ?: return null
        return edit(now).also {
            uploads[seatId] = it
            save()
        }
    }

    private fun run(
        seatId: String,
        superseded: Uri? = null,
    ) {
        val app = home ?: return
        val before = jobs[seatId]
        jobs[seatId] =
            scope.launch {
                // The older send ends first: cancelled while its picture goes up, finished once the
                // feedback itself is on its way, so the older one never lands after this one. Not
                // cancellable, so a third one waits for both.
                before?.cancel()
                withContext(NonCancellable) {
                    before?.join()
                    superseded?.let(::discard)
                }
                ensureActive()
                deliver(app, seatId)
            }
    }

    private suspend fun deliver(
        app: Context,
        seatId: String,
    ) {
        var up = uploads[seatId]?.takeIf { !it.sent } ?: return
        // Another account's picture waits for the account that took it.
        if (up.account == null || up.account != Session.emailOn(app)) return
        var id = up.pictureId
        try {
            if (!up.uploaded) up = own(app, seatId, up) ?: return
            // Every request is bound to this sign-in, retries included.
            withContext(SessionBound(ApiSession.generation)) {
                if (!up.uploaded) {
                    val uri = up.uri
                    val kept =
                        server.upload(
                            seatId,
                            id,
                            remint = { fresh -> if (change(seatId, id) { it.copy(pictureId = fresh) } != null) id = fresh },
                        ) { File(uri.path.orEmpty()).readBytes() }
                    up = change(seatId, id) { it.copy(pictureId = kept, uploaded = true) } ?: return@withContext
                    id = kept
                }
                ensureActive()
                // Once it is going it is seen through, so a newer one can wait for it.
                withContext(NonCancellable) {
                    server.feedback(seatId, id, up.noBox)
                    val sent = change(seatId, id) { it.copy(state = UploadState.SENT, sentAt = System.currentTimeMillis()) }
                    if (sent != null) ticks.tryEmit(Unit)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Retry could only say "no box" again, and while the entry stays the app takes no other
            // picture. So it goes, the app asks for ordinary feedback, and the server says why.
            if (e is ApiError && e.details["reason"] == NO_BOX_REFUSED) {
                if (drop(seatId, id)) {
                    discard(up.uri)
                    Snacks.error(e.message)
                }
                return
            }
            // No answer, or the server's own trouble: sent again by itself. A refusal is not.
            val offline = e !is ApiError || e.status == 0 || e.status >= 500
            val now = System.currentTimeMillis()
            val failed =
                change(seatId, id) {
                    it.copy(state = UploadState.FAILED, offline = offline, failedAt = it.failedAt.takeIf { at -> at > 0L } ?: now)
                }
            if (failed != null && offline) watch(app)
        }
    }

    /**
     * [up] with its picture in the store's own folder, copied there if it was picked from the phone.
     * Null when there is no picture to read: the entry goes, and it says so if it was picked.
     */
    private suspend fun own(
        app: Context,
        seatId: String,
        up: FeedbackUpload,
    ): FeedbackUpload? {
        val file =
            up.uri
                .takeIf { it.scheme == "file" }
                ?.path
                ?.let(::File)
        if (file != null && FeedbackStore.ours(app, file)) {
            if (file.isFile) return up
            drop(seatId, up.pictureId)
            return null
        }
        val copy = withContext(disk) { FeedbackStore.keep(app, up.uri) }
        if (copy == null) {
            if (drop(seatId, up.pictureId)) Snacks.error(Snacks.PICTURE_UNREADABLE)
            return null
        }
        val kept = change(seatId, up.pictureId) { it.copy(uri = Uri.fromFile(copy)) }
        if (kept == null) copy.delete()
        return kept
    }

    /** Takes the entry out, if it is still this picture's. */
    private fun drop(
        seatId: String,
        pictureId: String,
    ): Boolean {
        if (uploads[seatId]?.pictureId != pictureId) return false
        uploads.remove(seatId)
        save()
        return true
    }

    /** Waits for the connection to come back, once for the life of the process. */
    private fun watch(app: Context) {
        if (watching?.isActive == true) return
        watching =
            scope.launch {
                var was = Connectivity.hasNetwork(app)
                Connectivity.network(app).collect { now ->
                    // Only on its return, so a connection that answers nothing is not tried over and over.
                    if (now && !was) {
                        uploads
                            .filterValues { it.failed && it.offline }
                            .keys
                            .toList()
                            .forEach { retry(app, it) }
                    }
                    was = now
                }
            }
    }
}
