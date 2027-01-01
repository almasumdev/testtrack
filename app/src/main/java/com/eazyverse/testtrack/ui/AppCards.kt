package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/*
 * An app on My apps, drawn: its icon, its name and one line of what is happening to it. One flat
 * list of these; the pieces of a tile are in AppTileParts.
 */

/**
 * One app on My apps: its icon with a mark for where people find it, its name on up to two lines
 * over one status line, and before the chevron a count of reviews to check or a mark for a problem.
 * Tapping the tile opens its page, where crews and feedback start.
 */
@Composable
internal fun AppCard(
    app: AppEntry,
    modifier: Modifier = Modifier,
    /** Whether this tile's problem callout is open, and how its mark opens or closes it. */
    problemOpen: Boolean = false,
    onProblemOpenChange: (Boolean) -> Unit = {},
    /** Its owner still has to give it our new testers group. */
    toMove: Boolean = false,
    onOpen: () -> Unit,
) {
    val problems = app.problems()
    val toCheck = app.toCheck
    AppRow(
        app.name,
        app.pkg,
        app.icon,
        modifier.testTag(APP_TILE_TAG),
        noteRow = { StatusRow(app.statusLine(toMove)) },
        end =
            when {
                problems.isNotEmpty() -> AppEnd.Own { ProblemMark(app, problems, problemOpen, onProblemOpenChange, onOpen) }
                toCheck > 0 -> AppEnd.Own { CountBadge(toCheck, cap = 99) }
                else -> AppEnd.None
            },
        onClick = onOpen,
        live = app.live,
        ownIcon = true,
        textTag = APP_TEXT_TAG,
    )
}
