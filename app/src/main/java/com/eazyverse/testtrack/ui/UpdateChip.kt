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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.composables.icons.lucide.CircleArrowDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCw
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import kotlinx.coroutines.delay

/**
 * An optional update, as the app offers it: the header's icon and, while it exists, the last
 * row of Support on the You page. Both read this one value, so they never disagree.
 *
 * Nothing starts by itself. [State.AVAILABLE] downloads in the background when tapped;
 * [State.DOWNLOADING] is a spinner; [State.READY] is the Restart icon, and tapping it asks before
 * restarting. The one thing that opens by itself is that question, once, after a download the person
 * started ([opensRestartDialog]). A forced update is not this: it is the full screen in
 * [ForceUpdateScreen].
 */
class UpdateOffer(
    val state: State,
    /** The version waiting, when it is known for certain; null reads "Update available". */
    val version: String? = null,
    /** How far the download is, 0 to 1, or -1 before Play says how big it is. */
    val progress: Float = -1f,
    /** The person started this download in this session and has not been asked to restart yet. */
    val autoAsk: Boolean = false,
    /** The restart dialog came up, by itself or from a tap. */
    val onAsked: () -> Unit = {},
    /** Download, restart (once confirmed), or nothing while downloading. */
    val onTap: () -> Unit = {},
) {
    enum class State { AVAILABLE, DOWNLOADING, READY }

    internal fun withTap(tap: () -> Unit) = UpdateOffer(state, version, progress, autoAsk, onAsked, tap)
}

/** The offer on show, for the header and the row on the You page. */
val LocalUpdateOffer = compositionLocalOf<UpdateOffer?> { null }

/** What the restart dialog and the main screen tell each other. */
class RestartDialogState {
    /**
     * The main screen has something that asks for an answer drawn inside its own window (the Add
     * menu), which window focus cannot see.
     */
    var covered by mutableStateOf(false)

    /** The restart dialog is open. */
    var open by mutableStateOf(false)
}

val LocalRestartDialog = staticCompositionLocalOf { RestartDialogState() }

/** The page must be clear this long, so the dialog never slips in between one sheet and the next. */
private const val CLEAR_MS = 300L

/**
 * Whether the restart dialog opens by itself now: only for a finished download the person started,
 * not yet asked about, on the main screen with nothing on top. While false it only waits, and is
 * decided again whenever one of these changes. A forced update has no offer, so it never gets here.
 */
internal fun opensRestartDialog(
    started: Boolean,
    downloaded: Boolean,
    asked: Boolean,
    onMainScreen: Boolean,
    nothingOnTop: Boolean,
): Boolean = started && downloaded && !asked && onMainScreen && nothingOnTop

/**
 * Hosts the restart dialog and hands the screens an offer whose Restart asks first. There is one of
 * these, over the whole nav host, so the header and the You page share one dialog.
 *
 * The dialog opens by itself once per download ([opensRestartDialog]); [mayAsk] says the app is on
 * its main screen, where the download was started. A dialog, sheet or focusable menu is its own
 * window, and Play's screens and Android's prompts cover the activity, so the page is not focused or
 * not resumed while one is up. After it was shown, by itself or from a tap, only the header's icon or
 * the row on the You page opens it again.
 */
@Composable
fun ProvideUpdateOffer(
    offer: UpdateOffer?,
    mayAsk: Boolean = true,
    content: @Composable () -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val ready = offer?.state == UpdateOffer.State.READY
    val state = remember { RestartDialogState() }
    val resumed =
        LocalLifecycleOwner.current.lifecycle
            .currentStateAsState()
            .value
            .isAtLeast(Lifecycle.State.RESUMED)
    val focused = LocalWindowInfo.current.isWindowFocused
    val opens =
        opensRestartDialog(
            started = offer?.autoAsk == true,
            downloaded = ready,
            asked = asked,
            onMainScreen = mayAsk,
            nothingOnTop = resumed && focused && !state.covered,
        )
    val ask = {
        asked = true
        asking = true
        offer?.onAsked?.invoke()
    }
    // Only a new download is asked about again.
    LaunchedEffect(ready) { if (!ready) asked = false }
    LaunchedEffect(opens) {
        if (opens) {
            delay(CLEAR_MS)
            ask()
        }
    }
    SideEffect { state.open = asking && ready }
    val shown = if (ready) offer.withTap { ask() } else offer
    CompositionLocalProvider(LocalUpdateOffer provides shown, LocalRestartDialog provides state) { content() }
    if (asking && ready) {
        Ask(
            title = tr(R.string.apps_update_ask_title),
            body =
                tr(
                    R.string.common_join_sentences,
                    offer.version?.let { tr(R.string.apps_update_version_ready, it) } ?: tr(R.string.apps_update_ready),
                    tr(R.string.apps_update_restarts),
                ),
            confirm = tr(R.string.apps_update_restart),
            dismiss = tr(R.string.apps_update_later),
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
            RoundButton(tr(R.string.apps_update_restart_to), onClick = offer.onTap) {
                Icon(Lucide.RotateCw, tr(R.string.apps_update_restart_to), Modifier.size(20.dp), tint = t.leafAccent)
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
                    Text(tr(R.string.apps_update_downloading), style = MaterialTheme.typography.labelMedium, color = t.text2)
                    Spacer(Modifier.width(8.dp))
                }
                RoundButton(tr(R.string.apps_update_downloading_label), onClick = { saying = true }) {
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
                RoundButton(tr(R.string.apps_update_app), onClick = offer.onTap) {
                    Icon(Lucide.CircleArrowDown, tr(R.string.apps_update_available), Modifier.size(20.dp), tint = t.text3)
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
