package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * One width measurement for a strip of square app slots, shared by Lobby, Run and their loaders.
 * Every icon is sized as if the strip held a full crew of [CrewRules.SEATS], so cards of crews of
 * different sizes stack with equal icons and only the gaps differ.
 */
@Composable
internal fun CrewAppIconStrip(
    count: Int,
    description: String? = null,
    content: @Composable (Dp) -> Unit,
) {
    if (count <= 0) return
    val slots = maxOf(count, CrewRules.SEATS)
    BoxWithConstraints(
        Modifier.fillMaxWidth().then(
            if (description == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = description },
        ),
    ) {
        val side =
            with(LocalDensity.current) {
                ((constraints.maxWidth - 4.dp.roundToPx() * (slots - 1)) / slots)
                    .coerceIn(1, 24.dp.roundToPx())
                    .toDp()
            }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { content(side) }
    }
}
