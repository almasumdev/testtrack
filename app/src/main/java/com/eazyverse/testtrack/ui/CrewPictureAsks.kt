package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.findActivity

/*
 * What a night's round asks before it starts, now that each visit counts with its picture:
 * Android's screen-share yes, every night.
 */

@Composable
internal fun CrewPictureAsks(vm: CrewViewModel) {
    val activity = LocalContext.current.findActivity()
    val pictures = vm.pictures

    // Android's own question comes after ours. A no leaves everything as it was.
    val askCapture =
        rememberCaptureConsent(
            onGranted = { code, data -> pictures.start(activity, code, data) },
            onRefused = { pictures.skip() },
        )

    // A round that arrives with the explainer already hidden goes straight to Android's own ask.
    // Keyed on the round only: ticking the box on an open dialog must not ask a second time.
    LaunchedEffect(pictures.waitingFor) {
        if (pictures.explainerHidden && pictures.waitingFor != null) askCapture()
    }

    if (!pictures.explainerHidden) {
        pictures.waitingFor?.let {
            var hide by remember { mutableStateOf(false) }
            Ask(
                title = tr(R.string.run_asks_title),
                icon = Lucide.Camera,
                body = trn(R.plurals.run_asks_body, CrewRules.OPEN_SECONDS),
                confirm = tr(R.string.run_asks_start),
                dismiss = tr(R.string.run_asks_not_now),
                onConfirm = {
                    if (hide) pictures.hideExplainer()
                    askCapture()
                },
                onDismiss = { pictures.skip() },
            ) {
                AskCheck(tr(R.string.run_asks_dont_show), hide) { hide = it }
            }
        }
    }
}
