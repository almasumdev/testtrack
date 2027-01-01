package com.eazyverse.testtrack.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mkit.ui.Kit
import mkit.ui.KitMotion
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Let go past this part of the sheet's height, it closes. */
private const val CLOSE_FRACTION = 0.25f

/** What the gestures and the motion of one open sheet share. The numbers are the kit's sheet's. */
@Stable
internal class SheetState(
    private val scope: CoroutineScope,
    private val dismiss: State<() -> Unit>,
    private val canClose: State<Boolean>,
    page: MutableState<Boolean>,
    opened: MutableState<Boolean>,
) {
    /** It needed the whole screen once and keeps it. Outlives a turn of the phone. */
    var page by page

    /** It has slid in, so a turn of the phone does not slide it in again. */
    var opened by opened

    /** 1 is under the screen, 0 in place. */
    val enter = Animatable(if (this.opened) 0f else 1f)

    /** 0 is a sheet, 1 a whole page. */
    val full = Animatable(if (this.page) 1f else 0f)

    /** How far the finger has pulled it down, in px. */
    var dragY by mutableFloatStateOf(0f)

    /** Its height as last measured, and what that was as a short sheet, in px. */
    var height = 0f
    var natural = 0

    var flingClose = 2000f
    var motion = KitMotion()

    /** The close under way. A new one, or a lock, takes its place and the old one tells nobody. */
    private var closer: Any? = null
    val closing get() = closer != null
    private var job: Job? = null

    fun pull(delta: Float) {
        if (closing || !canClose.value) return
        job?.cancel()
        dragY = (dragY + delta).coerceAtLeast(0f)
    }

    /** The finger is up: far enough or thrown closes it, else it springs back. */
    fun settle(velocity: Float) {
        if (closing) return
        if (canClose.value && (dragY > height * CLOSE_FRACTION || velocity > flingClose)) close() else back()
    }

    private fun back() {
        if (dragY <= 0f) return
        job?.cancel()
        job =
            scope.launch {
                animate(dragY, 0f, 0f, spring(dampingRatio = 0.9f, stiffness = 400f, visibilityThreshold = 0.5f)) { value, _ ->
                    dragY =
                        value
                }
                dragY = 0f
            }
    }

    /**
     * Slides it away, then tells the caller, then runs [then]. The first call wins. A locked sheet is
     * not closed from inside either: a button still on screen from before the lock must not remove it.
     */
    fun close(then: () -> Unit = {}) {
        if (closing || !canClose.value) return
        val mine = Any()
        closer = mine
        job?.cancel()
        job =
            scope.launch {
                try {
                    animate(dragY, max(height, 1f), 0f, tween(motion.swapMs, easing = motion.accelerate)) { value, _ -> dragY = value }
                } finally {
                    if (closer === mine) {
                        withContext(NonCancellable) {
                            dismiss.value()
                            then()
                        }
                    }
                }
            }
    }

    /** The lock came on: a sheet on its way down, or held by a finger, comes back. */
    fun hold() {
        closer = null
        job?.cancel()
        back()
    }

    /** Pulled at the top of the list it moves the sheet; thrown down from there it closes it. */
    val connection =
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (closing || source != NestedScrollSource.UserInput || available.y >= 0f || dragY <= 0f) return Offset.Zero
                // Pushed back up while it is pulled down: the sheet goes back first.
                val used = min(-available.y, dragY)
                job?.cancel()
                dragY -= used
                return Offset(0f, -used)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (closing || !canClose.value || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                job?.cancel()
                dragY += available.y
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (closing || dragY <= 0f) return Velocity.Zero
                settle(available.y)
                return available
            }

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity {
                if (closing || !canClose.value || consumed.y != 0f || available.y <= flingClose) return Velocity.Zero
                close()
                return available
            }
        }
}

@Composable
internal fun rememberSheetState(
    onDismiss: () -> Unit,
    dismissible: Boolean,
): SheetState {
    val scope = rememberCoroutineScope()
    val dismiss = rememberUpdatedState(onDismiss)
    val canClose = rememberUpdatedState(dismissible)
    val page = rememberSaveable { mutableStateOf(false) }
    val opened = rememberSaveable { mutableStateOf(false) }
    val sheet = remember { SheetState(scope, dismiss, canClose, page, opened) }
    val motion = Kit.motion
    SideEffect { sheet.motion = motion }
    LaunchedEffect(dismissible) { if (!dismissible) sheet.hold() }
    return sheet
}

/** Slides the sheet in once, and grows it to a whole page when it becomes one. */
@Composable
internal fun SheetMotion(sheet: SheetState) {
    val motion = Kit.motion
    LaunchedEffect(sheet) {
        sheet.opened = true
        sheet.enter.animateTo(0f, tween(motion.pageMs, easing = motion.decelerate))
    }
    val page = sheet.page
    LaunchedEffect(sheet, page) { sheet.full.animateTo(if (page) 1f else 0f, motion.sizeSpec(0.001f)) }
}

/**
 * As tall as what is in it, up to the room under the status bar; as a page it grows from there to the
 * whole window. Read as it is measured, so a frame of the growth composes nothing.
 */
internal fun Modifier.sheetSize(
    sheet: SheetState,
    statusBars: WindowInsets,
): Modifier =
    layout { measurable, constraints ->
        val grown = sheet.full.value
        val window = constraints.maxHeight
        val cap = (window - statusBars.getTop(this)).coerceAtLeast(0)
        val placeable =
            if (!sheet.page && grown == 0f) {
                measurable.measure(constraints.copy(minHeight = 0, maxHeight = cap)).also { sheet.natural = it.height }
            } else {
                val natural = if (sheet.natural > 0) min(sheet.natural, window) else cap
                val high = (natural + (window - natural) * grown).roundToInt().coerceIn(0, window)
                measurable.measure(constraints.copy(minHeight = high, maxHeight = high))
            }
        sheet.height = placeable.height.toFloat()
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
