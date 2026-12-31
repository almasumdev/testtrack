package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * The app a page or a row is about, drawn one way everywhere: its icon with where people find it on
 * the corner, its name on up to two lines and one quiet line under it.
 */

/**
 * An app's icon with its source mark on the bottom right corner, hanging 5dp past the icon: the
 * Play logo for a live app, the flask for a closed test. [live] null draws the icon alone.
 */
@Composable
internal fun SourcedAppMark(
    pkg: String,
    name: String,
    icon: String,
    live: Boolean?,
    size: Dp = rowIconSize(),
    /** The owner's own screens, where the icon they chose wins over the copy on this phone. */
    ownIcon: Boolean = false,
    modifier: Modifier = Modifier,
    /** The app is not in it now: faded, as [AppRow] fades it. */
    dimmed: Boolean = false,
) {
    Box(modifier.size(size).then(if (dimmed) Modifier.alpha(APP_DIM) else Modifier)) {
        AppMark(pkg, name, icon, size = size, ownIcon = ownIcon)
        if (live != null) SourceMark(live, Modifier.align(Alignment.BottomEnd).offset(5.dp, 5.dp))
    }
}

/** The room [AppHead] keeps under its icon for the source mark when it has a press shape. */
internal val AppHeadMarkRoom = 6.dp

/**
 * The app a page is about: [AppRow] with no frame of its own, [sub] under the name and a source
 * mark on the icon. With [onClick] the whole head is one rounded press shape; it goes to Google
 * Play, which [onClickLabel] says, so it has no chevron. [trailing] sits at the far end.
 */
@Composable
internal fun AppHead(
    pkg: String,
    name: String,
    icon: String,
    live: Boolean?,
    /** Data, such as a package or who made it: one line. */
    sub: String,
    modifier: Modifier = Modifier,
    ownIcon: Boolean = false,
    onClick: (() -> Unit)? = null,
    /** What TalkBack says a tap does, such as "Open Cherish on Google Play". */
    onClickLabel: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) = AppRow(
    name,
    pkg,
    icon,
    modifier,
    note = AnnotatedString(sub).takeIf { sub.isNotEmpty() },
    noteCuts = true,
    end = if (trailing == null) AppEnd.None else AppEnd.Own(content = trailing),
    onClick = onClick,
    onClickLabel = onClickLabel,
    opens = false,
    framed = false,
    live = live,
    ownIcon = ownIcon,
)
