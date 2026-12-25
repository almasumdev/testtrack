package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr

/**
 * My apps before they have arrived: a page of
 * tiles in the frame [AppCard] draws them, an icon and two bars. [SKELETON_ROWS] of them, more than
 * the screen holds, so the page does not end before the answer does.
 */
@Composable
internal fun AppsLoading() {
    Column(Modifier.fillMaxSize().padding(top = 12.dp)) {
        LazyColumn(
            Modifier
                .fillMaxSize()
                .semantics(mergeDescendants = true) { contentDescription = tr(R.string.apps_loading_list) },
            contentPadding = PaddingValues(bottom = Gutter + dockRoom()),
            userScrollEnabled = false,
        ) {
            items(SKELETON_ROWS) { i ->
                AppHeadSkeleton(
                    Modifier
                        .padding(horizontal = Gutter, vertical = 4.dp)
                        .appTileFrame()
                        .padding(AppTilePadding),
                    name = RowNames[i % RowNames.size].dp,
                    sub = RowLines[i % RowLines.size].dp,
                    icon = AppTileIcon,
                    nameHeight = 14.dp,
                    gap = 8.dp,
                )
            }
        }
    }
}

/** One app's page before My apps has it: the icon, its name and its package, as the page's top. */
@Composable
internal fun AppHeroLoading() {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = tr(R.string.apps_loading_one) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Skeleton(width = 88.dp, height = 88.dp, corner = 26.dp)
        Spacer(Modifier.height(16.dp))
        Skeleton(width = 150.dp, height = 20.dp)
        Spacer(Modifier.height(8.dp))
        Skeleton(width = 190.dp, height = 12.dp)
        Spacer(Modifier.height(24.dp))
        repeat(2) {
            Skeleton(height = 56.dp, corner = 16.dp)
            Spacer(Modifier.height(4.dp))
        }
    }
}

/**
 * A page's app is not on My apps. Offline, that is not knowing rather than it being gone, so it
 * says so and offers to try again; otherwise it was deleted, most likely on another phone.
 */
@Composable
internal fun AppNotThere(
    offline: Boolean,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    if (offline) {
        RobotOffline(tr(R.string.apps_load_failed), onRetry = onRetry)
    } else {
        RobotState(
            Prop.Notes,
            tr(R.string.apps_gone_title),
            tr(R.string.apps_gone_body),
            action = tr(R.string.common_back),
            onAction = onBack,
        )
    }
}

private val RowNames = listOf(118, 92, 136, 104, 84)
private val RowLines = listOf(150, 126, 168, 112, 140)
