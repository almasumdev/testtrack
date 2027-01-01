package com.eazyverse.testtrack.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mkit.ui.Kit
import mkit.ui.KitMotion
import kotlin.math.max
import kotlin.math.min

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

    /** How high what is pinned at its foot is, in px. A snack stands over that. */
    var footHigh by mutableIntStateOf(0)

    /** It has its final size and starts to slide in. From here on a new height is eased to. */
    var settled = false
    val ease = HeightEase(scope)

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

/**
 * Slides the sheet in once, and grows it to a whole page when it becomes one. It slides in at its final
 * size: nothing of it shows until it has been measured and knows whether it is a page, so all that moves
 * is the slide.
 */
@Composable
internal fun SheetMotion(
    sheet: SheetState,
    overflows: () -> Boolean,
) {
    val motion = Kit.motion
    LaunchedEffect(sheet) {
        while (sheet.height == 0f) withFrameNanos { }
        // A frame for what its content only knows once it is laid out, such as words that are cut.
        withFrameNanos { }
        if (overflows()) sheet.page = true
        snapshotFlow { !sheet.page || sheet.full.value == 1f }.first { it }
        sheet.settled = true
        sheet.opened = true
        sheet.enter.animateTo(0f, tween(motion.pageMs, easing = motion.decelerate))
    }
    val page = sheet.page
    LaunchedEffect(sheet, page) {
        val to = if (page) 1f else 0f
        if (sheet.settled) sheet.full.animateTo(to, motion.sizeSpec(0.001f)) else sheet.full.snapTo(to)
    }
}
