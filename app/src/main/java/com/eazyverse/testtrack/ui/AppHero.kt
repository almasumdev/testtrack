package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.FlaskConical
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * The app at the top of its own page, and of the page that adds it: one hero for both.
 */

/** The icon's size in the hero; its box is 8dp wider, for the pencil on its corner. */
internal val AppHeroIcon = AppIconSize.Hero

/**
 * The app, centred: its [icon] (drawn [AppHeroIcon] square), name, package and chips for where it
 * is found, with [chips] after them for what else is true of it. With [onChangeIcon] tapping the
 * icon changes it and the pencil on its corner says so; null, as for an app found on Play, the icon
 * is only shown. With [onRename] the name is tappable too and carries a pencil.
 * [iconBusy] puts a loader on the icon while a new one is being read and sent. [below] is whatever
 * sits under the chips, such as the pill that says a closed test is live now.
 */
@Composable
internal fun AppHero(
    name: String,
    pkg: String,
    live: Boolean,
    onChangeIcon: (() -> Unit)?,
    modifier: Modifier = Modifier,
    iconBusy: Boolean = false,
    onRename: (() -> Unit)? = null,
    icon: @Composable () -> Unit,
    chips: @Composable RowScope.() -> Unit,
    below: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(AppHeroIcon + 8.dp).then(if (onChangeIcon != null) Modifier.iconTap(onChangeIcon) else Modifier)) {
            // A new icon on its way: the icon's own shape, shimmering, and the pencil faded until it lands.
            if (iconBusy) Skeleton(AppHeroIcon, AppHeroIcon, corner = appIconCorner(AppHeroIcon)) else icon()
            if (onChangeIcon != null) EditBadge(Modifier.align(Alignment.BottomEnd).alpha(if (iconBusy) 0.45f else 1f))
        }
        Spacer(Modifier.height(12.dp))
        AppHeroName(name, onRename)
        Spacer(Modifier.height(4.dp))
        Text(
            pkg,
            style = MaterialTheme.typography.bodySmall,
            color = Tt.colors.text2,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        // At big text the chips go under each other rather than squeeze.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatusChip(
                if (live) tr(R.string.apps_live) else tr(R.string.apps_closed_test),
                Tone.QUIET,
                if (live) Lucide.Globe else Lucide.FlaskConical,
                size = ChipSize.FACT,
            )
            chips()
        }
        below?.invoke(this)
    }
}

/**
 * The app's name at 22sp, and with [onRename] a press shape round it with a pencil after it. The
 * press shape reaches 2dp above and below the words without taking that room, so the name and
 * everything under it stay where they are without it.
 */
@Composable
private fun AppHeroName(
    name: String,
    onRename: (() -> Unit)?,
) {
    val style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, lineHeight = 26.sp)
    if (onRename == null) {
        Text(name.isolated(), style = style, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        return
    }
    Row(
        Modifier
            .layout { measurable, constraints ->
                val edge = NamePress.roundToPx()
                val placeable = measurable.measure(constraints)
                layout(placeable.width, (placeable.height - edge * 2).coerceAtLeast(0)) { placeable.place(0, -edge) }
            }.clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClickLabel = tr(R.string.apps_rename), onClick = onRename)
            .padding(horizontal = 6.dp, vertical = NamePress),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name.isolated(),
            style = style,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(8.dp))
        Icon(Lucide.Pencil, null, Modifier.size(16.dp), tint = Tt.colors.accentInk)
    }
}

/** How far the name's press shape reaches above and below the words. */
private val NamePress = 2.dp

/** The pencil in a round on an icon's corner: this can be changed by tapping it. */
@Composable
internal fun EditBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(Tt.colors.glass)
            .border(1.dp, Tt.colors.glassBorder, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(Lucide.Pencil, null, Modifier.size(15.dp), tint = Tt.colors.accentInk) }
}
