package com.eazyverse.testtrack.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Star
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import kotlin.math.roundToInt

/**
 * A current-step ring and a connected record of completed steps, never a navigation control. Every
 * step is named under its circle; where big text leaves no room for all four, only the current one is.
 */
@Composable
internal fun ReviewProgress(job: ReviewJob) {
    val t = Tt.colors
    val steps = ReviewSteps
    val here = steps.indexOf(job.step).coerceIn(0, steps.lastIndex)
    val reached by animateFloatAsState(
        targetValue = here.toFloat(),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "review-path",
    )
    // The first step starts on the page gutter and the last one ends on the end edge, each circle
    // centred over its label. The ones between are spread evenly, and the line runs circle to circle.
    val ends = remember { FloatArray(2) }
    val half = with(LocalDensity.current) { 24.dp.toPx() }
    Layout(
        content = {
            steps.forEachIndexed { index, step -> ReviewProgressCircle(job, step, index, here) }
            steps.forEachIndexed { index, step -> ReviewProgressLabel(job, step, index, here) }
        },
        modifier =
            Modifier.fillMaxWidth().drawBehind {
                // Measured from the start, as the circles are placed.
                fun at(x: Float) = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - x else x, 24.dp.toPx())
                val stroke = 3.dp.toPx()
                val gap = (ends[1] - ends[0]) / (steps.size - 1)
                drawLine(t.hair, at(ends[0]), at(ends[1]), stroke, StrokeCap.Round)
                if (reached > 0f) {
                    drawLine(t.accentInk, at(ends[0]), at(ends[0] + gap * reached), stroke, StrokeCap.Round)
                }
            },
    ) { measurables, constraints ->
        val placed = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val circles = placed.take(steps.size)
        val labels = placed.drop(steps.size)
        val width = constraints.maxWidth

        // The circle centres when the last one stands [end] from the right edge, and each label's place under its own.
        fun centres(end: Float) = List(steps.size) { half + (width - end - half) * it / (steps.size - 1) }

        fun under(
            centre: Float,
            index: Int,
        ): Int {
            val free = (width - labels[index].width).coerceAtLeast(0)
            return if (index == 0) 0 else (centre - labels[index].width / 2f).roundToInt().coerceIn(0, free)
        }
        val named = centres(maxOf(labels.last().width / 2f, half))
        val fits = (1..steps.lastIndex).all { under(named[it - 1], it - 1) + labels[it - 1].width < under(named[it], it) }
        val middles = if (fits) named else centres(half)
        ends[0] = middles.first()
        ends[1] = middles.last()
        val gap = 8.dp.roundToPx()
        layout(width, circles.maxOf { it.height } + gap + labels.maxOf { it.height }) {
            circles.forEachIndexed { index, circle -> circle.placeRelative((middles[index] - half).roundToInt(), 0) }
            labels.forEachIndexed { index, label ->
                if (fits || index == here) label.placeRelative(under(middles[index], index), circles[index].height + gap)
            }
        }
    }
}

@Composable
private fun ReviewProgressCircle(
    job: ReviewJob,
    step: ReviewStep,
    index: Int,
    here: Int,
) {
    val t = Tt.colors
    val current = index == here
    val done = index < here
    Box(
        Modifier.size(48.dp).background(t.bg, CircleShape).semantics {
            val said =
                when {
                    done -> R.string.review_progress_done
                    current -> R.string.review_progress_current
                    else -> R.string.review_progress_not_started
                }
            contentDescription = tr(said, index + 1, stepShort(step, job))
        },
        contentAlignment = Alignment.Center,
    ) {
        val mark =
            when {
                current ->
                    Modifier
                        .size(48.dp)
                        .padding(2.dp)
                        .border(1.5.dp, t.accentInk, CircleShape)
                        .padding(5.dp)
                        .background(t.accent, CircleShape)
                done -> Modifier.size(38.dp).background(t.leafAccentSoft, CircleShape)
                else -> Modifier.size(36.dp).border(1.dp, t.hair, CircleShape)
            }
        Box(mark, contentAlignment = Alignment.Center) {
            Icon(
                if (done) Lucide.Check else reviewStepIcon(step, job.live),
                null,
                Modifier.size(if (current || done) 19.dp else 17.dp),
                tint =
                    if (current) {
                        t.onAccent
                    } else if (done) {
                        t.accentInk
                    } else {
                        t.text4
                    },
            )
        }
    }
}

/** The step's name under its circle, which already says it to a screen reader. */
@Composable
private fun ReviewProgressLabel(
    job: ReviewJob,
    step: ReviewStep,
    index: Int,
    here: Int,
) {
    val t = Tt.colors
    Text(
        tr(R.string.review_progress_label, index + 1, stepShort(step, job)),
        Modifier.clearAndSetSemantics {},
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (index == here) FontWeight.SemiBold else FontWeight.Medium,
        color =
            if (index == here) {
                t.text
            } else if (index < here) {
                t.accentInk
            } else {
                t.text4
            },
        textAlign = TextAlign.Center,
    )
}

private fun reviewStepIcon(
    step: ReviewStep,
    live: Boolean,
): ImageVector =
    when (step) {
        ReviewStep.INSTALL -> Lucide.Download
        ReviewStep.USE -> Lucide.Smartphone
        ReviewStep.LEAVE -> if (live) Lucide.Star else Lucide.MessageSquare
        ReviewStep.PROVE -> Lucide.Camera
        ReviewStep.WAIT -> Lucide.Check
    }
