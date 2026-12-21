package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleArrowDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCw
import com.eazyverse.testtrack.ui.theme.Tt
import kotlinx.coroutines.delay

/**
 * An optional update, as the app offers it: the header's icon and, while it exists, the last
 * row of Support in Settings. Both read this one value, so they never disagree.
 *
 * Nothing starts or opens by itself. [State.AVAILABLE] downloads in the background when tapped;
 * [State.DOWNLOADING] is a spinner; [State.READY] is the Restart icon, and tapping it asks before
 * restarting. A forced update is not this: it is the full screen in [ForceUpdateScreen].
 */
class UpdateOffer(
    val state: State,
    /** The version waiting, when it is known for certain; null reads "Update available". */
    val version: String? = null,
    /** How far the download is, 0 to 1, or -1 before Play says how big it is. */
    val progress: Float = -1f,
    /** The download landed after a tap in this session, so the restart dialog may open by itself. */
    val autoAsk: Boolean = false,
    /** Download, restart (once confirmed), or nothing while downloading. */
    val onTap: () -> Unit = {},
) {
    enum class State { AVAILABLE, DOWNLOADING, READY }

    internal fun withTap(tap: () -> Unit) = UpdateOffer(state, version, progress, autoAsk, tap)
}

/** The offer on show, for the header and the row in Settings. */
val LocalUpdateOffer = compositionLocalOf<UpdateOffer?> { null }

/**
 * Hosts the restart dialog and hands the screens an offer whose Restart asks first. There is one of
 * these, over the whole nav host, so the header and Settings share one dialog.
 *
 * The dialog opens by itself once, when a download started from here lands and [mayAsk]: the app is on
 * its main screen or in Settings, where the download was started. On any other page it waits. After
 * Later it is only the header's icon or the row in Settings that opens it again.
 */
@Composable
fun ProvideUpdateOffer(
    offer: UpdateOffer?,
    /** Told whether the restart dialog is up, so the shell does not open another dialog over it. */
    onAsking: (Boolean) -> Unit = {},
    mayAsk: Boolean = true,
    content: @Composable () -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val ready = offer?.state == UpdateOffer.State.READY
    val auto = ready && offer.autoAsk
    LaunchedEffect(asking && ready) { onAsking(asking && ready) }
    LaunchedEffect(ready, auto, mayAsk) {
        if (!ready) {
            asked = false
        } else if (auto && mayAsk && !asked) {
            asked = true
            asking = true
        }
    }
    val shown = if (ready) offer.withTap { asking = true } else offer
    CompositionLocalProvider(LocalUpdateOffer provides shown) { content() }
    if (asking && ready) {
        Ask(
            title = "Restart to update?",
            body =
                (offer.version?.let { "Version $it is ready. " } ?: "The update is ready. ") +
                    "TestTrack restarts in a few seconds.",
            confirm = "Restart",
            dismiss = "Later",
            onConfirm = {
                asking = false
                offer.onTap()
            },
            onDismiss = { asking = false },
        )
    }
}

/** The header's icon: download, a spinner while it downloads, then Restart. */
@Composable
internal fun UpdateChip(offer: UpdateOffer) {
    val t = Tt.colors
    when (offer.state) {
        UpdateOffer.State.READY ->
            // Icon only: the words are for screen readers, and the blue says something is waiting.
            RoundButton("Restart to update", onClick = offer.onTap) {
                Icon(Lucide.RotateCw, "Restart to update", Modifier.size(20.dp), tint = t.leafAccent)
            }
        UpdateOffer.State.DOWNLOADING -> {
            // A second tap says it is already under way rather than asking Play again.
            var saying by remember { mutableStateOf(false) }
            LaunchedEffect(saying) {
                if (saying) {
                    delay(2_000)
                    saying = false
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (saying) {
                    Text("Downloading", style = MaterialTheme.typography.labelMedium, color = t.text2)
                    Spacer(Modifier.width(8.dp))
                }
                RoundButton("Update downloading", onClick = { saying = true }) {
                    if (offer.progress >= 0f) {
                        CircularProgressIndicator(
                            progress = { offer.progress },
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = t.accent,
                            trackColor = t.glass2,
                        )
                    } else {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = t.accent, trackColor = t.glass2)
                    }
                }
            }
        }
        UpdateOffer.State.AVAILABLE ->
            // A plain round button with a blue dot: there is something new, and nothing is asked of you.
            Box {
                RoundButton("Update TestTrack", onClick = offer.onTap) {
                    Icon(Lucide.CircleArrowDown, "Update available", Modifier.size(20.dp), tint = t.text3)
                }
                // On the edge of the icon's own circle, inside the 48dp it is touched by.
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-12).dp, y = 12.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(t.leafAccent)
                        .border(2.dp, t.bg, CircleShape),
                )
            }
    }
}

@Composable
private fun RoundButton(
    label: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    // 40 to look at, 48 to touch: the extra 4 on each side is the gap the header leaves around it.
    // No fill, so the icon sits straight on the bar.
    Box(
        Modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}
