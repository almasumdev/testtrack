package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr

/** Both app tiles and Run updates recover the same saved visit without losing either proof path. */
@Composable
internal fun CrewScreenshotChoice(
    app: CrewApp,
    actions: CrewActions,
    onDismiss: () -> Unit,
) {
    Ask(
        title = tr(R.string.run_choice_title),
        body = tr(R.string.run_choice_body),
        confirm = tr(R.string.run_choice_retake),
        onConfirm = {
            onDismiss()
            actions.onOpen(app)
        },
        onDismiss = onDismiss,
        alt = tr(R.string.run_choice_use_saved),
        onAlt = {
            onDismiss()
            actions.onPickPicture(app)
        },
    )
}
