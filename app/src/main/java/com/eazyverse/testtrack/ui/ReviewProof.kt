package com.eazyverse.testtrack.ui

import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.ImageUp
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Text
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.ChatThread
import com.eazyverse.testtrack.domain.clockTime
import com.eazyverse.testtrack.domain.dateFormat
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.ProofEditing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * The capture half of the review: the one-time guide, the ask for "Display over other apps", and
 * step four, the Send page: the picture box, the text with its count, and the developer's messages.
 */

/**
 * How the Google Play step works, shown once: the first time somebody taps "Open Google Play".
 * Saying it before Play opens is the difference between a button they expect and one that
 * appears from nowhere over somebody else's app.
 */
@Composable
fun ReviewGuideDialog(
    live: Boolean,
    onOk: () -> Unit,
    onDismiss: () -> Unit,
) {
    Ask(
        title = tr(if (live) R.string.review_guide_title_live else R.string.review_guide_title_closed),
        note = tr(R.string.review_guide_note),
        confirm = tr(R.string.review_guide_ok),
        dismiss = null,
        onConfirm = onOk,
        onDismiss = onDismiss,
    ) {
        DialogSteps(
            (
                if (live) {
                    listOf(R.string.review_guide_opens, R.string.review_guide_rate, R.string.review_guide_posted)
                } else {
                    listOf(R.string.review_guide_opens, R.string.review_guide_testing, R.string.review_guide_sent)
                }
            ).map { AnnotatedString(tr(it)) },
        )
    }
}

/** The camera button floats over Play, which needs the one grant Android only gives in Settings. */
@Composable
fun OverlayPermissionDialog(
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    Ask(
        title = tr(R.string.review_overlay_title),
        icon = Lucide.Layers,
        body = tr(R.string.review_overlay_body),
        confirm = tr(R.string.review_overlay_open),
        onConfirm = onOpen,
        onDismiss = onDismiss,
    )
}

/** The review screenshot's tools: crop and turn, and boxes over anything personal. */
private val ProofTools = setOf(PictureTool.CROP, PictureTool.HIDE)

/**
 * The screenshot in the picture editor before it is used: crop it and hide anything personal. The
 * edited picture is written by [ProofEditing.save] and its file goes to [onKeep], which returns once
 * it is kept (the editor waits for that) and throws when it could not be. Closing without using it
 * keeps the picture as it was. The button and failure words default to a review screenshot's; another use passes its own.
 */
@Composable
internal fun ProofPictureEditor(
    uri: Uri,
    onKeep: suspend (Uri) -> Unit,
    onClose: () -> Unit,
    primaryLabel: String = tr(R.string.review_editor_use),
    failText: String = tr(R.string.review_editor_failed),
) {
    val context = LocalContext.current
    PictureEditor(
        source = uri,
        tools = ProofTools,
        primaryLabel = primaryLabel,
        failText = failText,
        unreadable = tr(R.string.review_editor_unreadable),
        write = { ProofEditing.save(context, it) },
        onDone = onKeep,
        onClose = onClose,
    )
}

/**
 * Step four, the Send page under the route. A new screenshot asked for starts with what was sent
 * and the developer's ask; no review box starts with its half-pay note. Then the picture box, the
 * text with its count (not when only a new screenshot is asked for), who sees the picture, and
 * what the developer asked, as their own messages.
 */
@Composable
internal fun SendProof(
    job: ReviewJob,
    shown: Uri?,
    note: String,
    onNote: (String) -> Unit,
    onCapture: () -> Unit,
    /** Null where the picture must be taken now, on Play, rather than picked. */
    onGallery: (() -> Unit)?,
    onRemove: () -> Unit,
    /** Opens the editor that covers anything personal. */
    onEdit: (Uri) -> Unit,
    /** What is happening to the picture right now, if anything. */
    working: String? = null,
    /** The picture is going to TestTrack: [working] only dims it, the Send button shows the progress. */
    sending: Boolean = false,
) {
    val rechecking = job.rechecking
    val updating = job.updating
    val half = job.noBox && !rechecking && !updating
    val developer = ThreadApp(job.post.packageName, job.post.appName, job.post.icon)
    Column(Modifier.fillMaxWidth()) {
        if (updating) {
            Thread {
                ThreadGroup(
                    listOf(ThreadPart.Picture(job.review.proofRef, width = 110.dp, height = 150.dp)),
                    side = ThreadSide.RIGHT,
                    time = tr(R.string.review_send_what_you_sent),
                )
            }
        } else if (rechecking || half) {
            Thread {
                if (rechecking) RecheckAsked(job, developer)
                if (half) {
                    ThreadNote(
                        noteText(tr(R.string.review_send_no_box_note)),
                        NoteTone.INFO,
                        Lucide.Coins,
                        more =
                            strong(
                                R.string.review_send_no_box_more,
                                trn(R.plurals.common_tix, job.reward),
                                trn(R.plurals.review_chars_or_more, job.needsChars),
                            ),
                        moreTitle = tr(R.string.review_half_pay_title),
                    )
                }
            }
        }
        SmallHeading(
            tr(if (rechecking || updating) R.string.review_send_heading_new else R.string.review_send_heading),
            info = proofInfo(job),
        )
        ProofBox(
            picture = shown,
            onCapture = onCapture,
            onGallery = onGallery,
            onRemove = onRemove,
            onHideDetails = { shown?.let(onEdit) },
            onRetake = onCapture,
            onOpen = shown?.let { picture -> { onEdit(picture) } },
            working = working,
            dimOnly = sending,
        )
        if (!rechecking) {
            Spacer(Modifier.height(20.dp))
            SendNote(job, note, onNote)
        }
        Spacer(Modifier.height(10.dp))
        if (updating) {
            InfoLine(
                tr(R.string.review_send_one_update),
                icon = Lucide.ImageUp,
                info = tr(R.string.review_send_one_update_more),
                infoTitle = tr(R.string.review_send_one_update_title),
                infoLook = InfoDotLook.ACCENT,
            )
        } else {
            InfoLine(
                tr(R.string.review_send_sees),
                icon = Lucide.EyeOff,
                info = tr(R.string.review_send_sees_more),
                infoTitle = tr(R.string.review_send_sees_title),
                infoLook = InfoDotLook.ACCENT,
            )
        }
        if (!rechecking && !updating && !job.noBox) ProveAsks(job, developer)
    }
}

/** What the picture has to show, behind the heading's (i). */
private fun proofInfo(job: ReviewJob): String =
    when {
        job.updating && job.live && !job.noBox -> tr(R.string.review_proof_update_live)
        job.rechecking -> tr(R.string.review_proof_recheck)
        job.noBox -> tr(R.string.review_proof_no_box)
        job.live -> tr(R.string.review_proof_live)
        else -> tr(R.string.review_proof_closed)
    }

/** The text that goes with the picture: its count under it, and the ready review one tap away. */
@Composable
private fun SendNote(
    job: ReviewJob,
    note: String,
    onNote: (String) -> Unit,
) {
    val t = Tt.colors
    val needs = job.needsChars
    val max = if (needs > 0) NOTE_MAX else OPTIONAL_NOTE_MAX
    val have = plainLength(note)
    OutlinedField(
        value = note,
        onValueChange = { onNote(it.take(max)) },
        label = proofLabel(job),
        placeholder = proofHint(job),
        singleLine = false,
        minLines = 3,
        maxLines = 6,
        imeAction = ImeAction.Default,
        maxLength = max,
        hint =
            when {
                needs <= 0 -> null
                have >= needs -> trn(R.plurals.review_note_enough, have)
                else -> trn(R.plurals.review_note_count, needs, have, needs)
            },
        hintTone =
            when {
                needs <= 0 -> null
                have >= needs -> t.ok
                have > 0 -> t.warn
                else -> t.text3
            },
    )
    val ready = if (job.updating) null else readyReview(job)
    if (ready != null && note.trim() != ready.trim()) {
        Spacer(Modifier.height(2.dp))
        Box(Modifier.offset(x = (-8).dp)) {
            InlineAction(tr(R.string.review_note_put_ready), leading = Lucide.Text.mirrored()) { onNote(ready.take(max)) }
        }
    }
}

/** The box's label: the review's own words on a live app, feedback otherwise. */
private fun proofLabel(job: ReviewJob): String =
    when {
        job.needsChars <= 0 -> tr(R.string.review_note_label_optional)
        job.live && !job.noBox -> tr(R.string.review_note_label_live)
        else -> tr(R.string.review_note_label_closed)
    }

/** What goes in the box, said inside it once it has focus. */
private fun proofHint(job: ReviewJob): String? =
    when {
        job.updating ->
            tr(if (job.live && !job.noBox) R.string.review_note_hint_update_live else R.string.review_note_hint_update)
        job.needsChars <= 0 -> null
        job.noBox -> tr(R.string.review_note_hint_no_box)
        job.live -> tr(R.string.review_note_hint_live)
        else -> tr(R.string.review_note_hint_closed)
    }

/**
 * The developer could not find it on Play: the first screenshot on the right, their ask on the
 * left under the app's icon, and by when the new one has to come.
 */
@Composable
private fun RecheckAsked(
    job: ReviewJob,
    developer: ThreadApp,
) {
    val review = job.review
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val hour24 = DateFormat.is24HourFormat(LocalContext.current)
    val sent = instantOf(review.submittedAt)
    val asked = instantOf(review.checkedAt)
    sent?.let { ThreadDay(ChatThread.dayLabel(it.atZone(zone).toLocalDate(), today)) }
    if (review.proofRef.isNotBlank()) {
        ThreadGroup(
            listOf(ThreadPart.Picture(review.proofRef, width = 110.dp, height = 150.dp)),
            side = ThreadSide.RIGHT,
            time = tr(R.string.review_recheck_first),
        )
    }
    if (asked != null && (sent == null || !sameDay(sent, asked, zone))) {
        ThreadDay(ChatThread.dayLabel(asked.atZone(zone).toLocalDate(), today))
    }
    ThreadGroup(
        listOf(ThreadPart.Words(askedForNew)),
        face = ThreadFace.APP,
        app = developer,
        time = ChatThread.clock(asked, hour24 = hour24),
    )
    job.checkBy?.let { due ->
        val by = sendBy(due, zone, hour24)
        ThreadNote(styled(R.string.review_recheck_send_by, by, b = NoteBold), NoteTone.WARN, Lucide.Clock)
    }
}

/** "Sat, 2:10 PM", or "Sat, 14:10" on a 24 hour phone: the day and the time a new screenshot is due. */
private fun sendBy(
    due: Instant,
    zone: ZoneId,
    hour24: Boolean,
): String =
    tr(
        R.string.review_recheck_day_time,
        due.atZone(zone).format(dateFormat(R.string.common_date_weekday)),
        clockTime(due, hour24, zone),
    )

/** What the developer said, as the reviewer reads it, when asking for a new screenshot. */
internal val askedForNew: String
    get() = tr(R.string.review_recheck_asked)

private const val NOTE_MAX = 600

/** An optional note is a line or two for the developer, not a review. */
private const val OPTIONAL_NOTE_MAX = 280
