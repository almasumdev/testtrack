package com.eazyverse.testtrack.ui

import android.animation.ValueAnimator
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.FeedbackSaved
import mkit.ui.TapRipple
import mkit.ui.tapArea

/*
 * The feedback control's own pieces: the part on top of it with the last picture, or with the word
 * that none came out, and that picture on the open card. See docs/design/feedback-run/compact.html.
 */

/** The picture in the green part, and the room round it. The part is a circle's width across. */
private val PartPicture = 28.dp
private val PartRoom = 4.dp

/** The green part's length. */
private val SavedLength = PartPicture * 2 + PartRoom * 3

/** How much longer each part makes the control, its gap to the app's icon counted. */
internal val SavedPart = SavedLength + DockTouchInset
internal val NoPicturePart = DockRound + DockTouchInset

/** The picture on the open card, in a row of the buttons' height. */
private val CardPicture = 32.dp

private const val PART_FADE_MS = 180

/** Fades in once for each [key], and is simply there with animations off. */
@Composable
private fun Modifier.appearing(key: Any?): Modifier {
    val shown = remember(key) { Animatable(if (ValueAnimator.areAnimatorsEnabled()) 0f else 1f) }
    LaunchedEffect(shown) { shown.animateTo(1f, tween(PART_FADE_MS)) }
    return graphicsLayer { alpha = shown.value }
}

/**
 * The last picture, and what a tap on this part does: take it again or, while that is under way
 * ([again]), keep it after all. 36 by 68 to look at; the tap takes the end of the control it stands in.
 */
@Composable
internal fun SavedPart(
    saved: FeedbackSaved,
    again: Boolean,
    upright: Boolean,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(DockRound / 2)
    val said = if (again) tr(R.string.frun_keep_first) else tr(R.string.frun_saved, saved.label.isolated())
    val takes = tr(R.string.frun_take_again)
    val picture = @Composable { SavedPicture(saved.picture, PartPicture, done = !again) }
    val sign =
        @Composable {
            Box(Modifier.size(PartPicture), contentAlignment = Alignment.Center) {
                Icon(if (again) DockIcons.Check else DockIcons.Again, null, Modifier.size(DockSign), tint = Status.posted)
            }
        }
    // Half of its gap to the icon belongs to it, the other half to the tap that opens the card.
    val half = DockTouchInset / 2
    val touch =
        Modifier
            .appearing(saved.label to again)
            .tapArea(source, onClick = onClick, label = said)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                if (!again) onClick(label = takes, action = null)
            }
    if (upright) {
        Box(touch.padding(start = DockTouchInset, end = DockTouchInset, top = DockTouchInset, bottom = half)) {
            Column(
                Modifier.background(Status.postedSoft, shape).padding(PartRoom),
                verticalArrangement = Arrangement.spacedBy(PartRoom),
            ) {
                picture()
                sign()
            }
            TapRipple(source, shape)
        }
    } else {
        Box(touch.padding(start = DockTouchInset, end = half, top = DockTouchInset, bottom = DockTouchInset)) {
            Row(
                Modifier.background(Status.postedSoft, shape).padding(PartRoom),
                horizontalArrangement = Arrangement.spacedBy(PartRoom),
            ) {
                picture()
                sign()
            }
            TapRipple(source, shape)
        }
    }
}

/** No picture came out. Only a word, not a button: the camera under it is what to tap. */
@Composable
internal fun NoPicturePart(modifier: Modifier = Modifier) {
    val said = tr(R.string.frun_no_picture)
    Box(
        modifier
            .appearing(Unit)
            .size(DockRound)
            .background(Tone.WARN.soft(), CircleShape)
            .semantics {
                contentDescription = said
                liveRegion = LiveRegionMode.Polite
            },
        contentAlignment = Alignment.Center,
    ) { Icon(DockIcons.NoPicture, null, Modifier.size(DockSign), tint = Tone.WARN.ink()) }
}

/** The last picture on the open card: whose it is, and take it again. */
@Composable
internal fun SavedRow(
    saved: FeedbackSaved,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val said = tr(R.string.frun_saved, saved.label.isolated())
    val takes = tr(R.string.frun_take_again)
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(MainButtonHeight / 2)
    // The touch is the drawn row and the same room over and under it as a button's, however high its text makes it.
    Box(
        modifier
            .fillMaxWidth()
            .tapArea(source, onClick = onClick, label = said)
            .semantics { onClick(label = takes, action = null) }
            .padding(vertical = MainButtonSpare),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = MainButtonHeight)
                .background(Status.postedSoft, shape)
                .padding(start = PartRoom, end = 10.dp, top = PartRoom, bottom = PartRoom),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DockItemGap),
        ) {
            SavedPicture(saved.picture, CardPicture, done = true)
            Column(Modifier.weight(1f)) {
                // An app's name, the one thing that may be cut.
                Text(
                    saved.label.isolated(),
                    style = TextStyles.DeveloperStyle,
                    color = Tt.colors.text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    takes,
                    style = TextStyles.PageLine.copy(fontWeight = FontWeight.SemiBold),
                    color = Status.posted,
                )
            }
            Icon(DockIcons.Again, null, Modifier.size(18.dp), tint = Status.posted)
        }
        TapRipple(source, shape)
    }
}

/** A picture as a circle, from its middle: the top of it is Play's dimmed page. [done] puts a check on it. */
@Composable
private fun SavedPicture(
    picture: Uri?,
    size: Dp,
    done: Boolean,
) {
    Box(Modifier.size(size)) {
        FeedbackPicture(picture, null, Modifier.size(size), CircleShape, Alignment.Center, Tt.colors.ring)
        if (done) CheckBadge()
    }
}

@Composable
private fun BoxScope.CheckBadge() {
    val fill = Status.posted
    Box(
        Modifier
            .align(Alignment.BottomEnd)
            .offset(x = 2.dp, y = 2.dp)
            .size(14.dp)
            .background(fill, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(DockIcons.Check, null, Modifier.size(10.dp), tint = Tt.colors.inkOn(fill)) }
}

/** A feedback picture small, from its top unless told otherwise: in the control, and on the page after the run. */
@Composable
internal fun FeedbackPicture(
    picture: Uri?,
    description: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
    from: Alignment = Alignment.TopCenter,
    edge: Color = Tt.colors.cardLine,
) {
    AsyncImage(
        model = picture,
        contentDescription = description,
        modifier =
            modifier
                .clip(shape)
                .background(Tt.colors.glass2)
                .border(1.dp, edge, shape),
        alignment = from,
        contentScale = ContentScale.Crop,
    )
}
