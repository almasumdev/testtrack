package com.eazyverse.testtrack.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.core.content.res.ResourcesCompat
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.ui.theme.Tt

/**
 * The robot holding a ticket with [tix] on it, [width] wide. The same drawings as [LevelRobotBadge],
 * with the ticket in place of the plaque. It never mirrors: the number reads left to right.
 */
@Composable
internal fun TicketRobot(
    tix: Int,
    width: Dp,
) {
    val t = Tt.colors
    val context = LocalContext.current
    val ticket = remember { PathParser().parsePathString(TICKET).toPath() }
    val paint =
        remember(context) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = ResourcesCompat.getFont(context, R.font.barlow_bold)
            }
        }
    Box(Modifier.size(width, width * (BOARD_H / BOARD_W))) {
        for (part in ROBOT) Image(painterResource(part), null, Modifier.matchParentSize())
        Canvas(Modifier.matchParentSize()) {
            val factor = size.width / BOARD_W
            withTransform({
                scale(factor, factor, Offset.Zero)
                translate(-185f, -110f)
            }) {
                drawPath(ticket, t.sheet)
                drawPath(ticket, t.leafAccent, style = Stroke(21f, join = StrokeJoin.Round))
                drawLine(
                    t.leafAccent,
                    Offset(790f, 818f),
                    Offset(790f, 1000f),
                    strokeWidth = 19f,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 45f)),
                )
                paint.color = t.text.toArgb()
                // Two figures fill the stub's side; three are set smaller to stay on it.
                paint.textSize = if (tix < 100) 222f else 168f
                drawContext.canvas.nativeCanvas.drawText("$tix", 556f, if (tix < 100) 984f else 965f, paint)
            }
        }
        Image(painterResource(R.drawable.level_robot_hands), null, Modifier.matchParentSize())
    }
}

private val ROBOT =
    listOf(R.drawable.level_robot_body, R.drawable.level_robot_head, R.drawable.level_robot_eyes, R.drawable.level_robot_antenna)

/** The artboard the robot is drawn on. */
private const val BOARD_W = 880f
private const val BOARD_H = 980f

private const val TICKET =
    "M356 742H754a36 36 0 0 0 72 0H898a62 62 0 0 1 62 62V1008a62 62 0 0 1-62 62H826a36 36 0 0 0-72 0H356" +
        "a62 62 0 0 1-62-62V804a62 62 0 0 1 62-62Z"
