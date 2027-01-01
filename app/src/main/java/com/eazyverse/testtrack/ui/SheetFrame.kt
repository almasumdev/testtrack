package com.eazyverse.testtrack.ui

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.eazyverse.testtrack.ui.theme.Tt
import mkit.ui.Kit
import mkit.ui.KitBottomInsets
import mkit.ui.KitFootBox
import mkit.ui.KitFootInsets
import mkit.ui.KitFootPadding
import mkit.ui.LocalSheetClose
import mkit.ui.SheetSearch
import mkit.ui.drawBehindSystemBars
import mkit.ui.kitFootRoom
import mkit.ui.rememberKitFoot
import mkit.ui.rememberOwnKeyboard
import mkit.ui.typesHere
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * The frame of every bottom sheet in the app. It is the shared kit's sheet (mkit.ui.KitSheet) with
 * the same numbers, motion and gestures, built beside it because that one has no place for what ours
 * carry: an icon and a line with the title, a lock, and the snacks drawn over it. SheetFlowTest holds
 * the two to the same picture. When the kit has those places, this file goes.
 */

/**
 * One sheet, sized by what is in it: as tall as its content, and a full page once that does not fit,
 * its search takes the focus or its own keyboard comes. It opens once, at its final size ([SheetMotion]),
 * and a height that changes later is eased to ([SheetLayout]). It never shrinks back from a page and never
 * stops half open. Pulled down at the top of its list it follows the finger; past a quarter of its height, or
 * thrown, it closes. The scrim and Back close it too, and X once it is a page. [dismissible] false
 * takes all of them away until it is true again.
 *
 * [overflows] says that there is more in it than shows, [more] that some of it is still under the foot,
 * which then has a line over it. Both are read as state. [end] is the room under
 * the last of it when nothing is pinned at the foot, and [inside] gets the room to keep round itself.
 */
@Composable
internal fun SheetFrame(
    head: SheetHeadWords,
    onDismiss: () -> Unit,
    dismissible: Boolean,
    search: SheetSearch?,
    footer: (@Composable (close: (() -> Unit) -> Unit) -> Unit)?,
    overflows: () -> Boolean,
    more: () -> Boolean,
    end: Dp,
    inside: @Composable (PaddingValues) -> Unit,
) {
    val sheet = rememberSheetState(onDismiss, dismissible)
    val close: (() -> Unit) -> Unit = remember(sheet) { { next -> sheet.close(next) } }
    Dialog(
        onDismissRequest = { sheet.close() },
        properties =
            DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        SheetWindow(Kit.colors.dark)
        // This sheet is a window over the root snack host, so it draws the snacks itself while it is
        // open. Its level says which of several open sheets is the one on top.
        val level = remember { SnackPlace.overlays }
        DisposableEffect(Unit) {
            SnackPlace.overlays++
            onDispose { SnackPlace.overlays-- }
        }
        CompositionLocalProvider(LocalSheetClose provides close) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Scrim(sheet)
                Panel(sheet, head, dismissible, search, footer?.let { foot -> { foot(close) } }, overflows, more, end, inside)
                SnackHost(Modifier.widthIn(max = SheetMaxWidth), sheetLevel = level, foot = { sheet.footHigh })
            }
        }
    }
}

/** Fades in as the sheet slides up and out as it is pulled down. */
@Composable
private fun Scrim(sheet: SheetState) {
    val scrim = Kit.colors.scrim
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val pulled = (sheet.dragY / max(sheet.height, 1f)).coerceIn(0f, 1f)
                drawRect(scrim.copy(alpha = scrim.alpha * (1f - sheet.enter.value) * (1f - pulled)))
            }.pointerInput(sheet) { detectTapGestures(onTap = { sheet.close() }) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Panel(
    sheet: SheetState,
    head: SheetHeadWords,
    dismissible: Boolean,
    search: SheetSearch?,
    footer: (@Composable () -> Unit)?,
    overflows: () -> Boolean,
    more: () -> Boolean,
    end: Dp,
    inside: @Composable (PaddingValues) -> Unit,
) {
    val density = LocalDensity.current
    val statusBars = WindowInsets.statusBars
    val keyboard = rememberOwnKeyboard(always = false)
    val bottom = KitBottomInsets.union(keyboard)
    val foot = rememberKitFoot(shown = footer != null, opening = { sheet.enter.value != 0f }, held = { sheet.closing })
    sheet.flingClose = with(density) { CloseFlingSpeed.toPx() }

    // A page from here on: what is in it does not fit, or a field of its own is typed in.
    LaunchedEffect(overflows) { snapshotFlow { overflows() }.collect { if (it) sheet.page = true } }
    LaunchedEffect(keyboard) { snapshotFlow { keyboard.mine }.collect { if (it) sheet.page = true } }
    // A floating keyboard takes no room, but it is there.
    val view = LocalView.current
    val imeVisible = WindowInsets.isImeVisible
    LaunchedEffect(imeVisible) { if (imeVisible && view.typesHere()) sheet.page = true }
    SheetMotion(sheet, overflows)

    SheetLayout(
        sheet,
        statusBars,
        Modifier
            .testTag(SHEET_TAG)
            .widthIn(max = SheetMaxWidth)
            .fillMaxWidth()
            // Some phones give a new window's focus to the first thing that takes it. That is the sheet
            // itself, so it opens at its top with no field focused.
            .focusTarget()
            .onFocusChanged { keyboard.focusInside = it.hasFocus }
            .graphicsLayer {
                translationY = sheet.dragY + sheet.enter.value * size.height
                val corner = SheetCorner.toPx() * (1f - sheet.full.value)
                shape = RoundedCornerShape(topStart = corner, topEnd = corner)
                clip = true
            }.background(Tt.colors.sheet)
            // The sheet keeps its own taps, so one on a bare part of it does not reach the scrim.
            .pointerInput(Unit) { detectTapGestures { } },
        head = { PanelHead(sheet, head, dismissible, search, statusBars) },
        foot = {
            val line = Tt.colors.sheetLine
            Box(
                Modifier
                    .onSizeChanged { sheet.footHigh = it.height }
                    .drawBehind { if (more()) drawRect(line, size = Size(size.width, 1.dp.toPx())) },
            ) {
                KitFootBox(foot, footer, Modifier.kitFootRoom(keyboard = keyboard).padding(start = Gutter, end = Gutter, top = 8.dp))
            }
        },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .nestedScroll(sheet.connection)
                .windowInsetsPadding(remember(foot, bottom) { KitFootInsets(foot, bottom) }),
        ) {
            inside(
                remember(foot, density, bottom, end) {
                    KitFootPadding(foot, density, Gutter, 0.dp, without = end, with = 8.dp, insets = bottom)
                },
            )
        }
    }
}

/** What stands over the content: the handle, the title and the search. */
@Composable
private fun PanelHead(
    sheet: SheetState,
    head: SheetHeadWords,
    dismissible: Boolean,
    search: SheetSearch?,
    statusBars: WindowInsets,
) {
    Column(Modifier.fillMaxWidth()) {
        // The status bar stays above the page it becomes.
        Spacer(
            Modifier.layout { _, constraints ->
                layout(constraints.maxWidth, (statusBars.getTop(this) * sheet.full.value).roundToInt()) {}
            },
        )
        // The handle and the title: what pulls the sheet down.
        Column(
            Modifier
                .fillMaxWidth()
                .draggable(
                    state = rememberDraggableState { sheet.pull(it) },
                    orientation = Orientation.Vertical,
                    onDragStopped = { sheet.settle(it) },
                ),
        ) {
            Handle(sheet, dismissible)
            SheetHead(head, full = { sheet.full.value }, canClose = dismissible, onClose = { sheet.close() })
        }
        if (search != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = Gutter, end = Gutter, bottom = 10.dp)
                    // The focus alone, for a keyboard that is not on the screen.
                    .onFocusChanged { if (it.hasFocus) sheet.page = true },
            ) {
                mkit.ui.SearchField(search.value, search.onChange, search.placeholder, clearLabel = search.clearLabel)
            }
        }
    }
}

/** 38 by 4 in a room 22 high, both gone once the sheet is a page. TalkBack closes the sheet from it. */
@Composable
private fun Handle(
    sheet: SheetState,
    dismissible: Boolean,
) {
    val label = Kit.strings.close
    Box(
        Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val high = (HandleRoom.toPx() * (1f - sheet.full.value)).roundToInt()
                val bar = measurable.measure(constraints.copy(minHeight = 0, maxHeight = max(high, 0)))
                layout(bar.width, high) { bar.place(0, 0) }
            }.graphicsLayer { alpha = 1f - sheet.full.value }
            .then(
                if (dismissible && !sheet.page) {
                    Modifier.semantics(mergeDescendants = true) {
                        contentDescription = label
                        onClick(label) {
                            sheet.close()
                            true
                        }
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier
                .padding(top = 10.dp)
                .size(width = 38.dp, height = 4.dp)
                .clip(CircleShape)
                .background(Kit.colors.outline),
        )
    }
}

/**
 * The window of a sheet: the whole screen, no dim and no animation of its own, since the sheet draws
 * its scrim and slides itself, and clear bars whose icons suit the theme.
 */
@Composable
private fun SheetWindow(dark: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = view.sheetWindow() ?: return@SideEffect
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0f)
        window.setWindowAnimations(0)
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        window.drawBehindSystemBars()
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

private fun View.sheetWindow(): Window? {
    var parent: Any? = this
    while (parent is View) {
        (parent as? DialogWindowProvider)?.let { return it.window }
        parent = parent.parent
    }
    return null
}

/** The whole sheet, for a test that looks at its size. */
internal const val SHEET_TAG = "sheet"

private val SheetCorner = 22.dp
private val SheetMaxWidth = 560.dp
private val HandleRoom = 22.dp

/** Thrown down faster than this, in dp a second, it closes. */
private val CloseFlingSpeed = 800.dp
