package com.eazyverse.testtrack.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.CircleHelp
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ShieldAlert
import com.composables.icons.lucide.UserPlus
import com.composables.icons.lucide.UserX
import com.composables.icons.lucide.WifiOff
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.dateFormat
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.AccountFace
import com.eazyverse.testtrack.viewmodel.AccountNote
import java.time.Instant
import java.time.ZoneId

/*
 * The pieces of changing a Google account, shared by its page (AccountChangePage.kt) and the sheet the
 * old account gets when it signs in (MovedAccountSheet.kt).
 */

/** The page's and the sheet's words: 13.5 on 19. */
internal val AccountWords = TextStyles.DialogBody

private val SlotLabel = tileStyle(12f, 16f, FontWeight.Normal)
private val SlotEmail = tileStyle(15f, 20f, FontWeight.SemiBold)
private val SlotEmpty = tileStyle(15f, 20f, FontWeight.Normal)

private val SlotFace = 40.dp

/** A day with its year, "Jan 15, 2027", since these are weeks ahead and may be in the next one. */
internal fun dayAndYear(millis: Long): String = dated(millis, R.string.common_date_month_day_year)

/** A day of the last two weeks, "Jan 2". */
internal fun day(millis: Long): String = dated(millis, R.string.common_date_month_day)

private fun dated(
    millis: Long,
    pattern: Int,
): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dateFormat(pattern))

/**
 * The subject keeps these mails together for the team. The account in use is filled in, with a line
 * for the one the person wants; what happened is theirs to say above it.
 */
internal fun writeAboutAccount(
    context: Context,
    address: String,
) {
    val lines = listOfNotNull(address.takeIf { it.isNotBlank() }?.let { tr(R.string.account_mail_now, it) }, tr(R.string.account_mail_new))
    mail(context, "TestTrack Google account", "\n\n---\n" + lines.joinToString("\n") + " ")
}

// ---- the accounts ----------------------------------------------------------------------------

/** What stands at the end of an account's row. */
internal enum class SlotMark { OK, WARN }

/** The one card on the page, with an account to a row. */
@Composable
internal fun AccountsCard(
    modifier: Modifier = Modifier,
    rows: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .tileFrame(RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 4.dp),
        content = rows,
    )
}

/**
 * One account: what it is to the change, over its address, which wraps in full. With no [face] it is
 * the place of one not chosen yet. [joined] draws the dots from the row over it.
 */
@Composable
internal fun AccountSlot(
    label: String,
    face: AccountFace?,
    mark: SlotMark? = null,
    joined: Boolean = false,
) {
    val t = Tt.colors
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (joined) Modifier.dotsAbove(t.glassBorderStrong) else Modifier)
            .heightIn(min = 64.dp)
            .padding(vertical = 8.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (face == null) EmptyFace() else Face(face)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = SlotLabel, color = t.text3)
            if (face == null) {
                Text(tr(R.string.account_to_empty), style = SlotEmpty, color = t.text4)
            } else {
                Text(face.email.isolated(), style = SlotEmail, color = t.text)
            }
        }
        if (mark != null) {
            Spacer(Modifier.width(12.dp))
            Mark(mark)
        }
    }
}

@Composable
private fun Face(face: AccountFace) {
    Box(Modifier.size(SlotFace).border(1.dp, Tt.colors.ring, CircleShape)) {
        Avatar(
            photo = face.photo.orEmpty(),
            letter = initialOf(face.name.ifBlank { face.email }),
            size = SlotFace,
            letterStyle = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
        )
    }
}

@Composable
private fun EmptyFace() {
    val t = Tt.colors
    val line = t.glassBorderStrong
    Box(
        Modifier.size(SlotFace).drawBehind {
            val wide = 1.5.dp.toPx()
            val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.5.dp.toPx()))
            drawCircle(line, radius = (size.minDimension - wide) / 2, style = Stroke(wide, pathEffect = dashes))
        },
        contentAlignment = Alignment.Center,
    ) { Icon(Lucide.UserPlus, null, Modifier.size(18.dp), tint = t.text4) }
}

@Composable
private fun Mark(mark: SlotMark) {
    val t = Tt.colors
    val ok = mark == SlotMark.OK
    Box(
        Modifier.size(22.dp).clip(CircleShape).background(if (ok) t.okBg else t.warnBg),
        contentAlignment = Alignment.Center,
    ) {
        if (ok) {
            Icon(Lucide.Check, null, Modifier.size(14.dp), tint = t.ok)
        } else {
            // Lucide has this one only inside a circle of its own.
            Canvas(Modifier.size(14.dp)) {
                val unit = size.width / 24
                drawLine(t.warn, Offset(12 * unit, 5 * unit), Offset(12 * unit, 14 * unit), 2.6f * unit, StrokeCap.Round)
                drawCircle(t.warn, 1.4f * unit, Offset(12 * unit, 19 * unit))
            }
        }
    }
}

/** Dots between this row's face and the one over it, 20 long across the rows' edge. */
private fun Modifier.dotsAbove(ink: Color): Modifier =
    drawBehind {
        val wide = 2.dp.toPx()
        val middle = SlotFace.toPx() / 2
        val x = if (layoutDirection == LayoutDirection.Ltr) middle else size.width - middle
        val half = 9.dp.toPx()
        drawLine(
            ink,
            Offset(x, -half),
            Offset(x, half),
            strokeWidth = wide,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 2 * wide)),
        )
    }

// ---- lines and notes -------------------------------------------------------------------------

/** A line that starts with its icon, which grows with the words. */
@Composable
internal fun AccountLine(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = Tt.colors.leafAccent,
    ink: Color = Tt.colors.text2,
    gap: Dp = 10.dp,
) = AccountLine(icon, AnnotatedString(text), modifier, tint, ink, gap)

@Composable
private fun AccountLine(
    icon: ImageVector,
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    tint: Color = Tt.colors.leafAccent,
    ink: Color = Tt.colors.text2,
    gap: Dp = 10.dp,
) {
    val size = with(LocalDensity.current) { 16.sp.toDp() }
    IconLine(icon, tint, text, AccountWords, ink, modifier.fillMaxWidth(), iconSize = size, gap = gap)
}

/** A filled note: amber for something to look at, red for what did not work, quiet for a plain fact. */
@Composable
internal fun AccountNoteBox(
    icon: ImageVector,
    tone: Tone,
    text: String,
    modifier: Modifier = Modifier,
) {
    val t = Tt.colors
    val (ground, tint) =
        when (tone) {
            Tone.WARN -> t.warnBg to t.warn
            Tone.BAD -> t.badBg to t.bad
            else -> t.glass2 to t.leafAccent
        }
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ground)
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) { AccountLine(icon, text, tint = tint, ink = t.text, gap = 8.dp) }
}

/**
 * For somebody leaving an account that another person has too: support, because this change can be
 * taken back from there. The whole note opens the mail.
 */
@Composable
internal fun SharedAccountNote(
    /** How long the old account can take the change back. */
    undoDays: Int,
    enabled: Boolean,
    onSupport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = Tt.colors
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(t.glass2)
            .clickable(enabled = enabled, role = Role.Button, onClick = onSupport)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val link = SpanStyle(t.leafAccent, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)
        AccountLine(Lucide.ShieldAlert, styledN(R.plurals.account_shared, undoDays, b = link), ink = t.text, gap = 8.dp)
    }
}

/**
 * On the You page under the person, for as long as the last change can be changed back: whoever has a
 * signed-in phone can see it was changed, on [day], and undo it.
 */
@Composable
internal fun AccountChangedCard(
    day: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .tileFrame(RoundedCornerShape(16.dp))
            .padding(start = 14.dp, end = 14.dp, top = 12.dp),
    ) {
        AccountLine(Lucide.ArrowLeftRight, tr(R.string.account_notice, day))
        // Its words start on the line's edge: the button brings 8 of its own.
        InlineAction(
            tr(R.string.account_undo),
            Modifier.offset(x = (-8).dp),
            color = Tt.colors.leafAccent,
            words = AccountWords,
            onClick = onUndo,
        )
    }
}

/** What went wrong, read out as it appears. [text] is the page's or the sheet's own way to say it. */
@Composable
internal fun AccountNoteBox(
    note: AccountNote,
    text: String,
    modifier: Modifier = Modifier,
) {
    val (icon, tone) =
        when (note) {
            is AccountNote.WrongAccount, AccountNote.SameAccount, AccountNote.AlreadyUsed, AccountNote.NotTheOldAccount ->
                Lucide.CircleAlert to Tone.WARN
            AccountNote.ChooserClosed -> Lucide.Info to Tone.QUIET
            AccountNote.NoGoogleAccount -> Lucide.UserX to Tone.WARN
            AccountNote.TookTooLong -> Lucide.Clock to Tone.WARN
            AccountNote.Offline -> Lucide.WifiOff to Tone.BAD
            is AccountNote.Failed -> Lucide.CircleAlert to Tone.BAD
            is AccountNote.Limited -> Lucide.Clock to Tone.WARN
            // It may have worked, so it never looks like a failure.
            AccountNote.NoAnswer -> Lucide.CircleHelp to Tone.WARN
        }
    AccountNoteBox(icon, tone, text, modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

/** A note in the words of the page's steps. */
internal fun noteWords(note: AccountNote): String =
    when (note) {
        is AccountNote.WrongAccount -> tr(R.string.account_note_wrong, note.chosen.isolated(), note.current.isolated())
        AccountNote.SameAccount -> tr(R.string.account_note_same)
        AccountNote.AlreadyUsed -> tr(R.string.account_note_used)
        AccountNote.NotTheOldAccount -> tr(R.string.account_note_not_old)
        AccountNote.ChooserClosed -> tr(R.string.account_note_closed)
        AccountNote.NoGoogleAccount -> tr(R.string.account_note_none)
        AccountNote.TookTooLong -> tr(R.string.account_note_slow)
        AccountNote.Offline -> tr(R.string.account_note_offline)
        is AccountNote.Failed -> note.message ?: tr(R.string.account_note_failed)
        is AccountNote.Limited -> note.message
        AccountNote.NoAnswer -> tr(R.string.account_note_no_answer)
    }

// ---- the page --------------------------------------------------------------------------------

/** The quiet way out under a page's or a sheet's main button. */
@Composable
internal fun AccountLink(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) = InlineAction(
    label,
    Modifier.padding(top = 6.dp),
    enabled = enabled,
    color = Tt.colors.leafAccent,
    fullWidth = true,
    words = AccountWords,
    onClick = onClick,
)

/** The room of an [AccountLink] where there is none, so the button over it stays put from step to step. */
@Composable
internal fun AccountLinkRoom() =
    Box(Modifier.alpha(0f).clearAndSetSemantics {}) { AccountLink(tr(R.string.common_try_again), enabled = false) {} }

/**
 * A page whose [foot] stands at the bottom while it all fits, and otherwise follows [top] as the page
 * scrolls. The foot ends in an [AccountLink] or its room, which is also the space under it.
 */
@Composable
internal fun FootedPage(
    bar: PaddingValues,
    top: @Composable ColumnScope.() -> Unit,
    foot: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(bar)) {
        val whole = maxHeight
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier
                    .widthIn(max = PageMax)
                    .fillMaxWidth()
                    .heightIn(min = whole)
                    .padding(start = Gutter, end = Gutter, top = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.fillMaxWidth(), content = top)
                Column(Modifier.fillMaxWidth().padding(top = 20.dp), content = foot)
            }
        }
    }
}

/** How a page that is not a step begins: the robot, what happened, and the [lines] about it. */
@Composable
internal fun AccountOutcome(
    prop: Prop,
    title: String,
    lines: List<AnnotatedString>,
) {
    val words: @Composable () -> Unit = {
        Column(Modifier.widthIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            lines.forEach {
                Text(it, Modifier.fillMaxWidth(), style = AccountWords, color = Tt.colors.text2, textAlign = TextAlign.Center)
            }
        }
    }
    RobotState(
        prop,
        title,
        line = "",
        fill = false,
        pad = PaddingValues(start = 12.dp, top = 28.dp, end = 12.dp),
        footer = words.takeIf { lines.isNotEmpty() },
        footerGap = 6.dp,
    )
}
