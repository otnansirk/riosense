package id.bangsadigital.riosense.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import id.bangsadigital.riosense.voice.WakeWordSignals
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Inline voice recording UI, like fingerprint enrollment: a ring of sound bars moves with your voice
 * and fills green as each sample is accepted; a sample that doesn't match flashes red, then stays grey.
 */
@Composable
fun VoiceEnrollContent(
    enrollment: WakeWordSignals.Enrollment,
    isIdLang: Boolean,
    onCancel: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val micLevel by WakeWordSignals.micLevel.collectAsState()
    val fill by animateFloatAsState(
        targetValue = enrollment.captured.toFloat() / enrollment.needed,
        animationSpec = tween(650),
        label = "enrollFill"
    )
    val level by animateFloatAsState(targetValue = micLevel, animationSpec = tween(90), label = "enrollLevel")

    // Red flash for each rejected sample
    val redFlash = remember { Animatable(0f) }
    var lastRejects by remember { mutableStateOf(enrollment.rejects) }
    LaunchedEffect(enrollment.rejects) {
        if (enrollment.rejects != lastRejects) {
            lastRejects = enrollment.rejects
            redFlash.snapTo(1f)
            redFlash.animateTo(0f, tween(900))
        }
    }
    // Finished: hold the full green ring briefly, then close (the voice is already saved)
    LaunchedEffect(enrollment.done) {
        if (enrollment.done) {
            kotlinx.coroutines.delay(1_300)
            onFinished()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (compact) 20.dp else 24.dp,
                vertical = if (compact) 14.dp else 20.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = if (isIdLang) "Ucapkan kata panggil ${enrollment.needed}×" else "Say your wake phrase ${enrollment.needed}×",
            color = ObsidianColors.PureSilver,
            fontSize = if (compact) 14.5.sp else 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(if (compact) 2.dp else 4.dp))
        Text(
            text = if (isIdLang) "Bebas pakai kata apa saja, misal \"Hey Rio\" (2–4 suku kata)"
            else "Use any 2–4 syllable phrase you like, e.g. \"Hey Rio\"",
            color = ObsidianColors.MutedSilver,
            fontSize = if (compact) 10.5.sp else 11.sp,
            lineHeight = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(if (compact) 10.dp else 16.dp))
        Box(contentAlignment = Alignment.Center) {
            VoiceRing(
                fill = fill,
                level = if (enrollment.done) 0f else level,
                redSegment = if (enrollment.done) null else enrollment.captured.toFloat() / enrollment.needed to
                    (enrollment.captured + 1f) / enrollment.needed,
                redAlpha = redFlash.value,
                modifier = Modifier.size(if (compact) 120.dp else 170.dp)
            )
            CenterGlyph(
                done = enrollment.done,
                modifier = Modifier.size(if (compact) 32.dp else 44.dp)
            )
        }
        Spacer(modifier = Modifier.height(if (compact) 8.dp else 14.dp))
        Text(
            text = when {
                enrollment.done -> if (isIdLang) "Suara dikenali" else "Voice learned"
                redFlash.value > 0.05f -> if (isIdLang) "Kurang jelas, ulangi" else "Not clear, say it again"
                enrollment.captured == 0 -> if (isIdLang) "Bicara dengan suara biasa" else "Speak normally"
                else -> if (isIdLang) "Bagus, ucapkan lagi" else "Good, say it again"
            },
            color = when {
                enrollment.done -> ObsidianColors.EmeraldNominal
                redFlash.value > 0.05f -> ObsidianColors.CrimsonAlert
                else -> ObsidianColors.MutedSilver
            },
            fontSize = if (compact) 11.5.sp else 12.sp
        )
        Spacer(modifier = Modifier.height(if (compact) 8.dp else 14.dp))
        if (!enrollment.done) {
            ObsidianTextAction(
                text = if (isIdLang) "Batal" else "Cancel",
                onClick = onCancel,
                color = ObsidianColors.MutedSilver
            )
        } else {
            Spacer(modifier = Modifier.height(if (compact) 14.dp else 18.dp))
        }
    }
}

/**
 * Voice recording modal wrapper around [VoiceEnrollContent].
 */
@Composable
fun VoiceEnrollDialog(
    enrollment: WakeWordSignals.Enrollment,
    isIdLang: Boolean,
    onCancel: () -> Unit,
    onFinished: () -> Unit
) {
    // Modal closed mid-recording: stop recording too
    val latestCancel by rememberUpdatedState(onCancel)
    DisposableEffect(Unit) { onDispose { latestCancel() } }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnClickOutside = false)
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .background(ObsidianColors.ObsidianPanel, RoundedCornerShape(16.dp))
                .padding(vertical = 2.dp)
        ) {
            VoiceEnrollContent(
                enrollment = enrollment,
                isIdLang = isIdLang,
                onCancel = onCancel,
                onFinished = onFinished
            )
        }
    }
}

private val RingGrey = Color(0xFF2C313B)
private val RingGreen = ObsidianColors.EmeraldNominal
private val RingRed = ObsidianColors.CrimsonAlert

/** Radial sound bars: length follows the voice; colour = accepted share (green, clockwise from top). */
@Composable
private fun VoiceRing(
    fill: Float,
    level: Float,
    redSegment: Pair<Float, Float>?,
    redAlpha: Float,
    modifier: Modifier = Modifier
) {
    val idle = rememberInfiniteTransition(label = "ringIdle")
    val phase by idle.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2_400, easing = LinearEasing)),
        label = "ringPhase"
    )
    Canvas(modifier = modifier) {
        val bars = 56
        val center = Offset(size.width / 2, size.height / 2)
        val inner = size.minDimension * 0.30f
        val maxLen = size.minDimension * 0.18f
        val stroke = size.minDimension * 0.022f
        for (i in 0 until bars) {
            val t = i.toFloat() / bars
            val angle = -PI / 2 + 2 * PI * t
            // Organic "voice" shape: a few waves per ring, breathing a little even when quiet
            val wave = 0.5f + 0.5f * sin(i * 0.9f + phase * 2f) * cos(i * 0.37f - phase)
            val len = maxLen * (0.16f + 0.10f * wave + level * (0.35f + 0.65f * wave))
            var color = if (t < fill) RingGreen else RingGrey
            if (redSegment != null && redAlpha > 0f && t >= redSegment.first && t < redSegment.second) {
                color = lerp(color, RingRed, redAlpha)
            }
            val dir = Offset(cos(angle).toFloat(), sin(angle).toFloat())
            drawLine(
                color = color,
                start = center + dir * inner,
                end = center + dir * (inner + len),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

/** Small mic drawn in the ring centre; a check mark once finished. */
@Composable
private fun CenterGlyph(done: Boolean, modifier: Modifier = Modifier) {
    val color = if (done) RingGreen else ObsidianColors.ChampagneAccent
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = w * 0.07f
        if (done) {
            drawLine(color, Offset(w * 0.22f, h * 0.52f), Offset(w * 0.42f, h * 0.72f), s, StrokeCap.Round)
            drawLine(color, Offset(w * 0.42f, h * 0.72f), Offset(w * 0.80f, h * 0.30f), s, StrokeCap.Round)
            return@Canvas
        }
        // capsule
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.38f, h * 0.12f),
            size = Size(w * 0.24f, h * 0.44f),
            cornerRadius = CornerRadius(w * 0.12f)
        )
        // holder arc + stem
        drawArc(
            color = color,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.27f, h * 0.30f),
            size = Size(w * 0.46f, h * 0.40f),
            style = Stroke(width = s * 0.8f, cap = StrokeCap.Round)
        )
        drawLine(color, Offset(w * 0.5f, h * 0.70f), Offset(w * 0.5f, h * 0.84f), s * 0.8f, StrokeCap.Round)
    }
}
