package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import kotlinx.coroutines.delay

/*
 * How the crew gets past an app's sign-in, asked the way Play Console's App access asks it: does
 * it need one at all, and if so the username, the password, and anything else. A crew is fourteen
 * people doing for a fortnight what Play's reviewers do once, so they need the same three things.
 *
 * The server keeps one short note per seat, so the three are written into it as labelled lines
 * and read back out of it into labelled rows with a copy button each. A note written before this,
 * or one that does not follow the shape, is shown as it was written.
 */

/** A seat note's sign-in, read back out of it. */
data class SignIn(
    val username: String,
    val password: String,
    val also: String,
)

internal const val SIGN_IN_USER_MAX = 80
internal const val SIGN_IN_PASS_MAX = 80
internal const val SIGN_IN_ALSO_MAX = 90

// The stored format of a seat's note: written by one phone, parsed by another. Never translated.
// What a screen calls the three parts is its own words.
private const val USER = "Username: "
private const val PASS = "Password: "
private const val ALSO = "Also: "

/** The note for a seat: the given parts as labelled lines, empty ones left out. Fits in 280. */
fun signInNotes(
    username: String,
    password: String,
    also: String,
): String =
    listOfNotNull(
        username
            .trim()
            .take(SIGN_IN_USER_MAX)
            .takeIf { it.isNotEmpty() }
            ?.let { USER + it },
        password
            .trim()
            .take(SIGN_IN_PASS_MAX)
            .takeIf { it.isNotEmpty() }
            ?.let { PASS + it },
        also
            .trim()
            .take(SIGN_IN_ALSO_MAX)
            .takeIf { it.isNotEmpty() }
            ?.let { ALSO + it },
    ).joinToString("\n")

/** The sign-in in a seat's note, or null when the note is not one of ours. */
fun readSignIn(notes: String): SignIn? {
    val lines = notes.trim().lines()
    if (lines.none { it.startsWith(USER) || it.startsWith(PASS) }) return null
    var user = ""
    var pass = ""
    val also = StringBuilder()
    var inAlso = false
    for (line in lines) {
        when {
            line.startsWith(USER) && !inAlso -> user = line.removePrefix(USER).trim()
            line.startsWith(PASS) && !inAlso -> pass = line.removePrefix(PASS).trim()
            line.startsWith(ALSO) && !inAlso -> {
                inAlso = true
                also.append(line.removePrefix(ALSO).trim())
            }
            // Anything after "Also:" is part of it, a second line of instructions included.
            inAlso -> also.append('\n').append(line.trim())
            else -> return null
        }
    }
    return SignIn(user, pass, also.toString().trim())
}

/** A note not in our shape, without the label an "anything else" alone is stored under. */
fun plainNote(notes: String): String = notes.trim().removePrefix(ALSO)

/** A sign-in as it is typed: what the seat page and the edit sheet both ask, under the same rules. */
data class SignInDraft(
    val needed: Boolean = false,
    val username: String = "",
    val password: String = "",
    val also: String = "",
) {
    /** What the seat carries for the crew: the sign-in as labelled lines, or nothing. */
    val notes: String get() = if (needed) signInNotes(username, password, also) else ""

    /** No sign-in, or one the crew can actually use: a username and password, or instructions. */
    val ready: Boolean
        get() = !needed || (username.isNotBlank() && password.isNotBlank()) || also.isNotBlank()
}

/**
 * A seat's note back in the fields, or null when it does not fit them. One written before the
 * fields goes under "anything else" as it is; a longer one is never cut to fit.
 */
fun signInDraft(notes: String): SignInDraft? {
    if (notes.isBlank()) return SignInDraft()
    val read = readSignIn(notes) ?: SignIn("", "", plainNote(notes))
    val fits =
        read.username.length <= SIGN_IN_USER_MAX &&
            read.password.length <= SIGN_IN_PASS_MAX &&
            read.also.length <= SIGN_IN_ALSO_MAX
    return if (fits) SignInDraft(true, read.username, read.password, read.also) else null
}

/** What the add page asks, Play Console's App access in four fields. */
@Composable
internal fun SignInFields(
    needed: Boolean,
    onNeeded: (Boolean) -> Unit,
    username: String,
    onUsername: (String) -> Unit,
    password: String,
    onPassword: (String) -> Unit,
    also: String,
    onAlso: (String) -> Unit,
    /** False while it is being saved: nothing can be typed or chosen. */
    enabled: Boolean = true,
) {
    TwoChoice(
        tr(R.string.seat_signin_question),
        tr(R.string.seat_signin_no),
        tr(R.string.seat_signin_yes),
        !needed,
        enabled,
    ) { onNeeded(!it) }
    if (!needed) return
    Spacer(Modifier.height(8.dp))
    Text(
        tr(R.string.seat_signin_why),
        style = TextStyles.SmallBody,
        color = Tt.colors.text2,
    )
    SeatSignInFields(username, onUsername, password, onPassword, also, onAlso, enabled)
}

/** The seat page's three fields: notched outlined boxes, 20 apart and 20 under the line above. */
@Composable
private fun SeatSignInFields(
    username: String,
    onUsername: (String) -> Unit,
    password: String,
    onPassword: (String) -> Unit,
    also: String,
    onAlso: (String) -> Unit,
    enabled: Boolean,
) {
    Spacer(Modifier.height(20.dp))
    OutlinedField(
        value = username,
        onValueChange = { onUsername(it.take(SIGN_IN_USER_MAX)) },
        label = tr(R.string.seat_signin_user_field),
        placeholder = "test@example.com",
        keyboardType = KeyboardType.Email,
        imeAction = ImeAction.Next,
        enabled = enabled,
    )
    Spacer(Modifier.height(20.dp))
    OutlinedField(
        value = password,
        onValueChange = { onPassword(it.take(SIGN_IN_PASS_MAX)) },
        label = tr(R.string.seat_signin_password),
        placeholder = tr(R.string.seat_signin_password_hint),
        password = true,
        imeAction = ImeAction.Next,
        enabled = enabled,
    )
    Spacer(Modifier.height(20.dp))
    OutlinedField(
        value = also,
        onValueChange = { onAlso(it.take(SIGN_IN_ALSO_MAX)) },
        label = tr(R.string.seat_signin_also),
        placeholder = tr(R.string.seat_signin_also_hint),
        singleLine = false,
        minLines = 3,
        maxLines = 6,
        capitalization = KeyboardCapitalization.Sentences,
        imeAction = ImeAction.Default,
        maxLength = SIGN_IN_ALSO_MAX,
        enabled = enabled,
    )
}

/**
 * A seat's sign-in as a member sees it: each part on its own row with a copy button, because it is
 * about to be typed into somebody else's sign-in screen. Any other note is shown as written.
 */
@Composable
internal fun SignInDetails(
    notes: String,
    modifier: Modifier = Modifier,
) {
    val signIn = readSignIn(notes)
    if (signIn == null) {
        SelectionContainer {
            Text(plainNote(notes), modifier, style = MaterialTheme.typography.bodySmall.typed(), color = Tt.colors.text)
        }
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (signIn.username.isNotEmpty()) {
            CopyRow(tr(R.string.seat_signin_username), tr(R.string.seat_signin_copy_username), signIn.username)
        }
        if (signIn.password.isNotEmpty()) {
            CopyRow(tr(R.string.seat_signin_password), tr(R.string.seat_signin_copy_password), signIn.password)
        }
        if (signIn.also.isNotEmpty()) {
            SelectionContainer {
                Text(
                    signIn.also,
                    Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall.typed(),
                    color = Tt.colors.text,
                )
            }
        }
    }
}

@Composable
private fun CopyRow(
    label: String,
    /** What the copy button is read out as. */
    copyLabel: String,
    value: String,
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_500)
            copied = false
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(72.dp), style = MaterialTheme.typography.bodySmall, color = Tt.colors.text3)
        SelectionContainer(Modifier.weight(1f)) {
            Text(value, style = MaterialTheme.typography.bodySmall.asWritten(), fontWeight = FontWeight.SemiBold, color = Tt.colors.text)
        }
        IconButton(
            onClick = {
                clipboard.setText(AnnotatedString(value))
                copied = true
            },
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                if (copied) Lucide.Check else Lucide.Copy,
                contentDescription = if (copied) tr(R.string.seat_copied) else copyLabel,
                modifier = Modifier.size(16.dp),
                tint = if (copied) Tt.colors.ok else Tt.colors.text3,
            )
        }
    }
}
