package com.eazyverse.testtrack.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Star
import com.eazyverse.testtrack.ui.theme.Tt
import kotlin.math.roundToInt

/** A current-step ring and a connected record of completed steps, never a navigation control. */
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
    // The first step starts on the page gutter and the last one ends on the right edge, each circle
    // centred over its label. The ones between are spread evenly, and the line runs circle to circle.
    val ends = remember { FloatArray(2) }
    val half = with(LocalDensity.current) { 24.dp.toPx() }
    Layout(
        content = {
            steps.forEachIndexed { index, step -> ReviewProgressStep(job, step, index, here) }
        },
        modifier =
            Modifier.fillMaxWidth().drawBehind {
                val start = Offset(ends[0], 24.dp.toPx())
                val stroke = 3.dp.toPx()
                val gap = (ends[1] - ends[0]) / (steps.size - 1)
                drawLine(t.hair, start, Offset(ends[1], start.y), stroke, StrokeCap.Round)
                if (reached > 0f) {
                    drawLine(t.accentInk, start, Offset(start.x + gap * reached, start.y), stroke, StrokeCap.Round)
                }
            },
    ) { measurables, constraints ->
        val placed = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val width = constraints.maxWidth
        val first = half
        val last = width - placed.last().width / 2f
        ends[0] = first
        ends[1] = last
        layout(width, placed.maxOf { it.height }) {
            placed.forEachIndexed { index, item ->
                val centre = first + (last - first) * index / (placed.size - 1)
                val x =
                    when (index) {
                        0 -> 0f
                        placed.lastIndex -> (width - item.width).toFloat()
                        else -> centre - item.width / 2f
                    }
                item.placeRelative(x.roundToInt(), 0)
            }
        }
    }
}

@Composable
private fun ReviewProgressStep(
    job: ReviewJob,
    step: ReviewStep,
    index: Int,
    here: Int,
) {
    val t = Tt.colors
    val current = index == here
    val done = index < here
    Column(
        Modifier.semantics(mergeDescendants = true) {
            contentDescription = "Step ${index + 1}, ${stepShort(step, job)}, " +
                when {
                    done -> "complete"
                    current -> "current"
                    else -> "not started"
                }
        },
        horizontalAlignment = if (index == 0) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(48.dp).background(t.bg, CircleShape), contentAlignment = Alignment.Center) {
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
        Spacer(Modifier.height(8.dp))
        Text(
            "${index + 1}. ${stepShort(step, job)}",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
            color =
                if (current) {
                    t.text
                } else if (done) {
                    t.accentInk
                } else {
                    t.text4
                },
            textAlign = TextAlign.Center,
        )
    }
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
