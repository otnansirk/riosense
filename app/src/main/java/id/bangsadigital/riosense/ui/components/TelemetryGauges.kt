package id.bangsadigital.riosense.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.model.VehicleTelemetry
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import id.bangsadigital.riosense.ui.i18n.LocalAppLanguage
import id.bangsadigital.riosense.ui.i18n.appStrings
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LeftSpeedAndSecurityPanel(
    telemetry: VehicleTelemetry,
    onToggleLock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedSpeed by animateIntAsState(
        targetValue = telemetry.displaySpeedKmh,
        animationSpec = tween(250, easing = FastOutSlowInEasing),
        label = "speedAnim"
    )
    val speedSweep by animateFloatAsState(
        targetValue = (telemetry.displaySpeedKmh / 200f).coerceIn(0f, 1f) * 230f,
        animationSpec = tween(250, easing = FastOutSlowInEasing),
        label = "speedSweep"
    )

    // Seamless borderless OEM cluster column
    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .padding(vertical = 6.dp, horizontal = 6.dp)
    ) {
        val isCompactWidth = maxWidth < 175.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Minimalist 6-Speed Manual Transmission Gear Indicator at top of cluster
            Box(
                modifier = Modifier.height(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 5.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("R", "N", "1", "2", "3", "4", "5", "6").forEach { g ->
                        val active = telemetry.obdConnected && telemetry.gear == g
                        Text(
                            text = g,
                            color = if (active) ObsidianColors.PureSilver else Color(0xFF383C47),
                            fontSize = if (active) 15.sp else 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            // Precision OEM Dial (Thin arc + fine graduation ticks + crisp typography)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val dialSize = minOf(maxWidth, maxHeight).coerceIn(88.dp, 168.dp)
                val scale = (dialSize / 168.dp).coerceIn(0.52f, 1f)

                Box(
                    modifier = Modifier.size(dialSize),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = (4.5f * scale).dp.toPx()
                        val pad = (10f * scale).dp.toPx()
                        val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                        val topLeft = Offset(pad, pad)
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val outerRadius = (size.width / 2f) - (2f * scale).dp.toPx()
                        val innerTickRadius = outerRadius - (5f * scale).dp.toPx()

                        // Fine precision tick marks around the dial
                        val tickCount = 24
                        for (i in 0..tickCount) {
                            val deg = 155f + (i.toFloat() / tickCount) * 230f
                            val rad = Math.toRadians(deg.toDouble())
                            val isMajor = i % 4 == 0
                            val rStart = if (isMajor) innerTickRadius - (2f * scale).dp.toPx() else innerTickRadius
                            drawLine(
                                color = if (isMajor) Color(0xFF3E4452) else Color(0xFF20242C),
                                start = Offset(
                                    cx + (rStart * cos(rad)).toFloat(),
                                    cy + (rStart * sin(rad)).toFloat()
                                ),
                                end = Offset(
                                    cx + (outerRadius * cos(rad)).toFloat(),
                                    cy + (outerRadius * sin(rad)).toFloat()
                                ),
                                strokeWidth = if (isMajor) 1.8f else 1f
                            )
                        }

                        // Subtle Track Arc
                        drawArc(
                            color = Color(0xFF15181F),
                            startAngle = 155f,
                            sweepAngle = 230f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )

                        // Active Speed Arc
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color(0xFF525866),
                                    Color(0xFFD8DEE9),
                                    Color(0xFFFFFFFF)
                                )
                            ),
                            startAngle = 155f,
                            sweepAngle = speedSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$animatedSpeed",
                            color = ObsidianColors.PureSilver,
                            style = TextStyle(
                                fontSize = (54f * scale).sp,
                                fontWeight = FontWeight.Light,
                                letterSpacing = (-1.5f * scale).sp,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            )
                        )
                        Text(
                            text = if (!telemetry.obdConnected && telemetry.gpsSignalActive) "km/h · GPS" else "km/h",
                            color = ObsidianColors.DimSilver,
                            fontSize = (11f * scale).coerceAtLeast(8.5f).sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (1f * scale).sp
                        )
                    }
                }
            }

            // Borderless Door Lock Status Pill with inline closed/open padlock icon
            val s = appStrings()
            val isId = LocalAppLanguage.current == AppLanguage.ID
            if (!telemetry.obdConnected) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF0E1014))
                        .padding(horizontal = if (isCompactWidth) 9.dp else 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        PadlockVectorIcon(
                            locked = true,
                            tint = ObsidianColors.DimSilver,
                            modifier = Modifier
                                .size(12.dp)
                                .offset(y = (-0.5).dp)
                        )
                        Text(
                            text = if (isId) "Kunci Pintu" else "Door Lock",
                            color = ObsidianColors.MutedSilver,
                            style = TextStyle(
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.Medium,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (isId) "Butuh OBD-II" else "OBD-II required",
                        color = ObsidianColors.DimSilver,
                        style = TextStyle(
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                val isAlarm = telemetry.isSpeedUnlockAlarm
                val lockBg = if (isAlarm) ObsidianColors.AlertSurface else Color(0xFF0E1014)
                val lockTint = when {
                    isAlarm -> ObsidianColors.CrimsonAlert
                    telemetry.centralLocked -> ObsidianColors.PureSilver
                    else -> ObsidianColors.MutedSilver
                }

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(lockBg)
                        .then(
                            if (telemetry.simulatorMode) {
                                Modifier.clickable { onToggleLock() }
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = if (isCompactWidth) 9.dp else 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        PadlockVectorIcon(
                            locked = telemetry.centralLocked,
                            tint = lockTint,
                            modifier = Modifier
                                .size(12.dp)
                                .offset(y = (-0.5).dp)
                        )
                        Text(
                            text = if (telemetry.centralLocked) s.doorsLocked else s.doorsUnlocked,
                            color = if (isAlarm) ObsidianColors.CrimsonAlert else ObsidianColors.PureSilver,
                            style = TextStyle(
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.mediumWeight(isAlarm),
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (isAlarm) {
                            s.speedLockWarning(telemetry.speedLockAlarmThresholdKmh)
                        } else {
                            s.autoAlertAt(telemetry.speedLockAlarmThresholdKmh)
                        },
                        color = ObsidianColors.DimSilver,
                        style = TextStyle(
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun RightEngineTelemetryPanel(
    telemetry: VehicleTelemetry,
    modifier: Modifier = Modifier
) {
    val animatedRpm by animateIntAsState(
        targetValue = if (telemetry.obdConnected) telemetry.rpm else 0,
        animationSpec = tween(250, easing = FastOutSlowInEasing),
        label = "rpmAnim"
    )
    val rpmSweep by animateFloatAsState(
        targetValue = if (telemetry.obdConnected) (telemetry.rpm / 7000f).coerceIn(0f, 1f) * 230f else 0f,
        animationSpec = tween(250, easing = FastOutSlowInEasing),
        label = "rpmSweep"
    )

    // Seamless borderless OEM cluster column
    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .padding(vertical = 6.dp, horizontal = 6.dp)
    ) {
        val isCompactWidth = maxWidth < 175.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Subtle Engine Spec Header
            Box(
                modifier = Modifier.height(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when {
                        !telemetry.obdConnected -> "OBD-II STANDBY"
                        telemetry.rpm >= 5800 -> "REDLINE"
                        else -> "RPM ×1000"
                    },
                    color = if (telemetry.obdConnected && telemetry.rpm >= 5800) ObsidianColors.CrimsonAlert else Color(0xFF4C5260),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.sp
                )
            }

            // Precision OEM Tachometer Dial
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val dialSize = minOf(maxWidth, maxHeight).coerceIn(88.dp, 168.dp)
                val scale = (dialSize / 168.dp).coerceIn(0.52f, 1f)

                Box(
                    modifier = Modifier.size(dialSize),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = (4.5f * scale).dp.toPx()
                        val pad = (10f * scale).dp.toPx()
                        val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                        val topLeft = Offset(pad, pad)
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val outerRadius = (size.width / 2f) - (2f * scale).dp.toPx()
                        val innerTickRadius = outerRadius - (5f * scale).dp.toPx()

                        val tickCount = 28 // 0..7000 RPM in 250 RPM increments
                        for (i in 0..tickCount) {
                            val deg = 155f + (i.toFloat() / tickCount) * 230f
                            val rad = Math.toRadians(deg.toDouble())
                            val isMajor = i % 4 == 0
                            val isRedline = i >= 24
                            val rStart = if (isMajor) innerTickRadius - (2f * scale).dp.toPx() else innerTickRadius
                            drawLine(
                                color = when {
                                    isRedline -> ObsidianColors.CrimsonAlert.copy(alpha = 0.65f)
                                    isMajor -> Color(0xFF3E4452)
                                    else -> Color(0xFF20242C)
                                },
                                start = Offset(
                                    cx + (rStart * cos(rad)).toFloat(),
                                    cy + (rStart * sin(rad)).toFloat()
                                ),
                                end = Offset(
                                    cx + (outerRadius * cos(rad)).toFloat(),
                                    cy + (outerRadius * sin(rad)).toFloat()
                                ),
                                strokeWidth = if (isMajor) 1.8f else 1f
                            )
                        }

                        drawArc(
                            color = Color(0xFF15181F),
                            startAngle = 155f,
                            sweepAngle = 230f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )

                        val rpmColor = if (telemetry.rpm >= 5800) {
                            ObsidianColors.CrimsonAlert
                        } else {
                            Color(0xFFD8DEE9)
                        }

                        drawArc(
                            color = rpmColor,
                            startAngle = 155f,
                            sweepAngle = rpmSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (telemetry.obdConnected) String.format("%,d", animatedRpm) else "--",
                            color = if (telemetry.obdConnected) ObsidianColors.PureSilver else ObsidianColors.DimSilver,
                            style = TextStyle(
                                fontSize = (38f * scale).sp,
                                fontWeight = FontWeight.Light,
                                letterSpacing = (-1f * scale).sp,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            )
                        )
                        Text(
                            text = if (telemetry.obdConnected) "r/min" else "OBD-II",
                            color = ObsidianColors.DimSilver,
                            fontSize = (11f * scale).coerceAtLeast(8.5f).sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (0.8f * scale).sp
                        )
                    }
                }
            }

            // Borderless Minimalist Coolant & Voltage Readout
            val s = appStrings()
            val labelSize = if (isCompactWidth) 9.sp else 10.sp
            val valueSize = if (isCompactWidth) 10.sp else 11.sp
            val itemGap = if (isCompactWidth) 3.dp else 5.dp

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E1014))
                    .padding(horizontal = if (isCompactWidth) 8.dp else 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(itemGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.coolant,
                        color = ObsidianColors.DimSilver,
                        style = TextStyle(
                            fontSize = labelSize,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (telemetry.obdConnected) "${telemetry.coolantTempC}°C" else "--°C",
                        color = if (telemetry.isCoolantOverheat) ObsidianColors.CrimsonAlert else ObsidianColors.PureSilver,
                        style = TextStyle(
                            fontSize = valueSize,
                            fontWeight = FontWeight.SemiBold,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(itemGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.battery,
                        color = ObsidianColors.DimSilver,
                        style = TextStyle(
                            fontSize = labelSize,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (telemetry.obdConnected) "${String.format("%.1f", telemetry.batteryVoltage)}V" else "--V",
                        color = if (telemetry.isBatteryAlert) ObsidianColors.CrimsonAlert else ObsidianColors.PureSilver,
                        style = TextStyle(
                            fontSize = valueSize,
                            fontWeight = FontWeight.SemiBold,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun FontWeight.Companion.mediumWeight(isAlert: Boolean): FontWeight =
    if (isAlert) FontWeight.Bold else FontWeight.Medium

/**
 * Vector padlock icon rendered on Canvas: closed shackle when [locked] is true,
 * lifted/open shackle when [locked] is false.
 */
@Composable
private fun PadlockVectorIcon(
    locked: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeWidth = w * 0.13f

        // Padlock body (vertically balanced inside canvas bounds)
        val bodyTop = h * 0.44f
        val bodyHeight = h * 0.44f
        val bodyLeft = w * 0.16f
        val bodyWidth = w * 0.68f
        drawRoundRect(
            color = tint,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(width = strokeWidth)
        )

        // Keyhole dot centered inside padlock body
        drawCircle(
            color = tint,
            radius = w * 0.08f,
            center = Offset(w * 0.50f, bodyTop + bodyHeight * 0.52f)
        )

        // Shackle arc (closed when locked, raised/open on the right side when unlocked)
        val shackleLeft = w * 0.30f
        val shackleRight = w * 0.70f
        val shackleTop = h * 0.10f
        val shacklePath = Path().apply {
            moveTo(shackleLeft, bodyTop)
            lineTo(shackleLeft, h * 0.30f)
            cubicTo(
                shackleLeft, shackleTop,
                shackleRight, shackleTop,
                shackleRight, if (locked) h * 0.30f else h * 0.22f
            )
            if (locked) {
                lineTo(shackleRight, bodyTop)
            }
        }
        drawPath(
            path = shacklePath,
            color = tint,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
    }
}
