package com.eazyverse.testtrack.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.eazyverse.testtrack.domain.OneAtATime

/*
 * The system screens a page hands over to and gets an answer back from: the photo picker, the
 * phone's own lock, and the ask to record the screen.
 */

/**
 * The system photo picker, images only. Answers what a tap does: open the picker. [onPicked] gets
 * the picture, or null when the reader backs out without one.
 */
@Composable
internal fun rememberImagePicker(onPicked: (Uri?) -> Unit): () -> Unit {
    val picked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> picked(uri) }
    return remember(launcher) { { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }
}

/**
 * The phone's own lock, as a screen over the page. Answers what shows it: launch the screen given.
 * [onAnswer] gets whether it was passed, also when the page was made again meanwhile, such as by a
 * rotation; a phone that can't show it answers no.
 */
@Composable
internal fun rememberPhoneLock(onAnswer: (Boolean) -> Unit): (Intent) -> Unit {
    val answer by rememberUpdatedState(onAnswer)
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            answer(it.resultCode == Activity.RESULT_OK)
        }
    return remember(launcher) {
        { screen ->
            try {
                launcher.launch(screen)
            } catch (_: ActivityNotFoundException) {
                answer(false)
            }
        }
    }
}

/**
 * Android's ask to record the whole screen. Answers what a tap does: show the ask. [onGranted] gets
 * the result code and data the capture service starts from; [onRefused] runs when the reader says
 * no or backs out. An ask already showing is not started again: a second launch would cancel the
 * first and read as a no.
 */
@Composable
internal fun rememberCaptureConsent(
    onGranted: (resultCode: Int, data: Intent) -> Unit,
    onRefused: () -> Unit = {},
): () -> Unit {
    val context = LocalContext.current
    val granted by rememberUpdatedState(onGranted)
    val refused by rememberUpdatedState(onRefused)
    val gate = remember { OneAtATime() }
    val consent =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            gate.end()
            val data = result.data
            if (result.resultCode == Activity.RESULT_OK && data != null) granted(result.resultCode, data) else refused()
        }
    return remember(consent, context) { { if (gate.begin()) consent.launch(wholeScreenCapture(context)) } }
}
