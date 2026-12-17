package id.bangsadigital.riosense.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun DrawScope.drawMechanicalGearIcon(
    tint: Color,
    strokePx: Float
) {
    val minDim = size.minDimension
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val rRoot = minDim * 0.31f
    val rTip = minDim * 0.45f
    val rHole = minDim * 0.15f
    val step = (2.0 * PI) / 8.0

    val gearPath = Path()
    for (i in 0 until 8) {
        val base = i * step
        val a0 = base - 0.24 * step
        val a1 = base - 0.14 * step
        val a2 = base + 0.14 * step
        val a3 = base + 0.24 * step

        val x0 = cx + (cos(a0) * rRoot).toFloat()
        val y0 = cy + (sin(a0) * rRoot).toFloat()
        if (i == 0) {
            gearPath.moveTo(x0, y0)
        } else {
            gearPath.lineTo(x0, y0)
        }
        gearPath.lineTo(cx + (cos(a1) * rTip).toFloat(), cy + (sin(a1) * rTip).toFloat())
        gearPath.lineTo(cx + (cos(a2) * rTip).toFloat(), cy + (sin(a2) * rTip).toFloat())
        gearPath.lineTo(cx + (cos(a3) * rRoot).toFloat(), cy + (sin(a3) * rRoot).toFloat())
    }
    gearPath.close()

    drawPath(
        path = gearPath,
        color = tint,
        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawCircle(
        color = tint,
        radius = rHole,
        center = Offset(cx, cy),
        style = Stroke(width = strokePx)
    )
}

/**
 * Canonical minimalist 8-tooth Obsidian gear vector icon used across TopBar, Quick-Jump,
 * App Drawer header, and Controls Sheet so settings icons stay visually identical everywhere.
 */
@Composable
fun SettingsGearVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        drawMechanicalGearIcon(
            tint = tint,
            strokePx = 1.35.dp.toPx()
        )
    }
}

/**
 * Canonical minimalist winding-route vector icon for GPS trip tracking & Trip History.
 * Displays an S-curve route with start/end waypoints, optionally crossed by a crisp diagonal slash.
 */
@Composable
fun TripRouteVectorIcon(
    tint: Color,
    slashed: Boolean = false,
    slashBgColor: Color = ObsidianColors.DeepObsidian,
    slashColor: Color = ObsidianColors.MutedSilver,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.4.dp.toPx()

        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.78f)
            cubicTo(
                w * 0.22f, h * 0.45f,
                w * 0.78f, h * 0.55f,
                w * 0.78f, h * 0.22f
            )
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val dotRadius = 1.7.dp.toPx()
        drawCircle(
            color = tint,
            radius = dotRadius,
            center = Offset(w * 0.22f, h * 0.78f)
        )
        drawCircle(
            color = tint,
            radius = dotRadius,
            center = Offset(w * 0.78f, h * 0.22f)
        )

        if (slashed) {
            drawLine(
                color = slashBgColor,
                start = Offset(w * 0.14f, h * 0.14f),
                end = Offset(w * 0.86f, h * 0.86f),
                strokeWidth = stroke * 2.2f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = slashColor,
                start = Offset(w * 0.14f, h * 0.14f),
                end = Offset(w * 0.86f, h * 0.86f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Canonical minimalist open-end wrench vector icon for Service & Maintenance shortcuts,
 * matching the stroke weight of [SettingsGearVectorIcon] and [TripRouteVectorIcon].
 */
@Composable
fun ServiceWrenchVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val jawStroke = 1.45.dp.toPx()
        val handleStroke = 1.75.dp.toPx()

        rotate(degrees = 45f) {
            val jaw = Path().apply {
                moveTo(w * 0.35f, h * 0.13f)
                lineTo(w * 0.28f, h * 0.26f)
                lineTo(w * 0.35f, h * 0.42f)
                lineTo(w * 0.50f, h * 0.45f)
                lineTo(w * 0.65f, h * 0.42f)
                lineTo(w * 0.72f, h * 0.26f)
                lineTo(w * 0.65f, h * 0.13f)
            }
            drawPath(
                path = jaw,
                color = tint,
                style = Stroke(
                    width = jawStroke,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.50f, h * 0.45f),
                end = Offset(w * 0.50f, h * 0.87f),
                strokeWidth = handleStroke,
                cap = StrokeCap.Round
            )
        }
    }
}

/** Minimalist power-standby arc icon for Screen Off / Night Blackout top bar shortcut. */
@Composable
fun ScreenOffVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.5.dp.toPx()
        val inset = w * 0.14f
        drawArc(
            color = tint,
            startAngle = -52f,
            sweepAngle = 284f,
            useCenter = false,
            topLeft = Offset(inset, h * 0.18f),
            size = Size(w - inset * 2f, h - inset * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.08f),
            end = Offset(w * 0.50f, h * 0.46f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun TopBarScreenOffButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 7.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        ScreenOffVectorIcon(
            tint = ObsidianColors.MutedSilver,
            modifier = Modifier.size(19.dp)
        )
    }
}
