package com.eazyverse.testtrack.data

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.AppNight
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.PictureIn
import com.eazyverse.testtrack.net.SessionBound
import com.eazyverse.testtrack.net.SessionMoved
import com.eazyverse.testtrack.net.visitPicture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * The nights' pictures on their way: kept on the phone until each is on TestTrack and on its visit.
 *
 * A visit is recorded the moment it counts and its picture follows, so a slow upload never holds
 * up the next app. Until the server has the picture the visit does not count, which is why every
 * picture is written down here first: Android closing TestTrack or a lost connection leaves it
 * waiting rather than lost, and [send] tries again on the next return to the Crew page.
 *
 * One picture per app per night ([PictureQueue]): night 5's picture still waiting is kept when the
 * same app is opened on night 6, and each is sent with its own night, so a late one lands there.
 *
 * The picture goes to TestTrack's own server ([ServerUpload]), shrunk on the phone first, and its
 * id is then put on the visit. A picture taken by an older build is still a `.jpg` and goes as one.
 */
object VisitPictures {
    const val DIR = "visit_pictures"
    private const val PREFS = "visit_pictures"
    private const val KEY = "waiting"

    @Serializable
    data class Waiting(
        val seatId: String,
        val label: String,
        val path: String,
        /** Picked from the phone after TestTrack's own picture failed. */
        val byHand: Boolean = false,
        val takenAt: Long = System.currentTimeMillis(),
        /** Its id on our server, made once, so a try that dies half way never makes a second copy. */
        val fileId: String? = null,
        /** The member's own night it was taken on; 0 from a build before nights were kept. */
        val day: Int = 0,
        /** The account it was taken under: nobody else sends it. Null from a build before this was kept. */
        val account: String? = null,
    ) {
        /** Waited longer than [LATE_MS]: its row and the Crew page say so in red until it goes. */
        fun late(now: Long = System.currentTimeMillis()) = now - takenAt > LATE_MS
    }

    private val CHANGED: String get() = tr(R.string.sys_picture_account_changed)

    /** How long a picture may wait before the page shows it in red. */
    const val LATE_MS = 3 * 60 * 60 * 1000L

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val queue = MutableStateFlow<List<Waiting>>(emptyList())
    private var loaded = false

    /** The pictures not yet on their visits, for the page to say "sending" rather than "missing". */
    val waiting: StateFlow<List<Waiting>> = queue

    private val went = MutableStateFlow<Set<AppNight>>(emptySet())

    /**
     * The nights whose picture the server has taken since the app started, so a row can say
     * "opened" before the crews are read again. Memory only: the server's answer is the truth.
     */
    val landed: StateFlow<Set<AppNight>> = went

    private val failure = MutableStateFlow<(() -> String)?>(null)

    /**
     * Why the last try to send stopped, for the page to say under "Sending"; null once they went.
     * Looked up when shown, so it follows the language.
     */
    val stuck: StateFlow<(() -> String)?> = failure

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val text = prefs(context).getString(KEY, null) ?: return
        queue.value = runCatching { json.decodeFromString<List<Waiting>>(text) }.getOrDefault(emptyList())
        attribute(context)
    }

    /**
     * Once per start: a picture from a build before accounts were kept is stamped with the account
     * signed in now, or deleted with its file when nobody is. It is never left for whoever signs in
     * next, so one account's proof cannot go out under another's.
     */
    private fun attribute(context: Context) {
        if (queue.value.none { it.account == null }) return
        val (kept, dropped) = PictureQueue.attributing(queue.value, Session.emailOn(context))
        save(context) { kept }
        dropped.forEach { File(it.path).delete() }
    }

    /** A picture TestTrack took, waiting for its upload. A newer one of the same app and night replaces it. */
    fun add(
        context: Context,
        item: Waiting,
    ) {
        load(context)
        var replaced = emptyList<Waiting>()
        val mine = item.copy(account = Session.emailOn(context))
        save(context) { current ->
            PictureQueue.adding(current, mine).let { (kept, gone) ->
                replaced = gone
                kept
            }
        }
        replaced.filter { it.path != mine.path }.forEach { File(it.path).delete() }
        // Sent from here as soon as there is a connection, with TestTrack open or not.
        VisitPicturesWork.enqueue(context)
    }

    /** A picture picked from the phone for an app whose own picture failed. */
    suspend fun addPicked(
        context: Context,
        seatId: String,
        label: String,
        uri: Uri,
        /** The member's own night the picture is for. */
        day: Int = 0,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val bytes = runCatching { ProofImages.visit(context, uri) }.getOrNull() ?: return@withContext false
            val dir = File(context.filesDir, DIR).apply { mkdirs() }
            val file = File(dir, "picked_${seatId.take(8)}_${System.currentTimeMillis()}.webp")
            file.writeBytes(bytes)
            withContext(Dispatchers.Main) { add(context, Waiting(seatId, label, file.path, byHand = true, day = day)) }
            true
        }

    /**
     * Send every waiting picture: to TestTrack, then onto its visit, each with its own night. Stops
     * at the first connection or server failure and says why, keeping the rest. A picture the
     * server refuses for good (the app left the run, the visit is gone) is dropped and the rest
     * carry on, so one crew's refusal never holds up another's. Safe to repeat: each picture's id
     * is made once and the server answers a repeat as it did the first time.
     *
     * @return null when everything went, or the reason the rest is still waiting.
     */
    suspend fun send(context: Context): String? =
        lock.withLock {
            load(context)
            if (queue.value.isEmpty()) return null.also { failure.value = null }
            // Signed out: nobody to send for. The pictures stay, each tagged with its account, and go when that account signs back in.
            val account = Session.emailOn(context) ?: return null.also { failure.value = null }
            val generation = ApiSession.generation
            var said: (() -> String)? = null
            val why = sendAll(context, account, generation) { said = it }
            // A line about a pass for a session that has since changed says nothing about the queue now.
            failure.value = said.takeIf { why != null && sameSession(context, account, generation) }
            why
        }

    /** Waiting pictures at launch or sign-in: sent by the background worker, which runs when there is a connection. */
    fun resume(context: Context) {
        load(context)
        if (queue.value.isNotEmpty()) VisitPicturesWork.enqueue(context)
    }

    private fun sameSession(
        context: Context,
        account: String,
        generation: Long,
    ) = ApiSession.generation == generation && Session.emailOn(context) == account

    private fun stillSameSession(
        context: Context,
        account: String,
        generation: Long,
    ) {
        if (!sameSession(context, account, generation)) throw SessionMoved()
    }

    private suspend fun sendAll(
        context: Context,
        account: String,
        generation: Long,
        stopped: (() -> String) -> Unit,
    ): String? =
        PictureQueue.pass(queue.value.toList()) { waiting ->
            fun stop(line: () -> String) = PictureQueue.Step.Stop(line().also { stopped(line) })
            if (!sameSession(context, account, generation)) return@pass stop { CHANGED }
            // Another account's picture is skipped, not deleted: it waits for the account that took it.
            val turn = PictureQueue.turnOf(waiting, account)
            if (turn == PictureQueue.Turn.Skip) return@pass PictureQueue.Step.Gone
            val file = File(waiting.path)
            if (!file.exists()) {
                drop(context, waiting)
                return@pass PictureQueue.Step.Gone
            }
            // An id kept from before pictures came to TestTrack is not one of ours: a new one is made.
            var item = if (ServerUpload.isId(waiting.fileId)) waiting else withId(context, waiting, ServerUpload.newId())
            // A JPEG left by build 79 can be over the server's 1 MB cap for a visit picture, and a 413
            // is final: it is drawn again as the WebP a new picture is. If that fails the file goes as it is.
            val redrawn =
                if (mime(file) == "image/jpeg") {
                    withContext(Dispatchers.IO) { runCatching { ProofImages.visit(context, Uri.fromFile(file)) }.getOrNull() }
                } else {
                    null
                }
            try {
                // Every request of this picture is bound to the sign-in the pass started in, retries included.
                withContext(SessionBound(generation)) {
                    val id =
                        ServerUpload.send(
                            id = item.fileId.orEmpty(),
                            kind = ServerUpload.VISIT,
                            mime = if (redrawn != null) "image/webp" else mime(file),
                            seatId = item.seatId,
                            remint = { fresh -> item = withId(context, item, fresh) },
                            ready = { stillSameSession(context, account, generation) },
                        ) { redrawn ?: file.readBytes() }
                    val night = item.day.takeIf { it > 0 }
                    stillSameSession(context, account, generation)
                    Api.visitPicture(item.seatId, PictureIn(id, item.byHand, day = night))
                    // Marked before it leaves the queue, so a row never falls between "uploading" and "needed".
                    if (item.day > 0) went.update { it + AppNight(item.seatId, item.day) }
                    drop(context, item)
                }
                PictureQueue.Step.Gone
            } catch (e: ApiError) {
                // Refused for good (the visit was never kept, the app left the run): dropped, and on
                // to the next. Anything else stops the pass and is tried again later.
                if (!PictureQueue.refusedForGood(e.status)) return@pass stop { ServerUpload.queuedLine(e) }
                drop(context, item)
                PictureQueue.Step.Gone
            } catch (_: SessionMoved) {
                stop { CHANGED }
            } catch (_: Exception) {
                stop { tr(R.string.sys_picture_offline) }
            }
        }

    /** What the file is sent as: WebP for every picture taken now, JPEG for one an older build left waiting. */
    internal fun mime(file: File): String = if (file.extension.equals("webp", ignoreCase = true)) "image/webp" else "image/jpeg"

    /** [item] under [id], written down in its place in the queue before anything is sent. */
    private fun withId(
        context: Context,
        item: Waiting,
        id: String,
    ): Waiting =
        item.copy(fileId = id).also { updated ->
            // The account is the queue's, not this copy's: it may have been re-keyed during the upload.
            save(context) { current -> current.map { old -> if (old.path == item.path) updated.copy(account = old.account) else old } }
        }

    /** The account's address changed from [from] to [to]. See [AccountRekey]. */
    fun rekey(
        context: Context,
        from: String,
        to: String,
    ) {
        load(context)
        if (queue.value.isEmpty()) return
        save(context) { current -> PictureQueue.rekeyed(current, from, to) }
    }

    /**
     * Only when the team deleted [account]: its waiting pictures and their files go, nobody else's.
     * A normal sign-out keeps the queue. An unknown account removes nothing.
     */
    fun forget(
        context: Context,
        account: String?,
    ) {
        load(context)
        if (account == null) return
        val (_, gone) = PictureQueue.without(queue.value, account)
        if (gone.isEmpty()) return
        save(context) { current -> PictureQueue.without(current, account).first }
        gone.forEach { File(it.path).delete() }
        went.value = emptySet()
        failure.value = null
    }

    private fun drop(
        context: Context,
        item: Waiting,
    ) {
        File(item.path).delete()
        save(context) { current -> current.filter { it !== item && it.path != item.path } }
    }

    /** Change the queue and write it down as one step, so two callers never overwrite each other's change. */
    @Synchronized
    private fun save(
        context: Context,
        change: (List<Waiting>) -> List<Waiting>,
    ) {
        val items = queue.updateAndGet(change)
        prefs(context).edit { putString(KEY, json.encodeToString(items)) }
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
