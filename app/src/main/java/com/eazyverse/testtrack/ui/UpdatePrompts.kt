package com.eazyverse.testtrack.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.exchangeBackground

/**
 * The blocked tier: a non-dismissible full-screen gate. Back is swallowed and stray taps can't reach
 * the UI behind it, so the only way forward is to update. Fails safe: the caller only shows this
 * when Play actually has an installable update, so it can never be a dead end.
 */
@Composable
fun ForceUpdateScreen(
    downloaded: Boolean,
    canDownloadInApp: Boolean,
    onUpdate: () -> Unit,
    onRestart: () -> Unit,
    onOpenStore: () -> Unit,
) {
    BackHandler(enabled = true) { /* non-dismissible */ }
    var starting by remember { mutableStateOf(false) }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .exchangeBackground()
                .pointerInput(Unit) { detectTapGestures { } }
                .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The robot in its hard hat with the gears turning: something is being put right.
            RobotHolding(Prop.Gears, size = 140.dp, description = tr(R.string.apps_update_needed))
            Text(
                text = tr(R.string.apps_update_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 20.dp),
            )
            Text(
                text = tr(R.string.apps_update_body),
                style = MaterialTheme.typography.bodyMedium,
                color = Tt.colors.text2,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp),
            )
            Spacer(Modifier.height(24.dp))
            when {
                downloaded -> Primary(tr(R.string.apps_update_restart_now), onClick = onRestart)
                !canDownloadInApp -> Primary(tr(R.string.apps_update_open_store), onClick = onOpenStore)
                starting -> Primary(tr(R.string.apps_update_starting), busy = true, busyKeepsFill = true) {}
                else ->
                    Primary(tr(R.string.apps_update_button)) {
                        starting = true
                        onUpdate()
                    }
            }
        }
    }
}
