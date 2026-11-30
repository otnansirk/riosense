package id.bangsadigital.riosense.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.launcher.MediaSessionBridge
import id.bangsadigital.riosense.launcher.NowPlayingState
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlinx.coroutines.delay

private const val AUTO_COLLAPSE_MS = 6_000L
private const val TRACK_PEEK_MS = 3_500L
private val IslandBlack = Color(0xFF000000)

/**
 * iPhone "Dynamic Island" style now-playing pill.
 * - Hidden completely when no music session is active.
 * - Collapsed: album art + title + live equalizer. Tap to expand, long-press opens the music app.
 * - Expanded: art, title/artist, progress, prev / play-pause / next. Auto-collapses after a few seconds.
 * - Briefly peeks open when the track changes.
 * Used both inside RioSense and as the global overlay above other apps.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MusicIsland(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /**
     * Overlay window mode: reserve the expanded footprint for the whole expand/collapse animation so the
     * WindowManager window is resized only twice (before expanding, after collapsing) instead of every frame.
     */
    reserveExpandedSpace: Boolean = false
) {
    val context = LocalContext.current
    val nowPlaying by MediaSessionBridge.nowPlaying.collectAsState()
    val hasMusic = enabled && nowPlaying.hasActiveSession && nowPlaying.title.isNotBlank()

    var expanded by remember { mutableStateOf(false) }
    var lastInteractionMs by remember { mutableLongStateOf(0L) }
    fun touch() { lastInteractionMs = SystemClock.elapsedRealtime() }

    // Peek open briefly on a new track (like the iPhone island), then settle back
    var lastTrackKey by remember { mutableStateOf<String?>(null) }
    val trackKey = "${nowPlaying.packageName}|${nowPlaying.title}|${nowPlaying.artist}"
    LaunchedEffect(trackKey, hasMusic) {
        if (!hasMusic) {
            expanded = false
            return@LaunchedEffect
        }
        if (lastTrackKey != null && lastTrackKey != trackKey && !expanded) {
            expanded = true
            lastInteractionMs = SystemClock.elapsedRealtime() - (AUTO_COLLAPSE_MS - TRACK_PEEK_MS)
        }
        lastTrackKey = trackKey
    }
    LaunchedEffect(expanded, lastInteractionMs) {
        if (expanded) {
            val remaining = AUTO_COLLAPSE_MS - (SystemClock.elapsedRealtime() - lastInteractionMs)
            delay(remaining.coerceAtLeast(0L))
            expanded = false
        }
    }

    // Corner radius morphs smoothly with the size (pill 17dp -> card 26dp) instead of snapping
    val cornerRadius by animateDpAsState(
        targetValue = if (expanded) 26.dp else 17.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "islandCorner"
    )
    // Overlay mode keeps a constant window WIDTH while music is shown: a horizontal window resize makes
    // WindowManager re-center the window one frame after Compose relayouts, which looks like a jump to the left.
    var reserveWidth by remember { mutableStateOf(false) }
    LaunchedEffect(hasMusic, reserveExpandedSpace) {
        if (reserveExpandedSpace && hasMusic) {
            reserveWidth = true
        } else {
            if (reserveWidth) delay(260L) // let the exit animation finish first
            reserveWidth = false
        }
    }
    var reserveSpace by remember { mutableStateOf(false) }
    LaunchedEffect(expanded, reserveExpandedSpace) {
        if (!reserveExpandedSpace) {
            reserveSpace = false
        } else if (expanded) {
            reserveSpace = true
        } else {
            delay(520L) // let the collapse spring finish before the window shrinks back
            reserveSpace = false
        }
    }

    Box(
        modifier = modifier.then(
            when {
                reserveSpace -> Modifier.size(width = 360.dp, height = 210.dp) // only the height changes
                reserveWidth -> Modifier.width(360.dp)
                else -> Modifier
            }
        ),
        contentAlignment = Alignment.TopCenter
    ) {
    AnimatedVisibility(
        visible = hasMusic,
        enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.6f, animationSpec = spring(dampingRatio = 0.7f)),
        exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.6f)
    ) {
        AnimatedContent(
            targetState = expanded,
            transitionSpec = {
                (fadeIn(tween(200, delayMillis = 90)) togetherWith fadeOut(tween(90)))
                    .using(SizeTransform(clip = true) { _, _ ->
                        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                    })
            },
            label = "musicIslandMorph",
            modifier = Modifier
                .shadow(18.dp, RoundedCornerShape(cornerRadius), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(cornerRadius))
                .background(IslandBlack)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        touch()
                        expanded = !expanded
                    },
                    onLongClick = { MediaSessionBridge.openMusicApp(context) }
                )
        ) { isExpanded ->
            if (isExpanded) {
                ExpandedIsland(
                    state = nowPlaying,
                    onInteract = { touch() },
                    onPrev = { touch(); MediaSessionBridge.skipPrevious(context) },
                    onPlayPause = { touch(); MediaSessionBridge.togglePlayPause(context) },
                    onNext = { touch(); MediaSessionBridge.skipNext(context) },
                    onOpenApp = { MediaSessionBridge.openMusicApp(context) }
                )
            } else {
                CompactIsland(state = nowPlaying)
            }
        }
    }
    }
}

@Composable
private fun CompactIsland(state: NowPlayingState) {
    // Art + title hug the left edge, the equalizer hugs the right edge (no dead space when the title is short)
    Row(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 150.dp, max = 260.dp)
            .padding(start = 5.dp, end = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            AlbumArt(state = state, size = 24.dp, corner = 12.dp)
            Text(
                text = state.title,
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(9.dp))
        EqualizerBars(isPlaying = state.isPlaying, barHeight = 14.dp)
    }
}

@Composable
private fun ExpandedIsland(
    state: NowPlayingState,
    onInteract: () -> Unit,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpenApp: () -> Unit
) {
    // Live progress, extrapolated from the last playback update (no polling of the session)
    var progress by remember { mutableFloatStateOf(0f) }
    var positionMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state) {
        while (true) {
            val delta = if (state.isPlaying && state.lastPositionUpdateElapsedMs > 0L) {
                ((SystemClock.elapsedRealtime() - state.lastPositionUpdateElapsedMs) * state.playbackSpeed).toLong()
            } else 0L
            positionMs = if (state.durationMs > 0L) {
                (state.positionMs + delta).coerceIn(0L, state.durationMs)
            } else 0L
            progress = if (state.durationMs > 0L) positionMs.toFloat() / state.durationMs else 0f
            if (!state.isPlaying) break
            delay(500L)
        }
    }

    Column(
        modifier = Modifier
            .width(360.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.clickable { onOpenApp() }) {
                AlbumArt(state = state, size = 54.dp, corner = 12.dp)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = state.title,
                    color = ObsidianColors.PureSilver,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.artist.isNotBlank()) {
                    Text(
                        text = state.artist,
                        color = ObsidianColors.MutedSilver,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            EqualizerBars(isPlaying = state.isPlaying, barHeight = 18.dp)
        }

        if (state.durationMs > 0L) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = formatMs(positionMs),
                    color = ObsidianColors.DimSilver,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ObsidianColors.DarkGreyButton)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(ObsidianColors.ChampagneAccent)
                    )
                }
                Text(
                    text = "-" + formatMs((state.durationMs - positionMs).coerceAtLeast(0L)),
                    color = ObsidianColors.DimSilver,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IslandControl(onClick = onPrev, size = 40.dp) { SkipGlyph(forward = false) }
            IslandControl(onClick = onPlayPause, size = 48.dp) {
                if (state.isPlaying) PauseGlyph() else PlayGlyph()
            }
            IslandControl(onClick = onNext, size = 40.dp) { SkipGlyph(forward = true) }
        }
    }
}

@Composable
private fun AlbumArt(state: NowPlayingState, size: Dp, corner: Dp) {
    val art = state.albumArt
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(ObsidianColors.DarkGreyButton),
        contentAlignment = Alignment.Center
    ) {
        if (art != null && !art.isRecycled) {
            val image = remember(art) { art.asImageBitmap() }
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
            )
        } else {
            NoteGlyph(modifier = Modifier.size(size * 0.5f))
        }
    }
}

/** Four bouncing bars while playing; flat and dim while paused. */
@Composable
private fun EqualizerBars(isPlaying: Boolean, barHeight: Dp) {
    val transition = rememberInfiniteTransition(label = "islandEq")
    val phases = listOf(420, 560, 360, 500)
    val heights = phases.mapIndexed { i, ms ->
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(ms, delayMillis = i * 70, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eqBar$i"
        )
    }
    Canvas(modifier = Modifier.size(width = barHeight * 1.1f, height = barHeight)) {
        val count = 4
        val gap = size.width * 0.12f
        val barW = (size.width - gap * (count - 1)) / count
        repeat(count) { i ->
            val frac = if (isPlaying) heights[i].value else 0.22f
            val h = size.height * frac
            drawRoundRect(
                color = if (isPlaying) ObsidianColors.EmeraldNominal else ObsidianColors.DimSilver,
                topLeft = Offset(i * (barW + gap), (size.height - h) / 2f),
                size = Size(barW, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2f)
            )
        }
    }
}

@Composable
private fun IslandControl(onClick: () -> Unit, size: Dp, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.size(size * 0.46f)) { content() }
    }
}

@Composable
private fun PlayGlyph() {
    Canvas(modifier = Modifier.size(22.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.18f, size.height * 0.08f)
            lineTo(size.width * 0.92f, size.height * 0.5f)
            lineTo(size.width * 0.18f, size.height * 0.92f)
            close()
        }
        drawPath(path, ObsidianColors.PureSilver)
    }
}

@Composable
private fun PauseGlyph() {
    Canvas(modifier = Modifier.size(22.dp)) {
        val barW = size.width * 0.28f
        val r = androidx.compose.ui.geometry.CornerRadius(barW * 0.3f)
        drawRoundRect(ObsidianColors.PureSilver, Offset(size.width * 0.12f, size.height * 0.08f), Size(barW, size.height * 0.84f), r)
        drawRoundRect(ObsidianColors.PureSilver, Offset(size.width * 0.60f, size.height * 0.08f), Size(barW, size.height * 0.84f), r)
    }
}

@Composable
private fun SkipGlyph(forward: Boolean) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        fun tri(x0: Float) = Path().apply {
            if (forward) {
                moveTo(x0, h * 0.12f); lineTo(x0 + w * 0.42f, h * 0.5f); lineTo(x0, h * 0.88f)
            } else {
                moveTo(x0 + w * 0.42f, h * 0.12f); lineTo(x0, h * 0.5f); lineTo(x0 + w * 0.42f, h * 0.88f)
            }
            close()
        }
        drawPath(tri(w * 0.04f), ObsidianColors.ChampagneAccent)
        drawPath(tri(w * 0.46f), ObsidianColors.ChampagneAccent)
    }
}

@Composable
private fun NoteGlyph(modifier: Modifier) {
    Canvas(modifier = modifier) {
        val stroke = size.width * 0.1f
        drawLine(ObsidianColors.MutedSilver, Offset(size.width * 0.62f, size.height * 0.12f), Offset(size.width * 0.62f, size.height * 0.72f), stroke, StrokeCap.Round)
        drawLine(ObsidianColors.MutedSilver, Offset(size.width * 0.62f, size.height * 0.12f), Offset(size.width * 0.9f, size.height * 0.24f), stroke, StrokeCap.Round)
        drawCircle(ObsidianColors.MutedSilver, radius = size.width * 0.17f, center = Offset(size.width * 0.44f, size.height * 0.74f))
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = ms / 1000
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}
