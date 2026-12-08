package com.eazyverse.testtrack.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.tabular

/*
 * The how-to video's tile for one screen: a card of its own with the chapter's picture on the left,
 * what it shows, where in the video it starts, and a close mark. A tap opens the video at that
 * chapter. The close mark puts the tile away for good (HowToCards.closeSpot), and it goes at once.
 *
 * Put it in its own list item at the page gutter, never inside another card, and skip the item
 * while rememberSpotGone(chapter) is true so the list does not keep an empty gap. Give the item
 * animateItem() so it glides out.
 */

/** [title] is what the tile says, such as "How to add your app". Draws nothing once its chapter's tile is closed. */
@Composable
internal fun HowToSpot(
    chapter: Chapter,
    title: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    if (HowToCards.spotGone(context, chapter)) return
    val t = Tt.colors
    Box(modifier.fillMaxWidth()) {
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
            onClick = { HowToCards.closeSpot(context, chapter) },
        )
    }
}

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
