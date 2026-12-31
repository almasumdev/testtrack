package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mail
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.InviteRefusal
import com.eazyverse.testtrack.viewmodel.looksLikeEmail
import kotlinx.coroutines.launch

/*
 * Asking somebody to test, by the exact email of their TestTrack account. The server answers only
 * when the invite is sent, so the field checks the address's shape and the answer comes after Send:
 * no such account under the field, an account that can't be asked beside it, or the sheet closes.
 */

/** Longest address the server takes. */
private const val EMAIL_MAX = 320

@Composable
internal fun PrivateAddSheet(
    appName: String,
    packageName: String,
    icon: String,
    crewName: String,
    busy: Boolean,
    refusal: InviteRefusal?,
    /** The address, and a way to close the sheet once the invite is sent. */
    onSend: (String, () -> Unit) -> Unit,
    onDismiss: () -> Unit,
    /** The card for an app that has to move to our new testers group first, in place of the server's words. */
    moveCard: (@Composable () -> Unit)? = null,
) {
    val t = Tt.colors
    var email by rememberSaveable { mutableStateOf("") }
    // A refusal stands for the address it was given for: change it and the sheet asks afresh.
    // The app being on an older group stands for every address.
    val moving = refusal?.toMove == true && moveCard != null
    val refused = refusal?.takeIf { !moving && it.email.equals(email.trim(), ignoreCase = true) }
    val ready = looksLikeEmail(email) && refused == null && !moving && !busy
    PickerSheet(
        title = tr(R.string.lobby_add_title),
        onDismiss = onDismiss,
        subtitle = tr(R.string.lobby_add_until, crewName),
        subtitleSingleLine = true,
        skipHalf = true,
        leading = { AppMark(packageName, appName, icon, size = 36.dp, ownIcon = true) },
    ) { close ->
        val send = { if (ready) onSend(email.trim()) { close {} } }
        val scroll = rememberScrollState()
        val scope = rememberCoroutineScope()
        Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(top = 6.dp, bottom = 12.dp)) {
            OutlinedField(
                value = email,
                onValueChange = { email = it.take(EMAIL_MAX) },
                label = tr(R.string.lobby_add_email),
                leadingIcon = Lucide.Mail,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Send,
                onImeAction = send,
                error = refused?.takeIf { it.noAccount }?.message,
                hint = if (refused != null && !refused.noAccount) refused.message else tr(R.string.lobby_add_hint),
            )
            when {
                moving && !busy -> {
                    Spacer(Modifier.height(12.dp))
                    moveCard?.invoke()
                }
                busy -> FoundRow(null, email.trim(), null, Modifier.padding(top = 12.dp))
                refused?.noAccount == true ->
                    IconLine(
                        Lucide.Info,
                        t.text4,
                        AnnotatedString(tr(R.string.lobby_add_check_spelling)),
                        TextStyles.DialogNote,
                        t.text4,
                        Modifier.padding(top = 12.dp),
                    )
                // Only a refusal about the person has a row for them; one about the app is the hint.
                refused != null && refused.code in InviteRefusal.INLINE ->
                    FoundRow(refused.code, refused.email, refusedChip(refused.code), Modifier.padding(top = 12.dp))
            }
            Spacer(Modifier.height(14.dp))
            if (moving && !busy) {
                AskHint(AskBlock.GROUP, shortBy = 0) { scope.launch { scroll.animateScrollTo(0) } }
                Spacer(Modifier.height(8.dp))
            }
            Primary(
                tr(R.string.lobby_add_send),
                Modifier.fillMaxWidth(),
                busy = busy,
                enabled = ready,
                mark = rememberVectorPainter(Lucide.Mail),
                onClick = send,
            )
        }
    }
}

/** What the chip beside a refused address says: who that account is to this app. */
private fun refusedChip(code: String): Pair<String, Tone> =
    when (code) {
        InviteRefusal.OWN_ACCOUNT -> tr(R.string.lobby_add_chip_you) to Tone.QUIET
        InviteRefusal.ALREADY_TESTING -> tr(R.string.lobby_add_chip_testing) to Tone.OK
        else -> tr(R.string.lobby_add_chip_declined) to Tone.BAD
    }

/**
 * The account an address belongs to, in a bordered row under the field: shimmering while the
 * invite is on its way ([code] null), else its address with a chip saying why it can't be asked.
 */
@Composable
private fun FoundRow(
    code: String?,
    email: String,
    chip: Pair<String, Tone>?,
    modifier: Modifier = Modifier,
) {
    CrewCard(modifier, padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (code == null) {
                Skeleton(width = 40.dp, height = 40.dp, corner = 20.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Skeleton(width = 120.dp, height = 15.dp)
                    Spacer(Modifier.height(6.dp))
                    Skeleton(width = 170.dp, height = 12.dp)
                }
                return@Row
            }
            Avatar("", initialOf(email), size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                email.isolated(),
                Modifier.weight(1f),
                style = TextStyles.ListName,
                fontWeight = FontWeight.SemiBold,
                color = Tt.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            chip?.let { (text, tone) ->
                Spacer(Modifier.width(8.dp))
                StatusChip(text, tone, size = ChipSize.SMALL)
            }
        }
    }
}
