package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.CloudUpload
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.NightMain
import com.eazyverse.testtrack.domain.NightStep
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * The main button of the card about tonight and the reason over it, as [Night] decided them: one
 * piece for the Run tab and a crew's page. Feedback's own button is in the card's foot, see
 * [FeedbackAsk].
 */

/** Why the tests can't run yet, and what the button under it says. */
private class StepWords(
    val icon: ImageVector,
    val title: String,
    val line: String?,
    val button: String,
    val buttonIcon: ImageVector? = null,
    val warn: Boolean = false,
)

private val ReasonTitle = tileStyle(15f, 20f, FontWeight.SemiBold)
private val ReasonLine = tileStyle(13.5f, 19f, FontWeight.Normal)

/** The card about tonight: [content] inside its padding, and a [foot] that reaches its edges. */
@Composable
internal fun FootedCard(
    foot: (@Composable () -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) = CrewCard(padding = PaddingValues(0.dp)) {
    Column(Modifier.fillMaxWidth().padding(16.dp), content = content)
    foot?.invoke()
}

/**
 * The step's button, with the reason over it where tonight's tests can't simply run. Draws nothing
 * once nothing is owed, and only what is on its way while the foot has the main button.
 */
@Composable
internal fun NightStepAction(
    night: Night,
    runs: List<Crew>,
    actions: CrewActions,
    /** The words of the button that opens what is ready. */
    runLabel: String,
    runIcon: ImageVector? = null,
    onRun: () -> Unit,
) {
    val step = night.step
    var installs by rememberSaveable { mutableStateOf(false) }
    var updates by rememberSaveable { mutableStateOf(false) }
    when (step.main) {
        NightMain.DONE -> Unit
        NightMain.RUN -> {
            Spacer(Modifier.height(16.dp))
            Primary(runLabel, mark = runIcon?.let { rememberVectorPainter(it) }, onClick = onRun)
        }
        NightMain.FEEDBACK -> step.going?.let { Reason(sendingWords(it, step.goingCount)) }
        else -> {
            val words = wordsOf(step, night.apps)
            val busy = step.main == NightMain.SENDING || step.main == NightMain.SENDING_FEEDBACK
            Reason(words)
            Spacer(Modifier.height(12.dp))
            Primary(
                words.button,
                busy = busy,
                busyKeepsFill = true,
                mark = words.buttonIcon?.let { rememberVectorPainter(it) },
            ) {
                when (step.main) {
                    NightMain.PICTURES -> onRun()
                    NightMain.INSTALL -> installs = true
                    NightMain.UPDATE -> updates = true
                    NightMain.PLAY_COPY -> {
                        // One app goes to its page at once; the sheet is for telling several apart.
                        val seat = night.apps.singleOrNull()?.let { app -> runs.flatMap { it.seats }.firstOrNull { it.id == app.id } }
                        if (seat != null) actions.onInstall(seat) else installs = true
                    }
                    NightMain.SEND_AGAIN -> actions.onRetryPictures()
                    else -> Unit
                }
            }
        }
    }
    if (installs) CrewRunInstallsSheet(installsOf(runs, actions), runs, actions) { installs = false }
    if (updates) {
        val apps = night.apps.takeIf { step.main == NightMain.UPDATE }.orEmpty()
        CrewRunAttentionSheet(CrewRunAttention(apps), runs, actions, onOpenCrew = {}) { updates = false }
    }
}

/** What tonight still needs from Google Play: the apps not here, and those here from somewhere else. */
internal fun installsOf(
    runs: List<Crew>,
    actions: CrewActions,
): List<CrewApp> =
    tonightIn(runs).filter { !actions.isInstalled(it.packageName) || actions.sideloaded(it.packageName) }.distinctBy { it.id }

@Composable
private fun Reason(words: StepWords) {
    val t = Tt.colors
    val ink = if (words.warn) t.warn else t.text
    Spacer(Modifier.height(16.dp))
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        IconLine(words.icon, ink, AnnotatedString(words.title), ReasonTitle, ink, iconSize = 16.dp, gap = 7.dp)
        if (words.line != null) Text(words.line, Modifier.padding(top = 2.dp), style = ReasonLine, color = t.text2)
    }
}

private fun wordsOf(
    step: NightStep,
    apps: List<CrewApp>,
): StepWords {
    val count = step.ids.size
    return when (step.main) {
        NightMain.INSTALL ->
            StepWords(
                Lucide.Download,
                trn(R.plurals.crew_missing_installs, count),
                when {
                    step.thenAsks > 0 -> trn(R.plurals.night_install_then_ask, step.thenAsks)
                    step.thenRuns > 1 -> trn(R.plurals.night_install_then_run, count, step.thenRuns)
                    step.thenRuns == 1 -> tr(R.string.night_install_then_test)
                    else -> null
                },
                trn(R.plurals.night_install_button, count),
                Lucide.Download,
            )
        NightMain.UPDATE ->
            StepWords(
                Lucide.RefreshCw,
                trn(R.plurals.run_attention_update, count),
                trn(R.plurals.night_update_why, count),
                trn(R.plurals.night_update_button, count),
                Lucide.RefreshCw,
                warn = true,
            )
        NightMain.PLAY_COPY ->
            StepWords(
                Lucide.Download,
                apps.singleOrNull()?.let { tr(R.string.night_play_one, it.label) } ?: trn(R.plurals.night_play, count),
                tr(R.string.night_play_why),
                tr(R.string.night_play_button),
                Lucide.Download,
                warn = true,
            )
        NightMain.PICTURES ->
            StepWords(
                Lucide.Image,
                trn(R.plurals.night_picture, count),
                tr(R.string.night_picture_why),
                trn(R.plurals.night_picture_button, count),
                Lucide.Camera,
                warn = true,
            )
        NightMain.SEND_AGAIN ->
            StepWords(
                Lucide.CloudOff,
                trn(R.plurals.night_unsent, count),
                trn(R.plurals.night_unsent_why, count),
                tr(R.string.night_unsent_button),
                Lucide.RefreshCw,
                warn = true,
            )
        else -> sendingWords(step.main, count)
    }
}

/** What is on its way: nothing to do for it. */
private fun sendingWords(
    what: NightMain,
    count: Int,
): StepWords {
    val feedback = what == NightMain.SENDING_FEEDBACK
    return StepWords(
        Lucide.CloudUpload,
        tr(if (feedback) R.string.night_feedback_going else R.string.night_sending),
        if (feedback) tr(R.string.night_feedback_going_why) else trn(R.plurals.night_sending_why, count),
        trn(R.plurals.night_sending_button, count),
    )
}
