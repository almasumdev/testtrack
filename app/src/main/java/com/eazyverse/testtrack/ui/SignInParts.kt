package com.eazyverse.testtrack.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Ticket
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.SignInUi

// The pieces the sign-in sheet is built from, kept apart from the sheet itself (SignInSheet.kt),
// which is what decides which of them to show.

/** What a failure says when nothing more specific than "it did not work" is known. */
internal val DEFAULT_FAILURE: String
    get() = tr(R.string.sys_signin_failed_default)

/** What a failure says when the phone is online but TestTrack's own server could not be reached. */
internal val UNREACHABLE_FAILURE: String
    get() = tr(R.string.sys_signin_unreachable)

/** The line under the title: 14 on 20, in the second ink. */
@Composable
internal fun Why(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = Tt.colors.text2,
    )
}

/** Whatever the person can do, 20 below the line above it. */
@Composable
internal fun Actions(content: @Composable () -> Unit) {
    Spacer(Modifier.height(20.dp))
    content()
}

/**
 * An account row with nothing in it yet: the shape of what is arriving, not a spinner.
 * A circle and two bars, at 46 and 72 per cent of the width.
 */
@Composable
internal fun AccountSkeleton() {
    AccountRowFrame {
        Skeleton(width = 36.dp, height = 36.dp, corner = 18.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Skeleton(height = 11.dp, modifier = Modifier.fillMaxWidth(0.46f))
            Spacer(Modifier.height(8.dp))
            Skeleton(height = 11.dp, modifier = Modifier.fillMaxWidth(0.72f))
        }
    }
}

/** The account row's frame: 64 high, the shared hairline tile on the sheet's surface. */
@Composable
internal fun AccountRowFrame(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .tileFrame(fill = Tt.colors.sheet)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * Who just signed in: their Google picture, or their initial where there is none, with a faint
 * ring either way so a pale picture still has an edge. Without a name the address stands alone.
 */
@Composable
internal fun AccountRow(
    name: String?,
    email: String,
    photo: String?,
    /** The ink of the line under the name. */
    lineColor: Color = Tt.colors.text4,
    /** Both lines whole on as many lines as they need, for an account the reader has to recognise. */
    whole: Boolean = false,
) {
    val t = Tt.colors
    val letter = initialOf(name ?: email)
    val lines = if (whole) Int.MAX_VALUE else 1
    AccountRowFrame {
        Box(Modifier.size(36.dp).border(1.dp, t.ring, CircleShape)) {
            Avatar(
                photo = photo.orEmpty(),
                letter = letter,
                size = 36.dp,
                letterStyle = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = if (whole) 8.dp else 0.dp)) {
            Text(
                (name ?: email).isolated(),
                style = TextStyles.BodyLine,
                fontWeight = FontWeight.SemiBold,
                color = t.text,
                maxLines = lines,
                overflow = TextOverflow.Ellipsis,
            )
            if (name != null && email.isNotEmpty()) {
                Text(
                    email.isolated(),
                    style = TextStyles.SmallBody,
                    color = lineColor,
                    maxLines = lines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * It worked. The account, then either a thin bar while the app loads and the sheet goes on its own,
 * or, when there is something to read first, the card and an OK that the sheet waits for.
 */
@Composable
internal fun SignedIn(
    state: SignInUi.SignedIn,
    onOk: () -> Unit,
) {
    // The title row gives 12; the account row sits 16 under it.
    Spacer(Modifier.height(4.dp))
    AccountRow(state.name, state.email, state.photo)
    if (state.starterUsed || state.invitedTix > 0) {
        Spacer(Modifier.height(12.dp))
        // An invite needs the starter claim, so the two never both apply.
        if (state.starterUsed) StarterCard() else InvitedCard(state.invitedTix)
        Spacer(Modifier.height(20.dp))
        Primary(tr(R.string.sys_ok), onClick = onOk)
    } else {
        Spacer(Modifier.height(14.dp))
        ThinBar()
    }
}

/** Shown once per account, when this phone gave its starter tix to another one. */
@Composable
internal fun StarterCard() {
    NoticeCard(
        icon = Lucide.Ticket,
        tone = Tone.WARN,
        title = tr(R.string.sys_starter_title),
        body = trn(R.plurals.sys_starter_body, FeedRules.STARTER_TIX),
    )
}

/** Shown once per account, when a friend's invite brought it here. Says only what this account gets, and when. */
@Composable
internal fun InvitedCard(tix: Int) {
    NoticeCard(
        icon = Lucide.Ticket,
        tone = Tone.OK,
        title = tr(R.string.sys_invited_title),
        body = trn(R.plurals.sys_invited_body, tix),
    )
}

/** The one frame the sign-in sheet's notices share: a tinted icon and a title, then the words. */
@Composable
private fun NoticeCard(
    icon: ImageVector,
    tone: Tone,
    title: String,
    body: String,
) {
    val t = Tt.colors
    Column(
        Modifier
            .fillMaxWidth()
            .tileFrame()
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, size = 30.dp, tone = tone)
            Spacer(Modifier.width(10.dp))
            Text(
                title,
                style = TextStyles.BodyLine,
                fontWeight = FontWeight.SemiBold,
                color = t.text,
            )
        }
        Spacer(Modifier.height(9.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = t.text2,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
