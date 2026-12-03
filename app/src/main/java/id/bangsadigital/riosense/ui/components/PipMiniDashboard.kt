package id.bangsadigital.riosense.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.model.VehicleTelemetry
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import id.bangsadigital.riosense.ui.i18n.LocalAppLanguage
import id.bangsadigital.riosense.ui.theme.ObsidianColors

private const val PIP_RPM_MAX = 7000f

/**
 * Picture-in-Picture mini dashboard (16:9 window floating over Maps / Spotify).
 * Glanceable only: big speed + gear, RPM bar, coolant & battery, and the top alert (red) when any.
 * Everything scales with the PiP window size.
 */
@Composable
fun PipMiniDashboard(telemetry: VehicleTelemetry) {
    val isId = LocalAppLanguage.current == AppLanguage.ID
    val alerts = remember(telemetry, isId) { buildIslandAlerts(telemetry, isId) }
    val hasAlert = alerts.isNotEmpty()
    val bg by animateColorAsState(
        targetValue = if (hasAlert) Color(0xFF2A1013) else ObsidianColors.DeepObsidian,
        animationSpec = tween(300),
        label = "pipBg"
    )
    val rpmFraction by animateFloatAsState(
        targetValue = (telemetry.rpm / PIP_RPM_MAX).coerceIn(0f, 1f),
        animationSpec = tween(220),
        label = "pipRpm"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
    ) {
        // Base design is 240dp wide; scale fonts with the actual PiP window
        val scale = (maxWidth.value / 240f).coerceIn(0.75f, 1.8f)
        val obd = telemetry.obdConnected

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = (12 * scale).dp, vertical = (8 * scale).dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Speed + gear
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${telemetry.displaySpeedKmh}",
                            color = ObsidianColors.PureSilver,
                            fontSize = (38 * scale).sp,
                            lineHeight = (40 * scale).sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (obd) " km/h" else if (telemetry.gpsSignalActive) " km/h · GPS" else " km/h",
                            color = ObsidianColors.MutedSilver,
                            fontSize = (10 * scale).sp,
                            modifier = Modifier.padding(bottom = (6 * scale).dp)
                        )
                    }
                    Text(
                        text = if (obd) ((if (isId) "Gigi " else "Gear ") + telemetry.gear) else "OBD-II Standby",
                        color = if (obd) ObsidianColors.ChampagneAccent else ObsidianColors.DimSilver,
                        fontSize = (10 * scale).sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                // Coolant + battery
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy((3 * scale).dp)
                ) {
                    PipMetric(
                        label = "Coolant",
                        value = if (obd) "${telemetry.coolantTempC}°C" else "--°C",
                        warn = telemetry.isCoolantOverheat,
                        scale = scale
                    )
                    PipMetric(
                        label = if (isId) "Aki" else "Battery",
                        value = if (obd && telemetry.batteryVoltage > 0f) String.format("%.1fV", telemetry.batteryVoltage) else "--V",
                        warn = telemetry.isBatteryAlert,
                        scale = scale
                    )
                }
            }

            // RPM bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((6 * scale).dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height((3 * scale).dp)
                        .clip(RoundedCornerShape(50))
                        .background(ObsidianColors.DarkGreyButton)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(rpmFraction)
                            .fillMaxHeight()
                            .background(if (rpmFraction > 0.85f) ObsidianColors.CrimsonAlert else ObsidianColors.ChampagneAccent)
                    )
                }
                Text(
                    text = if (obd) "${telemetry.rpm} rpm" else "-- rpm",
                    color = ObsidianColors.DimSilver,
                    fontSize = (8.5f * scale).sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            // Top alert line (only when there is one)
            if (hasAlert) {
                val blink = rememberInfiniteTransition(label = "pipAlertBlink")
                val dotAlpha by blink.animateFloat(
                    initialValue = 1f,
                    targetValue = 0.15f,
                    animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                    label = "pipAlertDot"
                )
                Row(
                    modifier = Modifier.padding(top = (5 * scale).dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((6 * scale).dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size((6 * scale).dp)
                            .graphicsLayer { alpha = dotAlpha }
                            .clip(CircleShape)
                            .background(ObsidianColors.CrimsonAlert)
                    )
                    Text(
                        text = alerts.first().text + if (alerts.size > 1) "  +${alerts.size - 1}" else "",
                        color = ObsidianColors.PureSilver,
                        fontSize = (9.5f * scale).sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PipMetric(label: String, value: String, warn: Boolean, scale: Float) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((5 * scale).dp)
    ) {
        Text(
            text = label,
            color = ObsidianColors.DimSilver,
            fontSize = (8.5f * scale).sp
        )
        Text(
            text = value,
            color = if (warn) ObsidianColors.CrimsonAlert else ObsidianColors.PureSilver,
            fontSize = (11 * scale).sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
