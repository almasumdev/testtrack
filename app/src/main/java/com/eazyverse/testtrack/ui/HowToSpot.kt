package com.eazyverse.testtrack.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.tabular

/*
 * The how-to video's tile for one place (HowToPlace): a card of its own with the chapter's picture on the left,
 * what it shows, where in the video it starts, and a close mark. A tap opens the video at that
 * chapter. The close mark puts the tile away for good: the close is saved on the tap
 * (HowToCards.persistSpotClosed), the tile collapses to nothing (its height shrinks toward the top
 * with a light fade) and only then do the screens read it as closed (HowToCards.closeSpot), so the
 * content below slides up in the same motion and nothing jumps at the end.
 *
 * Put it in its own list item, never inside another card, and skip the item while
 * rememberSpotGone(place) is true. Do not use a spacer or list spacing for the gap around the
 * tile: pass it as [topGap] and [bottomGap] so it collapses with the tile. Items under it in a
 * LazyColumn use animateItemSteady() so they follow the collapse instead of lagging behind it.
 */

/** How long the collapse takes. No shared motion spec exists in the app, so this is the one for tiles. */
private const val COLLAPSE_MS = 250

/** The fade runs shorter than the collapse so the card is clear before the gap closes. */
private const val FADE_MS = 160

/**
 * The tile at [place]; what it says and which chapter it opens come from the place. [topGap] and
 * [bottomGap] are the space the tile owns above and below it. Draws nothing once this place's tile
 * is closed. Closing is per place: another place on the same chapter stays open.
 */
@Composable
internal fun HowToSpot(
    place: HowToPlace,
    modifier: Modifier = Modifier,
    topGap: Dp = 0.dp,
    bottomGap: Dp = 0.dp,
) {
    val context = LocalContext.current
    if (HowToCards.spotGone(context, place)) return
    val chapter = place.chapter
    val title = place.title
    val t = Tt.colors
    // Open at first; the close mark turns the target off, and the tile is marked closed once the exit is over.
    val visible = remember(place) { MutableTransitionState(true) }
    if (!visible.targetState) {
        DisposableEffect(place) {
            HowToCards.closingStarted()
            onDispose { HowToCards.closingEnded() }
        }
    }
    LaunchedEffect(visible.currentState, visible.isIdle) {
        if (!visible.targetState && visible.isIdle) HowToCards.closeSpot(context, place)
    }
    // The tile leaves before its collapse ends (the screen changes, the list drops the item): the
    // close was already saved on the tap, and this makes the screens read it as closed too, so a
    // tile made again in this run does not come back.
    DisposableEffect(place) {
        onDispose { if (!visible.targetState) HowToCards.closeSpot(context, place) }
    }
    AnimatedVisibility(
        visibleState = visible,
        modifier = modifier,
        exit =
            shrinkVertically(tween(COLLAPSE_MS, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top) +
                fadeOut(tween(FADE_MS)),
    ) {
        Column(Modifier.fillMaxWidth()) {
            if (topGap > 0.dp) Spacer(Modifier.height(topGap))
            Box(Modifier.fillMaxWidth()) {
                CrewCard(
                    padding = PaddingValues(12.dp),
                    onClick = { watch(context, chapter, bangla = false, from = "spot") },
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 63.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SpotPicture(chapter)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                title,
                                // Clear of the close mark in the corner.
                                Modifier.padding(end = 22.dp),
                                style = TextStyles.RowTitle,
                                fontWeight = FontWeight.SemiBold,
                                color = t.text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            val time = TextStyles.RowLine.tabular().toSpanStyle()
                            Text(
                                buildAnnotatedString {
                                    append("Starts at ")
                                    withStyle(time) { append(chapter.startText) }
                                },
                                style = TextStyles.RowLine,
                                color = t.text3,
                            )
                        }
                    }
                }
                CloseMark(
                    Modifier.align(Alignment.TopEnd),
                    onClick = {
                        // Saved on the tap, not when the collapse ends: a kill or a screen change in between loses nothing.
                        HowToCards.persistSpotClosed(context, place)
                        visible.targetState = false
                    },
                )
            }
            if (bottomGap > 0.dp) Spacer(Modifier.height(bottomGap))
        }
    }
}

/**
 * The item animation for a list item that sits under a tile. While a tile collapses its placement
 * animation is off, so the item moves with the shrinking height frame by frame rather than trailing it.
 */
internal fun LazyItemScope.animateItemSteady(): Modifier =
    Modifier.animateItem(
        placementSpec =
            if (HowToCards.closing) {
                null
            } else {
                spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold)
            },
    )

/**
 * The chapter's picture at 112 by 63. The play mark sits over the phone in the picture, to the
 * right of where the words are, and the chapter's length is at the bottom right.
 */
@Composable
private fun SpotPicture(chapter: Chapter) {
    Box(
        Modifier
            .size(width = 112.dp, height = 63.dp)
            .clip(RoundedCornerShape(10.dp)),
    ) {
        Image(painterResource(chapter.thumb), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        // Centred about 77% across and 44% down.
        PlayMark(28.dp, 13.dp, Modifier.align(Alignment.TopStart).offset(x = 72.dp, y = 14.dp))
        VideoLengthChip(chapter.lengthText, Modifier.align(Alignment.BottomEnd).padding(4.dp))
    }
}

/**
 * The tile's X: drawn 16dp, with a 40dp round ripple and a 48dp touch box in the card's top right
 * corner. The box takes the tap with no ripple of its own and the circle inside draws it, so the
 * ripple is the round shape the eye sees and not the square touch area.
 */
@Composable
private fun CloseMark(
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(48.dp)
            .clickable(
                interactionSource = source,
                indication = null,
                onClickLabel = "Close",
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.TopEnd,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .indication(source, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Lucide.X, "Close", Modifier.size(16.dp), tint = Tt.colors.text4)
        }
    }
}

/**
 * The tile as the footer of an empty or signed-out [RobotState]: its own card at the page gutter
 * under the message and its button. Null once the tile at [place] is closed, so no gap is left behind.
 * Pass `footerGap = 0.dp` with it: the tile owns its gap, so the gap collapses with it.
 */
@Composable
internal fun howToFooter(place: HowToPlace): (@Composable () -> Unit)? =
    if (rememberSpotGone(place)) {
        null
    } else {
        { HowToSpot(place, Modifier.fillMaxWidth(), topGap = 22.dp) }
    }
