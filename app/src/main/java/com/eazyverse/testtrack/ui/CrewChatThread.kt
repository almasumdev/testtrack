package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.domain.ChatRow
import com.eazyverse.testtrack.domain.ChatThread
import com.eazyverse.testtrack.domain.SendState
import kotlinx.coroutines.launch

/** How far from the very bottom still counts as at the bottom. */
private val BottomSlack = 24.dp

/**
 * The thread, newest at the bottom, reading older pages as it is scrolled up. It follows a new
 * message only when the reader is at the bottom, or when it is their own. Scrolled up, the view
 * stays where it is (rows are keyed, so a change above or below does not move it), and a pill
 * counts what others wrote since the reader left the bottom.
 */
@Composable
internal fun ChatThreadList(
    view: ChatView,
    actions: ChatActions,
) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val slack = with(LocalDensity.current) { BottomSlack.toPx() }
    val rows = view.rows.asReversed()
    val nearTop by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearTop, rows.size) { if (nearTop) actions.onLoadOlder() }
    // Row 0 is the newest (the list is reversed): the bottom is that row, with next to no scroll on it.
    val atBottom by remember { derivedStateOf { state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset <= slack } }
    // Something new at the bottom: follow it when the reader was there, or when it is their own.
    val newest = view.rows.lastOrNull()
    var before by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(newest?.key) {
        val was = before
        before = newest?.key
        val own = (newest as? ChatRow.Line)?.line?.mine == true
        // The rows that came in over the old newest push it down by that many: it is the first in view if the reader was there.
        val shift = if (was == null) 0 else rows.indexOfFirst { it.key == was }.coerceAtLeast(0)
        val here = state.firstVisibleItemIndex.let { it == 0 || it == shift } && state.firstVisibleItemScrollOffset <= slack
        if (own || here) state.animateScrollToItem(0)
    }
    // What others wrote since the reader left the bottom, for the pill. At the bottom it is nothing.
    val held by rememberUpdatedState(view.rows)
    var leftAt by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(atBottom) { leftAt = if (atBottom) null else ChatThread.newestSeq(held.mapNotNull { (it as? ChatRow.Line)?.line }) }
    val fresh = leftAt?.let { at -> ChatThread.unread(view.rows.mapNotNull { (it as? ChatRow.Line)?.line }, at).size } ?: 0
    // How far down the reader has read: the newest message in view, or null at the bottom.
    val seen by remember(rows) { derivedStateOf { newestInView(state, rows) } }
    LaunchedEffect(seen) { actions.onSeen(seen) }
    // A tapped quote: the original moves to the middle, then lights up.
    var flash by remember { mutableStateOf<ChatJump?>(null) }
    JumpWhenAsked(state, rows, view.jump) { flash = it }
    val shown = if (flash == null) view else view.copy(flash = flash)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = state,
            reverseLayout = true,
            // Offline stays over the thread, so the newest message ends above it.
            contentPadding = PaddingValues(start = ChatGutter, end = ChatGutter, top = 4.dp, bottom = 10.dp + snackRoom()),
        ) {
            items(rows, key = { it.key }) { row -> ChatRowView(row, shown, actions) }
            if (view.loadingOlder) item(key = "older") { ChatOlderSkeleton() }
        }
        if (!atBottom && fresh > 0) {
            JumpPill(
                fresh,
                onClick = { scope.launch { state.animateScrollToItem(0) } },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            )
        }
    }
}

/**
 * The seq of the newest message in view while the list is scrolled up, so the read mark goes no
 * further than the reader has seen. Null at the bottom (the list is reversed, so row 0 is the newest).
 */
private fun newestInView(
    state: LazyListState,
    rows: List<ChatRow>,
): Long? {
    val infos = state.layoutInfo.visibleItemsInfo
    val shown = infos.map { it.index }.sorted()
    if (shown.isEmpty() || shown.first() == 0) return null
    val seq =
        shown.firstNotNullOfOrNull { i ->
            val line = (rows.getOrNull(i) as? ChatRow.Line)?.line
            line?.seq?.takeIf { line.seq > 0 && line.send == SendState.SENT }
        }
    return seq ?: 0L
}
