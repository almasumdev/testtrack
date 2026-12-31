package com.eazyverse.testtrack.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleHelp
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.TextStyles.HintStyle
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.GroupAddresses

/*
 * How to add the testers group, full screen, the one how-to every page opens: the address again,
 * then each step in Play Console with a picture of where to tap. A picture zooms where it is, see
 * [ZoomableImage].
 */

/** One step of adding the testers group in Play Console, and its picture. */
internal class PlayStep(
    @param:StringRes private val textRes: Int,
    @param:DrawableRes val picture: Int,
) {
    val text: String get() = tr(textRes)
}

/** The four steps, in order. The pictures keep these names when they are replaced. */
internal val PlaySteps =
    listOf(
        PlayStep(R.string.sys_howto_step_open, R.drawable.play_step1),
        PlayStep(R.string.sys_howto_step_track, R.drawable.play_step2),
        PlayStep(R.string.sys_howto_step_paste, R.drawable.play_step3),
        PlayStep(R.string.sys_howto_step_rollout, R.drawable.play_step4),
    )

/** "How to add it", the way to the steps under a [SeatAddressRow]. It opens them itself. */
@Composable
internal fun GroupHowToLink() {
    var open by rememberSaveable { mutableStateOf(false) }
    InlineAction(
        tr(R.string.apps_how_to_add),
        // Its own padding comes off at the start, so its icon lines up with the address.
        Modifier.offset(x = (-8).dp),
        leading = Lucide.CircleHelp,
        trailing = Lucide.ChevronRight.mirrored(),
    ) { open = true }
    if (open) GroupHowToDialog(onDismiss = { open = false })
}

/** The address and the steps. */
@Composable
internal fun GroupHowToDialog(
    onDismiss: () -> Unit,
    /** Whose address heads the steps. */
    group: String = GroupAddresses.current,
) {
    val t = Tt.colors
    // The zoom hint sits under the first picture until a picture is zoomed once.
    var hintSeen by rememberSaveable { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        DialogSystemBars(t.isDark)
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().background(t.bg).safeDrawingPadding()) {
            PageBar(tr(R.string.sys_howto_title), onDismiss, close = true)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(start = Gutter, end = Gutter, top = 8.dp, bottom = 20.dp),
            ) {
                SeatAddressRow(group = group)
                PlaySteps.forEachIndexed { index, step ->
                    Spacer(Modifier.height(if (index == 0) 20.dp else 24.dp))
                    StepRow(index + 1, step.text, now = true, minHeight = 32.dp)
                    Spacer(Modifier.height(10.dp))
                    StepPicture(step) { hintSeen = true }
                    if (index == 0 && !hintSeen) {
                        Spacer(Modifier.height(8.dp))
                        Text(tr(R.string.sys_howto_zoom), style = HintStyle, color = t.text3)
                    }
                }
            }
        }
    }
}

/**
 * Makes this dialog's own window an edge-to-edge page like the rest of the app: no dim, clear bars,
 * and bar icons in the ink the theme needs. A dialog window is not the activity's, so the
 * [TestTrackTheme] flags do not reach it. Call it inside the Dialog content.
 */
@Composable
internal fun DialogSystemBars(dark: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        window.setDimAmount(0f)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

/** A step's picture across the page at its own shape. It zooms in place; [onZoomed] on the first zoom. */
@Composable
private fun StepPicture(
    step: PlayStep,
    onZoomed: () -> Unit,
) {
    val t = Tt.colors
    val painter = painterResource(step.picture)
    val size = painter.intrinsicSize
    val ratio = if (size.isSpecified && size.height > 0f) size.width / size.height else 16f / 10f
    val shape = RoundedCornerShape(12.dp)
    ZoomableImage(
        painter,
        step.text,
        Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(shape)
            .border(1.dp, t.glassBorder, shape),
        onZoomed = onZoomed,
    )
}
