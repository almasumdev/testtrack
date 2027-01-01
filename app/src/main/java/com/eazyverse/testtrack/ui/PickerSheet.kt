package com.eazyverse.testtrack.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import mkit.ui.Kit
import mkit.ui.KitIcons
import mkit.ui.LocalSheetClose
import mkit.ui.SheetSearch

/**
 * The one bottom sheet of the app, for anything that is not a long list ([PickerListSheet] is). It is
 * as tall as [content] and opens all the way. When that does not fit, its search or a field of its own
 * is typed in, it becomes a whole page and stays one. See [SheetFrame] for how it moves and closes.
 *
 * The sheet scrolls [content] itself, so a caller brings no scroll of its own; [scroll] is for one that
 * has to move it. The main button of a
 * sheet goes in [footer], which stays under the content while that scrolls. [search] is for more than
 * twelve choices. [leading] stands before the title, such as the app the sheet is about.
 * [titleLiveRegion] makes a screen reader read the title again when it changes. [dismissible] false
 * holds the sheet open: no pull, no tap outside, no Back, no X. The caller says when to let go.
 *
 * [content] and [footer] get `close`, which slides the sheet away, tells [onDismiss] and then runs what
 * it is given.
 *
 * [tall], [full], [skipHalf], [fitMax], [containerColor], [topLine], [handleGap] and [headerGap] are
 * from the sheet before this one and do nothing: every sheet has one size rule and one look now. They
 * are here only until the branches that still pass them are in.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun PickerSheet(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    subtitleSingleLine: Boolean = false,
    tall: Boolean = false,
    full: Boolean = false,
    skipHalf: Boolean = true,
    fitMax: Float? = null,
    leading: (@Composable () -> Unit)? = null,
    containerColor: Color = Color.Unspecified,
    topLine: Color? = null,
    handleGap: Dp = 0.dp,
    headerGap: Dp = 0.dp,
    titleLiveRegion: Boolean = false,
    dismissible: Boolean = true,
    scroll: ScrollState = rememberScrollState(),
    search: SheetSearch? = null,
    footer: (@Composable (close: (() -> Unit) -> Unit) -> Unit)? = null,
    content: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit,
) {
    SheetFrame(
        head = SheetHeadWords(title, subtitle, subtitleSingleLine, leading, titleLiveRegion),
        onDismiss = onDismiss,
        dismissible = dismissible,
        search = search,
        footer = footer,
        overflows = remember(scroll) { { scroll.overflows } },
        more = remember(scroll) { { scroll.overflows && scroll.canScrollForward } },
        // Each caller has its own room under the last of its content.
        end = 0.dp,
    ) { padding ->
        val close = LocalSheetClose.current
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(scroll)
                .endless()
                .padding(padding),
        ) { content(close) }
    }
}

/**
 * The same sheet around a long list: [rows] go in a lazy list, [gap] apart. The search, when there is
 * one, stays over it.
 */
@Composable
internal fun PickerListSheet(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    search: SheetSearch? = null,
    footer: (@Composable (close: (() -> Unit) -> Unit) -> Unit)? = null,
    gap: Dp = 8.dp,
    rows: LazyListScope.(close: (() -> Unit) -> Unit) -> Unit,
) {
    val list = rememberLazyListState()
    SheetFrame(
        head = SheetHeadWords(title, subtitle, leading = leading),
        onDismiss = onDismiss,
        dismissible = true,
        search = search,
        footer = footer,
        overflows = remember(list) { { list.canScrollForward || list.canScrollBackward } },
        more = remember(list) { { list.canScrollForward } },
        end = 24.dp,
    ) { padding ->
        val close = LocalSheetClose.current
        LazyColumn(
            Modifier.fillMaxWidth(),
            state = list,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(gap),
        ) { rows(close) }
    }
}

/** More choices than this get a search over them. */
internal const val SEARCH_OVER = 12

/** The mark of the chosen one in a sheet, the same as the kit's PickerRow has. */
@Composable
internal fun PickedMark(said: String?) =
    Box(Modifier.size(22.dp).background(Kit.colors.primary, CircleShape), contentAlignment = Alignment.Center) {
        Icon(KitIcons.check, said, Modifier.size(16.dp), tint = Kit.colors.onPrimary)
    }

/** What a search that finds nothing says in place of the rows. */
@Composable
internal fun NothingFound(text: String) =
    Text(
        text,
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 16.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = Tt.colors.text3,
    )

/** The search of a sheet, with the clear button's spoken name. */
@Composable
internal fun sheetSearch(
    typed: String,
    onType: (String) -> Unit,
    hint: String,
) = SheetSearch(typed, onType, hint, tr(R.string.chat_clear_search))

/** Its end is not known before the first measure, and says "endless" until then. */
private val ScrollState.overflows get() = maxValue in 1 until Int.MAX_VALUE

/**
 * A scroll or a lazy list inside a scroll has no height to end at and stops the app. A caller that
 * still brings its own gets a very tall one here instead, so all of it shows and the sheet scrolls it.
 */
private fun Modifier.endless() =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(maxHeight = constraints.constrainHeight(ENDLESS_PX)))
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

private const val ENDLESS_PX = 60_000
