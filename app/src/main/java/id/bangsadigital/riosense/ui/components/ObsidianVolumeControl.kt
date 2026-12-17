package id.bangsadigital.riosense.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import id.bangsadigital.riosense.audio.HeadUnitVolumeController
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlin.math.roundToInt

private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"

/**
 * Monochrome Obsidian media stream volume slider designed for glanceable in-car touch control:
 * large drag/tap bar, speaker mute toggle on the left, +10% step icon on the right, and live hardware sync.
 */
@Composable
fun ObsidianVolumeSlider(
    onInteract: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val volState by HeadUnitVolumeController.state.collectAsState()

    DisposableEffect(context) {
        HeadUnitVolumeController.refreshFromSystem(context)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                HeadUnitVolumeController.refreshFromSystem(context)
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(ACTION_VOLUME_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val effectiveMuted = volState.muted || volState.percent <= 0
    val pct = if (effectiveMuted) 0 else volState.percent.coerceIn(0, 100)
    val fraction = (pct / 100f).coerceIn(0f, 1f)

    var trackWidthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val knobSizePx = with(density) { 12.dp.roundToPx() }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    onInteract()
                    HeadUnitVolumeController.toggleMute(context)
                },
            contentAlignment = Alignment.Center
        ) {
            VolumeSpeakerGlyph(
                high = false,
                muted = effectiveMuted,
                tint = if (effectiveMuted) ObsidianColors.DimSilver else ObsidianColors.MutedSilver,
                modifier = Modifier.size(16.dp)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
                .onSizeChanged { trackWidthPx = it.width }
                .pointerInput(context) {
                    detectTapGestures { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val f = (offset.x / w).coerceIn(0f, 1f)
                        onInteract()
                        HeadUnitVolumeController.setPercent(context, (f * 100f).roundToInt())
                    }
                }
                .pointerInput(context) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val f = (startOffset.x / w).coerceIn(0f, 1f)
                            onInteract()
                            HeadUnitVolumeController.setPercent(context, (f * 100f).roundToInt())
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val f = (change.position.x / w).coerceIn(0f, 1f)
                            onInteract()
                            HeadUnitVolumeController.setPercent(context, (f * 100f).roundToInt())
                        }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(ObsidianColors.DarkGreyButton)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .background(ObsidianColors.ChampagneAccent)
                )
            }
            if (trackWidthPx > 0) {
                val usablePx = (trackWidthPx - knobSizePx).coerceAtLeast(0)
                val knobOffsetX = (usablePx * fraction).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(knobOffsetX, 0) }
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(ObsidianColors.PureSilver)
                )
            }
        }

        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    onInteract()
                    HeadUnitVolumeController.stepBy(context, +10)
                },
            contentAlignment = Alignment.Center
        ) {
            VolumeSpeakerGlyph(
                high = true,
                muted = false,
                tint = ObsidianColors.ChampagneAccent,
                modifier = Modifier.size(16.dp)
            )
        }

        Text(
            text = "$pct%",
            color = ObsidianColors.MutedSilver,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 32.dp)
        )
    }
}

@Composable
private fun VolumeSpeakerGlyph(
    high: Boolean,
    muted: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = (w * 0.11f).coerceAtLeast(1.4f)

        val body = Path().apply {
            moveTo(w * 0.12f, h * 0.38f)
            lineTo(w * 0.28f, h * 0.38f)
            lineTo(w * 0.50f, h * 0.20f)
            lineTo(w * 0.50f, h * 0.80f)
            lineTo(w * 0.28f, h * 0.62f)
            lineTo(w * 0.12f, h * 0.62f)
            close()
        }
        drawPath(body, color = tint, style = Stroke(width = stroke, join = StrokeJoin.Round))

        if (muted) {
            drawLine(
                color = tint,
                start = Offset(w * 0.64f, h * 0.34f),
                end = Offset(w * 0.88f, h * 0.66f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.88f, h * 0.34f),
                end = Offset(w * 0.64f, h * 0.66f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        } else {
            val innerArc = Path().apply {
                moveTo(w * 0.63f, h * 0.36f)
                quadraticBezierTo(w * 0.72f, h * 0.50f, w * 0.63f, h * 0.64f)
            }
            drawPath(innerArc, color = tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
            if (high) {
                val outerArc = Path().apply {
                    moveTo(w * 0.76f, h * 0.24f)
                    quadraticBezierTo(w * 0.90f, h * 0.50f, w * 0.76f, h * 0.76f)
                }
                drawPath(outerArc, color = tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
            }
        }
    }
}
