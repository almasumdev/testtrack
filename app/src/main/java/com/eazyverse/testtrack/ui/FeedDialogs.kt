package com.eazyverse.testtrack.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.ImagePlus
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Scale
import com.eazyverse.testtrack.domain.WireReason
import com.eazyverse.testtrack.ui.theme.Tt

/**
 * Refusing a review, which costs something, in a sheet over the review.
 *
 * The reason is required because the reviewer answers it and the team decides by it: a refusal
 * with no account of itself asks them to guess, and one of the two people involved pays for that. Ticking what was missing is enough; with nothing ticked, a few words are.
 */
@Composable
fun FeedRefuseSheet(
    onRefuse: (String, Uri?) -> Unit,
    onDismiss: () -> Unit,
    /** What refusing holds from the owner until the team decides. */
    stake: Int = FeedRules.STAKE,
    /** Characters of text the request asked for, which adds the text's own problems to tick. */
    needsChars: Int = 0,
) {
    var reason by remember { mutableStateOf("") }
    // What was missing, ticked: the team sees these first, then any words of the owner's own.
    val problems = remember(needsChars) { refuseProblems(needsChars) }
    var ticked by remember { mutableStateOf(emptySet<WireReason>()) }
    var picture by remember { mutableStateOf<Uri?>(null) }
    // Sent in the wire's words, whatever this phone shows beside the boxes.
    val sent = (problems.filter { it in ticked }.map { it.wire } + listOfNotNull(reason.trim().ifBlank { null })).joinToString(". ")
    val enough = ticked.isNotEmpty() || reason.trim().length >= REFUSE_MIN_CHARS
    val pick = rememberImagePicker { uri -> if (uri != null) picture = uri }
    val hours = "${FeedRules.ANSWER_HOURS} hours"
    val t = Tt.colors
    PickerSheet(
        title = "Refuse this review?",
        onDismiss = onDismiss,
        skipHalf = true,
        fitMax = 0.9f,
        leading = { IconTile(Lucide.Scale, 36.dp, corner = 12.dp, glyph = 18.dp, tint = Tone.ACCENT.ink()) },
    ) { close ->
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 18.dp)) {
            InfoLine(
                strong("$stake tix are held from you until the TestTrack team decides.", "$stake tix"),
                icon = Lucide.Lock,
                info =
                    strong(
                        "The reviewer has $hours to answer. Then the team decides. If they agree with you, the tix come " +
                            "back and the slot opens again. If not, the reviewer is paid and you pay up to $stake tix.",
                        hours,
                    ),
                infoTitle = "What refusing starts",
                infoLook = InfoDotLook.ACCENT,
            )
            Spacer(Modifier.height(16.dp))
            Text("What was missing", style = tileStyle(14f, 18f, FontWeight.Bold), color = t.text)
            Spacer(Modifier.height(2.dp))
            problems.forEach { problem ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .toggleable(problem in ticked, role = Role.Checkbox) { on ->
                            ticked = if (on) ticked + problem else ticked - problem
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = problem in ticked, onCheckedChange = null)
                    Spacer(Modifier.width(12.dp))
                    Text(problem.label, style = tileStyle(14.5f, 19f, FontWeight.Normal), color = t.text)
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedField(
                value = reason,
                onValueChange = { reason = it.take(FeedRules.REFUSE_MAX) },
                label = if (ticked.isEmpty()) "What is wrong with it" else "Anything else",
                placeholder =
                    if (ticked.isEmpty()) {
                        "A few words. The reviewer sees this too."
                    } else {
                        "Optional. The reviewer sees this too."
                    },
                singleLine = false,
                minLines = 3,
                maxLines = 6,
                maxLength = FeedRules.REFUSE_MAX,
            )
            Spacer(Modifier.height(10.dp))
            // Shown to the team beside the reviewer's own: the Play page with no review on it.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RowPill(
                    if (picture == null) "Add your screenshot" else "Change your screenshot",
                    PillKind.SOFT,
                    leading = Lucide.ImagePlus,
                    leadingSize = 15.dp,
                ) { pick() }
                if (picture != null) RowPill("Remove", PillKind.GHOST) { picture = null }
            }
            Spacer(Modifier.height(8.dp))
            InfoLine("The reviewer sees it. Hide your name and email.", icon = Lucide.EyeOff)
            Spacer(Modifier.height(14.dp))
            Primary("Refuse and hold $stake tix", enabled = enough, destructive = true) {
                val reasonSent = sent.take(FeedRules.REFUSE_MAX)
                val pictureSent = picture
                close { onRefuse(reasonSent, pictureSent) }
            }
        }
    }
}

/**
 * The app's own floor for a refusal's reason, which the server does not set: enough words for
 * the team to decide by.
 */
private const val REFUSE_MIN_CHARS = 15

/** The usual problems with a review, to tick; a text's own only when the request asked for one. */
private fun refuseProblems(needsChars: Int): List<WireReason> =
    if (needsChars > 0) {
        WireReason.REFUSAL
    } else {
        listOf(WireReason.NO_REVIEW, WireReason.WRONG_SCREENSHOT)
    }
