package com.eazyverse.testtrack.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.edit
import com.eazyverse.testtrack.domain.DockEdge
import com.eazyverse.testtrack.domain.DockSpot
import com.eazyverse.testtrack.domain.sameEmail
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import kotlin.math.max

/**
 * What the crew's Play feedback keeps on the phone: the pictures on their way (or just sent) and
 * their files, where the feedback run's control was left, and the app each crew's run was last
 * stopped on.
 *
 * Every picture gets a file of its own name, so a later capture never writes over or deletes one
 * still waiting to be sent.
 */
object FeedbackStore {
    const val DIR = "feedback_pictures"
    private const val PREFS = "feedback_pictures"
    private const val KEY = "list"
    private const val STOPPED = "stopped:"
    private const val EDGE = "dock_edge"
    private const val ALONG = "dock_along"

    /** Where the wide bar of the first version was left: a place for another size, so it is not read. */
    private val OLD_SPOT = listOf("edge", "along")

    /** The long side a picture is kept at: what the words on Play are still easy to read at. */
    private const val LONG_SIDE = 1600

    /** How old a file nothing refers to must be before [sweep] takes it: no capture or copy runs this long. */
    const val SWEEP_AGE_MS = 10 * 60_000L

    /** One picture, as [com.eazyverse.testtrack.viewmodel.CrewFeedbackUploads] writes it down. */
    @Serializable
    data class Kept(
        val seatId: String,
        val label: String,
        val path: String,
        val account: String?,
        val pictureId: String,
        val uploaded: Boolean = false,
        val failed: Boolean = false,
        val sentAt: Long = 0L,
        val offline: Boolean = false,
        val failedAt: Long = 0L,
        val noBox: Boolean = false,
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun read(context: Context): List<Kept> {
        val text = prefs(context).getString(KEY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<Kept>>(text) }.getOrDefault(emptyList())
    }

    fun write(
        context: Context,
        list: List<Kept>,
    ) = prefs(context).edit { putString(KEY, json.encodeToString(list)) }

    /** Whether [file] is a picture kept here. */
    fun ours(
        context: Context,
        file: File,
    ): Boolean = file.parentFile == dir(context)

    /** A frame of the screen, shrunk and saved as a JPEG. The frame is recycled. Never throws. Blocking. */
    fun save(
        context: Context,
        frame: Bitmap,
    ): File? =
        try {
            val long = max(frame.width, frame.height)
            val sized =
                if (long <= LONG_SIDE) {
                    frame
                } else {
                    Bitmap.createScaledBitmap(frame, frame.width * LONG_SIDE / long, frame.height * LONG_SIDE / long, true)
                }
            try {
                whole(context, ProofImages.jpeg(sized, ProofImages.CREW_MAX_BYTES))
            } finally {
                if (sized !== frame) sized.recycle()
            }
        } catch (e: Throwable) {
            Telemetry.broke("feedback_picture_save", e)
            null
        } finally {
            runCatching { frame.recycle() }
        }

    /** A copy of a picture picked from the phone, since the picker's grant ends with the process. Blocking. */
    fun keep(
        context: Context,
        source: Uri,
    ): File? = runCatching { whole(context, ProofImages.bytes(context, source, ProofImages.CREW_MAX_BYTES)) }.getOrNull()

    /** [bytes] under a new name, renamed into place once whole. */
    private fun whole(
        context: Context,
        bytes: ByteArray,
    ): File {
        val file = File(dir(context), "${UUID.randomUUID()}.jpg")
        val part = File(file.path + ".part")
        try {
            part.writeBytes(bytes)
            check(part.renameTo(file)) { "not renamed" }
        } catch (e: Throwable) {
            part.delete()
            throw e
        }
        return file
    }

    /** Delete [file] if it is one of ours; anything else is left alone. */
    fun delete(
        context: Context,
        file: File,
    ) {
        if (ours(context, file)) file.delete()
    }

    /** Files nothing refers to any more: a capture cut short, or a run the process died in. Blocking. */
    fun sweep(
        context: Context,
        referred: Set<String>,
        now: Long = System.currentTimeMillis(),
    ) {
        dir(context).listFiles()?.forEach { if (it.path !in referred && now - it.lastModified() >= SWEEP_AGE_MS) it.delete() }
    }

    /** Signed out: the list and every picture go. */
    fun wipe(context: Context) {
        prefs(context).edit { remove(KEY) }
        dir(context).listFiles()?.forEach { it.delete() }
    }

    /** The app on screen when [account] last stopped a run in [crewId], or null. */
    fun stopped(
        context: Context,
        account: String?,
        crewId: String,
    ): String? = account?.let { prefs(context).getString(stoppedKey(it, crewId), null) }

    fun keepStopped(
        context: Context,
        account: String?,
        crewId: String,
        seatId: String?,
    ) {
        if (account == null || crewId.isBlank()) return
        prefs(context).edit { putString(stoppedKey(account, crewId), seatId) }
    }

    /** The account's address changed: the apps it stopped on follow it. */
    fun rekeyStopped(
        context: Context,
        from: String,
        to: String,
    ) {
        val moved =
            prefs(context).all.filterKeys {
                it.startsWith(STOPPED) && sameEmail(it.removePrefix(STOPPED).substringBeforeLast(':'), from)
            }
        prefs(context).edit {
            moved.forEach { (key, value) ->
                remove(key)
                putString(stoppedKey(to, key.substringAfterLast(':')), value as? String)
            }
        }
    }

    private fun stoppedKey(
        account: String,
        crewId: String,
    ) = "$STOPPED$account:$crewId"

    /**
     * Where the run's control was left. The first time it is the side the lines end on, all the way
     * down: clear of Play's feedback heading, its stars and its buttons.
     */
    fun spot(
        context: Context,
        rightToLeft: Boolean,
    ): DockSpot {
        val p = prefs(context)
        val first = if (rightToLeft) DockEdge.LEFT else DockEdge.RIGHT
        val edge = runCatching { DockEdge.valueOf(p.getString(EDGE, null) ?: "") }.getOrNull() ?: return DockSpot(first, 1f)
        return DockSpot(edge, p.getFloat(ALONG, 1f))
    }

    fun keepSpot(
        context: Context,
        spot: DockSpot,
    ) = prefs(context).edit {
        putString(EDGE, spot.edge.name)
        putFloat(ALONG, spot.along)
        OLD_SPOT.forEach(::remove)
    }

    internal fun dir(context: Context) = File(context.filesDir, DIR).apply { mkdirs() }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
