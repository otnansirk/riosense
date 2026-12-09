package id.bangsadigital.riosense.ui.components

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.ui.TopBarVoiceMicButton
import id.bangsadigital.riosense.launcher.IconStyler
import id.bangsadigital.riosense.launcher.InstalledAppsRepository
import id.bangsadigital.riosense.launcher.MediaSessionBridge
import id.bangsadigital.riosense.launcher.NowPlayingState
import id.bangsadigital.riosense.launcher.WeatherRepository
import id.bangsadigital.riosense.launcher.WeatherSnapshot
import id.bangsadigital.riosense.model.AppDrawerBackground
import id.bangsadigital.riosense.model.AppIconSize
import id.bangsadigital.riosense.model.BackgroundTarget
import id.bangsadigital.riosense.model.DockDisplayMode
import id.bangsadigital.riosense.model.DockPosition
import id.bangsadigital.riosense.model.DockSize
import id.bangsadigital.riosense.model.InstalledAppInfo
import id.bangsadigital.riosense.model.LauncherSettings
import id.bangsadigital.riosense.model.MaintenanceState
import id.bangsadigital.riosense.model.OdometerSource
import id.bangsadigital.riosense.model.ResolvedAppDrawerItem
import id.bangsadigital.riosense.model.VehicleTelemetry
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import id.bangsadigital.riosense.ui.i18n.AppStrings
import id.bangsadigital.riosense.ui.i18n.LocalAppLanguage
import id.bangsadigital.riosense.ui.i18n.appStrings
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Page 0 (Swipe Right from Home): Borderless Apple + Nothing OS Dot-Matrix Obsidian Bento Hub
 * featuring Dot-Matrix Clock & Weekly Calendar, Live Music Player, Cached Weather, and Vehicle Snapshot.
 */
@Composable
fun LauncherWidgetsPage(
    telemetry: VehicleTelemetry,
    maintenance: MaintenanceState,
    onOpenControlsTab: (ControlsTab) -> Unit,
    onBackToHome: () -> Unit,
    modifier: Modifier = Modifier,
    isPageVisible: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = appStrings()
    val isId = LocalAppLanguage.current == AppLanguage.ID
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var isSystemMusicActive by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            val millisIntoMinute = nowMs % 60_000L
            delay((60_000L - millisIntoMinute).coerceAtLeast(1000L))
        }
    }

    LaunchedEffect(Unit) {
        MediaSessionBridge.refresh(context)
        WeatherRepository.refreshIfStale(context)
    }

    LaunchedEffect(isPageVisible, context) {
        if (!isPageVisible) {
            isSystemMusicActive = false
            return@LaunchedEffect
        }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        while (true) {
            isSystemMusicActive = audioManager?.isMusicActive == true
            delay(700L)
        }
    }

    val nowPlaying by MediaSessionBridge.nowPlaying.collectAsState()
    val isAudioActive = nowPlaying.isPlaying || isSystemMusicActive
    var trackProgress by remember { mutableStateOf(0f) }

    LaunchedEffect(isPageVisible, nowPlaying) {
        fun computeProgress(): Float {
            if (nowPlaying.durationMs <= 0L) return 0f
            val delta = if (nowPlaying.isPlaying && nowPlaying.lastPositionUpdateElapsedMs > 0L) {
                ((SystemClock.elapsedRealtime() - nowPlaying.lastPositionUpdateElapsedMs) * nowPlaying.playbackSpeed)
                    .toLong()
                    .coerceAtLeast(0L)
            } else {
                0L
            }
            val pos = (nowPlaying.positionMs + delta).coerceIn(0L, nowPlaying.durationMs)
            return (pos.toFloat() / nowPlaying.durationMs.toFloat()).coerceIn(0f, 1f)
        }

        trackProgress = computeProgress()
        while (isPageVisible && nowPlaying.isPlaying && nowPlaying.durationMs > 0L) {
            delay(500L)
            trackProgress = computeProgress()
        }
    }

    val weatherState by WeatherRepository.weather.collectAsState()
    val weather = weatherState ?: remember { WeatherRepository.loadCached(context) }

    val timeStr = remember(nowMs) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMs))
    }
    val dateStr = remember(nowMs) {
        SimpleDateFormat("EEEE, dd MMM yyyy", Locale.getDefault()).format(Date(nowMs))
    }

    val dueCount = remember(maintenance) { maintenance.dueOrOverdueItems().size }
    val odoText = remember(maintenance.currentOdometerKm) {
        NumberFormat.getIntegerInstance(Locale.US).format(maintenance.currentOdometerKm)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Minimal Borderless Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = s.widgetsTitle,
                    color = ObsidianColors.PureSilver,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp
                )
                Text(
                    text = s.widgetsSubtitle,
                    color = ObsidianColors.DimSilver,
                    fontSize = 10.sp
                )
            }
            LauncherHomeIconButton(onClick = onBackToHome)
        }

        // Borderless 2x2 Apple + Nothing Dot-Matrix Bento Grid
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 10.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // LEFT COLUMN: Tight Clock (top) + Live Music Player (bottom)
            Column(
                modifier = Modifier
                    .width(234.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                RioSenseClockWidgetCard(
                    timeStr = timeStr,
                    dateStr = dateStr,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.46f)
                )

                RioSenseMusicWidgetCard(
                    nowPlaying = nowPlaying,
                    isAudioActive = isAudioActive,
                    isPageVisible = isPageVisible,
                    trackProgress = trackProgress,
                    isId = isId,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.54f)
                )
            }

            // RIGHT COLUMN: Dot-Matrix Weather (top) + Borderless Vehicle Snapshot (bottom)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                RioSenseWeatherWidgetCard(
                    weather = weather,
                    isId = isId,
                    onRefresh = {
                        scope.launch { WeatherRepository.refreshIfStale(context, force = true) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.54f)
                )

                RioSenseVehicleWidgetCard(
                    telemetry = telemetry,
                    dueCount = dueCount,
                    odoText = odoText,
                    odometerSynced = maintenance.odometerSynced,
                    odometerSource = maintenance.odometerSource,
                    s = s,
                    onOpenControlsTab = onOpenControlsTab,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.46f)
                )
            }
        }
    }
}

@Composable
internal fun RioSenseClockWidgetCard(
    timeStr: String,
    dateStr: String,
    modifier: Modifier = Modifier
) {
    ObsidianWidgetCard(modifier = modifier) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val maxDotByW = (maxWidth.value / 33f).dp
            val maxDotByH = (maxHeight.value / 15f).dp
            val dotSize = minOf(maxDotByW, maxDotByH).coerceIn(3.2.dp, 6.4.dp)
            val dotGap = dotSize * 0.37f
            val charGap = dotSize * 1.2f
            val showDate = maxHeight >= 52.dp
            val compactHeight = maxHeight < 90.dp

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                DotMatrixText(
                    text = timeStr,
                    dotSize = dotSize,
                    dotGap = dotGap,
                    charGap = charGap,
                    color = ObsidianColors.PureSilver
                )
                if (showDate) {
                    Spacer(modifier = Modifier.height(if (compactHeight) 4.dp else 8.dp))
                    Text(
                        text = dateStr,
                        color = ObsidianColors.MutedSilver,
                        fontSize = if (compactHeight) 10.5.sp else 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun RioSenseMusicWidgetCard(
    nowPlaying: NowPlayingState,
    isAudioActive: Boolean,
    isPageVisible: Boolean,
    trackProgress: Float,
    isId: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    ObsidianWidgetCard(modifier = modifier) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val showSpectrum = maxHeight >= 104.dp
            val showArtist = maxHeight >= 66.dp
            val artSize = if (maxHeight < 78.dp) 44.dp else 62.dp

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = if (showSpectrum) Arrangement.SpaceBetween else Arrangement.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(artSize)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF191D27))
                            .clickable { MediaSessionBridge.openMusicApp(context) },
                        contentAlignment = Alignment.Center
                    ) {
                        val art = nowPlaying.albumArt
                        if (art != null) {
                            Image(
                                bitmap = art.asImageBitmap(),
                                contentDescription = nowPlaying.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Canvas(modifier = Modifier.size(artSize * 0.52f)) {
                                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                                drawCircle(
                                    color = ObsidianColors.DimSilver.copy(alpha = 0.45f),
                                    radius = size.minDimension * 0.46f,
                                    center = c,
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                                drawCircle(
                                    color = ObsidianColors.MutedSilver.copy(alpha = 0.65f),
                                    radius = size.minDimension * 0.24f,
                                    center = c,
                                    style = Stroke(width = 1.2.dp.toPx())
                                )
                                drawCircle(
                                    color = ObsidianColors.PureSilver,
                                    radius = size.minDimension * 0.08f,
                                    center = c
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(if (showArtist) 5.dp else 2.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = nowPlaying.title.ifBlank {
                                    if (isId) "Pemutar Musik" else "Now Playing"
                                },
                                color = ObsidianColors.PureSilver,
                                fontSize = 13.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (showArtist) {
                                if (!nowPlaying.hasListenerPermission) {
                                    Text(
                                        text = if (isId) "Aktifkan info lagu live ›" else "Enable live track info ›",
                                        color = ObsidianColors.CobaltAccent,
                                        fontSize = 10.5.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.clickable {
                                            MediaSessionBridge.openNotificationListenerSettings(context)
                                        }
                                    )
                                } else {
                                    Text(
                                        text = nowPlaying.artist.ifBlank {
                                            "Spotify · YouTube Music"
                                        },
                                        color = ObsidianColors.MutedSilver,
                                        fontSize = 10.5.sp,
                                        lineHeight = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { MediaSessionBridge.skipPrevious(context) },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.size(13.dp)) {
                                    val w = size.width
                                    val h = size.height
                                    drawLine(
                                        color = ObsidianColors.ChampagneAccent,
                                        start = Offset(w * 0.18f, h * 0.22f),
                                        end = Offset(w * 0.18f, h * 0.78f),
                                        strokeWidth = 1.7.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                    val tri = Path().apply {
                                        moveTo(w * 0.84f, h * 0.20f)
                                        lineTo(w * 0.34f, h * 0.50f)
                                        lineTo(w * 0.84f, h * 0.80f)
                                        close()
                                    }
                                    drawPath(tri, color = ObsidianColors.ChampagneAccent)
                                }
                            }

                            MusicPlayPauseProgressButton(
                                isPlaying = isAudioActive,
                                progress = trackProgress,
                                hasDuration = nowPlaying.durationMs > 0L,
                                onClick = { MediaSessionBridge.togglePlayPause(context) }
                            )

                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { MediaSessionBridge.skipNext(context) },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.size(13.dp)) {
                                    val w = size.width
                                    val h = size.height
                                    val tri = Path().apply {
                                        moveTo(w * 0.16f, h * 0.20f)
                                        lineTo(w * 0.66f, h * 0.50f)
                                        lineTo(w * 0.16f, h * 0.80f)
                                        close()
                                    }
                                    drawPath(tri, color = ObsidianColors.ChampagneAccent)
                                    drawLine(
                                        color = ObsidianColors.ChampagneAccent,
                                        start = Offset(w * 0.82f, h * 0.22f),
                                        end = Offset(w * 0.82f, h * 0.78f),
                                        strokeWidth = 1.7.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                }

                if (showSpectrum) {
                    DotMatrixAudioSpectrum(
                        isPlaying = isAudioActive,
                        isVisible = isPageVisible,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun RioSenseWeatherWidgetCard(
    weather: WeatherSnapshot,
    isId: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    ObsidianWidgetCard(
        modifier = modifier,
        onClick = onRefresh
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val showForecast = maxWidth >= 235.dp && maxHeight >= 108.dp
            val showLocationRight = maxWidth >= 210.dp

            if (showForecast) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DotMatrixWeatherIcon(
                                condition = weather.condition,
                                modifier = Modifier.size(38.dp)
                            )
                            DotMatrixText(
                                text = if (weather.isLiveFetched) "${weather.tempC}°" else "--°",
                                dotSize = 3.5.dp,
                                dotGap = 1.4.dp,
                                charGap = 4.5.dp,
                                color = ObsidianColors.PureSilver
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (weather.isLiveFetched) "H ${weather.highC}°" else "H --°",
                                    color = ObsidianColors.MutedSilver,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = if (weather.isLiveFetched) "L ${weather.lowC}°" else "L --°",
                                    color = ObsidianColors.DimSilver,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        if (showLocationRight) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (weather.isLiveFetched) {
                                        weather.locationName.ifBlank { if (isId) "Lokasi Anda" else "Current Location" }
                                    } else {
                                        if (isId) "Menunggu GPS" else "Waiting for GPS"
                                    },
                                    color = ObsidianColors.PureSilver,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (weather.isLiveFetched) {
                                        if (isId) weather.conditionLabelId else weather.conditionLabelEn
                                    } else {
                                        if (isId) "Ketuk untuk muat cuaca" else "Tap to fetch weather"
                                    },
                                    color = ObsidianColors.MutedSilver,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (weather.isLiveFetched && weather.daily.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            weather.daily.take(5).forEach { day ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = day.dayLabel,
                                        color = ObsidianColors.DimSilver,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    DotMatrixWeatherIcon(
                                        condition = day.condition,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "${day.highC}°",
                                        color = ObsidianColors.PureSilver,
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${day.lowC}°",
                                        color = ObsidianColors.DimSilver,
                                        fontSize = 9.5.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = if (isId) {
                                    "Aktifkan GPS & internet lalu ketuk untuk memuat prakiraan cuaca"
                                } else {
                                    "Enable GPS & internet, then tap to load weather forecast"
                                },
                                color = ObsidianColors.DimSilver,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DotMatrixWeatherIcon(
                            condition = weather.condition,
                            modifier = Modifier.size(34.dp)
                        )
                        DotMatrixText(
                            text = if (weather.isLiveFetched) "${weather.tempC}°" else "--°",
                            dotSize = 3.4.dp,
                            dotGap = 1.3.dp,
                            charGap = 4.2.dp,
                            color = ObsidianColors.PureSilver
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (weather.isLiveFetched) {
                            val cityLabel = weather.locationName.ifBlank { if (isId) "Lokasi" else "Location" }
                            "$cityLabel · H ${weather.highC}° / L ${weather.lowC}°"
                        } else {
                            if (isId) "Ketuk untuk muat cuaca" else "Tap to fetch weather"
                        },
                        color = ObsidianColors.MutedSilver,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun RioSenseVehicleWidgetCard(
    telemetry: VehicleTelemetry,
    dueCount: Int,
    odoText: String,
    odometerSynced: Boolean = true,
    odometerSource: OdometerSource = OdometerSource.OBD,
    s: AppStrings,
    onOpenControlsTab: (ControlsTab) -> Unit,
    onSyncOdometer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    ObsidianWidgetCard(modifier = modifier) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val showInlineMetrics = maxWidth >= 240.dp
            val showCompactMetrics = !showInlineMetrics && maxHeight >= 100.dp

            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (!odometerSynced) {
                                    Modifier.clickable { onSyncOdometer() }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 2.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = if (showInlineMetrics) "ODOMETER · KIA RIO UB" else "KIA RIO UB",
                            color = ObsidianColors.DimSilver,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.7.sp
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DotMatrixText(
                                text = if (odometerSynced) odoText else "0",
                                dotSize = if (showInlineMetrics) 2.4.dp else 2.0.dp,
                                dotGap = 0.9.dp,
                                charGap = 2.8.dp,
                                color = ObsidianColors.PureSilver
                            )
                            Text(
                                text = "KM",
                                color = ObsidianColors.MutedSilver,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (!odometerSynced) {
                                Text(
                                    text = s.odoNeedSync.uppercase(),
                                    color = ObsidianColors.AmberCaution,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                Text(
                                    text = if (odometerSource == OdometerSource.OBD) s.odoSourceObd else s.odoSourceGps,
                                    color = if (odometerSource == OdometerSource.OBD) ObsidianColors.EmeraldNominal else ObsidianColors.CobaltAccent,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (showInlineMetrics) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            BorderlessTelemetryMetric(
                                label = s.coolant.uppercase(),
                                value = if (telemetry.obdConnected) "${telemetry.coolantTempC}°C" else "--°C",
                                accent = if (telemetry.isCoolantOverheat) ObsidianColors.CrimsonAlert else if (telemetry.obdConnected) ObsidianColors.EmeraldNominal else ObsidianColors.DimSilver
                            )
                            BorderlessTelemetryMetric(
                                label = s.battery.uppercase(),
                                value = if (telemetry.obdConnected) String.format("%.1fV", telemetry.batteryVoltage) else "--V",
                                accent = if (telemetry.isBatteryAlert) ObsidianColors.CrimsonAlert else if (telemetry.obdConnected) ObsidianColors.PureSilver else ObsidianColors.DimSilver
                            )
                            BorderlessTelemetryMetric(
                                label = s.serviceTitle.uppercase(),
                                value = if (dueCount == 0) s.statusAllOk else s.statusDueSoon(dueCount),
                                accent = if (dueCount == 0) ObsidianColors.EmeraldNominal else ObsidianColors.AmberCaution
                            )
                        }
                    }
                }

                if (showCompactMetrics) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BorderlessTelemetryMetric(
                            label = s.coolant.uppercase(),
                            value = if (telemetry.obdConnected) "${telemetry.coolantTempC}°C" else "--°C",
                            accent = if (telemetry.isCoolantOverheat) ObsidianColors.CrimsonAlert else if (telemetry.obdConnected) ObsidianColors.EmeraldNominal else ObsidianColors.DimSilver
                        )
                        BorderlessTelemetryMetric(
                            label = s.battery.uppercase(),
                            value = if (telemetry.obdConnected) String.format("%.1fV", telemetry.batteryVoltage) else "--V",
                            accent = if (telemetry.isBatteryAlert) ObsidianColors.CrimsonAlert else ObsidianColors.PureSilver
                        )
                    }
                }

                Spacer(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 10.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        ControlsTab.SERVICE,
                        ControlsTab.TRIP_HISTORY,
                        ControlsTab.SETTINGS
                    ).forEach { tab ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { onOpenControlsTab(tab) },
                            contentAlignment = Alignment.Center
                        ) {
                            QuickJumpVectorIcon(
                                tab = tab,
                                showAlertDot = tab == ControlsTab.SERVICE && dueCount > 0,
                                tint = ObsidianColors.MutedSilver
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ObsidianWidgetCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .shadow(
                elevation = 14.dp,
                shape = shape,
                ambientColor = Color.Black,
                spotColor = Color.Black
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF14171F), Color(0xFF0C0E13))
                )
            )
            .then(
                if (onClick != null) Modifier.clickable { onClick() } else Modifier
            )
            .padding(16.dp),
        content = content
    )
}

@Composable
internal fun MusicPlayPauseProgressButton(
    isPlaying: Boolean,
    progress: Float,
    hasDuration: Boolean,
    onClick: () -> Unit
) {
    val sweepStartAngle = if (isPlaying && !hasDuration) {
        val transition = rememberInfiniteTransition(label = "musicRingSweep")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "musicRingAngle"
        )
        angle
    } else {
        -90f
    }

    Box(
        modifier = Modifier
            .size(36.dp)
            .aspectRatio(1f)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val ringStrokePx = 2.2.dp.toPx()
            val diameter = (minOf(size.width, size.height) - ringStrokePx).coerceAtLeast(1f)
            val left = (size.width - diameter) * 0.5f
            val top = (size.height - diameter) * 0.5f
            val arcTopLeft = Offset(left, top)
            val arcSize = Size(diameter, diameter)

            drawArc(
                color = Color(0xFF252A36),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = ringStrokePx)
            )

            val clampedProgress = progress.coerceIn(0f, 1f)
            if (hasDuration && clampedProgress > 0.001f) {
                drawArc(
                    color = ObsidianColors.PureSilver,
                    startAngle = -90f,
                    sweepAngle = 360f * clampedProgress,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = ringStrokePx, cap = StrokeCap.Round)
                )
            } else if (isPlaying) {
                drawArc(
                    color = ObsidianColors.CobaltAccent.copy(alpha = 0.85f),
                    startAngle = sweepStartAngle,
                    sweepAngle = 85f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = ringStrokePx, cap = StrokeCap.Round)
                )
            }
        }

        Canvas(modifier = Modifier.size(16.dp)) {
            val w = size.width
            val h = size.height
            if (isPlaying) {
                val barW = w * 0.22f
                drawRoundRect(
                    color = ObsidianColors.PureSilver,
                    topLeft = Offset(w * 0.22f, h * 0.16f),
                    size = Size(barW, h * 0.68f),
                    cornerRadius = CornerRadius(2.dp.toPx())
                )
                drawRoundRect(
                    color = ObsidianColors.PureSilver,
                    topLeft = Offset(w * 0.56f, h * 0.16f),
                    size = Size(barW, h * 0.68f),
                    cornerRadius = CornerRadius(2.dp.toPx())
                )
            } else {
                val tri = Path().apply {
                    moveTo(w * 0.28f, h * 0.14f)
                    lineTo(w * 0.88f, h * 0.50f)
                    lineTo(w * 0.28f, h * 0.86f)
                    close()
                }
                drawPath(tri, color = ObsidianColors.PureSilver)
            }
        }
    }
}

@Composable
internal fun BorderlessTelemetryMetric(
    label: String,
    value: String,
    accent: Color
) {
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = ObsidianColors.DimSilver,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp
        )
        Text(
            text = value,
            color = accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
internal fun QuickJumpVectorIcon(
    tab: ControlsTab,
    showAlertDot: Boolean,
    tint: Color
) {
    Box(
        modifier = Modifier.size(22.dp),
        contentAlignment = Alignment.Center
    ) {
        val iconModifier = Modifier.size(17.dp)
        when (tab) {
            ControlsTab.SERVICE -> ServiceWrenchVectorIcon(tint = tint, modifier = iconModifier)
            ControlsTab.TRIP_HISTORY -> TripRouteVectorIcon(tint = tint, modifier = iconModifier)
            else -> SettingsGearVectorIcon(tint = tint, modifier = iconModifier)
        }

        if (showAlertDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(ObsidianColors.AmberCaution)
            )
        }
    }
}

/**
 * Stationary borderless top header for the horizontally paged App Drawer
 * (remains anchored when flipping between App Drawer pages).
 */
@Composable
fun LauncherAppDrawerHeader(
    totalAppCount: Int,
    appPageIndex: Int,
    totalAppPages: Int,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onBackToHome: () -> Unit,
    modifier: Modifier = Modifier,
    onAutoOrganize: () -> Unit = {},
    showVoiceMic: Boolean = false,
    isVoiceListening: Boolean = false,
    onToggleVoiceListening: () -> Unit = {},
    onScreenOff: () -> Unit = {}
) {
    val s = appStrings()
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${s.allAppsTitle} ($totalAppCount)",
                    color = ObsidianColors.PureSilver,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (totalAppPages > 1) {
                    Text(
                        text = "${appPageIndex + 1}/$totalAppPages",
                        color = ObsidianColors.DimSilver,
                        fontSize = 12.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Top-Right Borderless OEM Icons: (Optional Mic) + Search + Auto-Organize + Settings Gear + Home
        Row(
            modifier = Modifier.tourTarget(AppTourTarget.APPS_ACTIONS),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showVoiceMic) {
                TopBarVoiceMicButton(
                    isListening = isVoiceListening,
                    onClick = onToggleVoiceListening
                )
            }
            LauncherSearchIconButton(onClick = onOpenSearch)
            LauncherAutoOrganizeButton(onClick = onAutoOrganize)
            LauncherSettingsGearButton(onClick = onOpenSettings)
            TopBarScreenOffButton(onClick = onScreenOff)
            LauncherHomeIconButton(onClick = onBackToHome)
        }
    }
}

/**
 * Shared drag-and-drop state holder hoisted above HorizontalPager so dragged App Drawer items
 * remain held continuously under the user's finger across smooth cross-page slides.
 */
class AppDrawerDragController {
    var draggingItem by mutableStateOf<ResolvedAppDrawerItem?>(null)
    var originAppPageIndex by mutableIntStateOf(-1)
    var originLocalIdx by mutableIntStateOf(-1)
    var activeAppPageIndex by mutableIntStateOf(-1)
    var reorderTargetIdx by mutableIntStateOf(-1)
    var fingerInWorkspace by mutableStateOf(Offset.Zero)
    var mergeTargetSlotId by mutableStateOf<String?>(null)
    var isHoveringPinZone by mutableStateOf(false)
    var edgeHoverDirection by mutableIntStateOf(0)
    var initialGrabOffset by mutableStateOf(Offset.Zero)
    var startedFromQuickMenu by mutableStateOf(false)

    var workspaceCoords: LayoutCoordinates? = null
    var gridRectInWorkspace: Rect? = null
    var pinZoneRectInWorkspace: Rect? = null
    val pageIconRects = mutableMapOf<Int, MutableMap<String, Rect>>()

    val isDragging: Boolean
        get() = draggingItem != null

    fun startDrag(
        item: ResolvedAppDrawerItem,
        originPage: Int,
        originIdx: Int,
        finger: Offset,
        initialGrabOffset: Offset = Offset.Zero,
        fromQuickMenu: Boolean = false
    ) {
        draggingItem = item
        originAppPageIndex = originPage
        originLocalIdx = originIdx
        activeAppPageIndex = originPage
        reorderTargetIdx = originIdx
        fingerInWorkspace = finger
        this.initialGrabOffset = initialGrabOffset
        this.startedFromQuickMenu = fromQuickMenu
        mergeTargetSlotId = null
        isHoveringPinZone = false
        edgeHoverDirection = 0
    }

    fun reset() {
        draggingItem = null
        originAppPageIndex = -1
        originLocalIdx = -1
        activeAppPageIndex = -1
        reorderTargetIdx = -1
        initialGrabOffset = Offset.Zero
        startedFromQuickMenu = false
        mergeTargetSlotId = null
        isHoveringPinZone = false
        edgeHoverDirection = 0
    }
}

data class AppQuickActionState(
    val app: InstalledAppInfo,
    val iconRectInWorkspace: Rect,
    val isPinned: Boolean,
    val canUninstall: Boolean
)

data class AppDrawerRippleWave(
    val targetAppPageIndex: Int,
    val originInWorkspace: Offset,
    val triggerId: Long,
    val delayMs: Long = 85L
)

/**
 * Computes the live preview item list for [appPageIndex] given the current [dragController] state,
 * removing the item from its origin page once slid away and inserting a preview placeholder on the target page.
 */
internal fun buildAppDrawerPreviewItems(
    pageItems: List<ResolvedAppDrawerItem>,
    appPageIndex: Int,
    maxPerPage: Int,
    dragController: AppDrawerDragController
): List<ResolvedAppDrawerItem> {
    val active = dragController.draggingItem ?: return pageItems
    val targetIdx = dragController.reorderTargetIdx

    if (dragController.activeAppPageIndex == appPageIndex) {
        if (targetIdx < 0) {
            return if (dragController.originAppPageIndex == appPageIndex) pageItems
            else pageItems.filterNot { it.id == active.id }
        }
        val from = pageItems.indexOfFirst { it.id == active.id }
        return if (from >= 0) {
            val mutable = pageItems.toMutableList()
            val removed = mutable.removeAt(from)
            mutable.add(targetIdx.coerceIn(0, mutable.size), removed)
            mutable
        } else {
            val mutable = pageItems.toMutableList()
            mutable.add(targetIdx.coerceIn(0, mutable.size), active)
            mutable.take(maxPerPage)
        }
    }

    if (dragController.originAppPageIndex == appPageIndex) {
        return pageItems.filterNot { it.id == active.id }
    }

    return pageItems
}

/**
 * Page 2+ (Swipe Left from Home): Pure grid renderer & geometry reporter for a single App Drawer page.
 * Touch gestures and the floating drag ghost are hosted in [DashboardScreen] & [AppDrawerDragOverlay]
 * so dragged icons remain held smoothly across cross-page HorizontalPager slides.
 */
@Composable
fun LauncherAppDrawerPage(
    pageItems: List<ResolvedAppDrawerItem>,
    appPageIndex: Int,
    isCurrentPage: Boolean,
    columns: Int,
    rows: Int,
    iconSize: AppIconSize,
    pinnedPackages: List<String>,
    dragController: AppDrawerDragController,
    quickActionPackageName: String? = null,
    pressedItemId: String? = null,
    rippleWave: AppDrawerRippleWave? = null,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val s = appStrings()

    val waveProgress = remember { Animatable(1f) }
    var activeWaveOrigin by remember { mutableStateOf(Offset.Zero) }
    var lastPlayedWaveId by remember { mutableStateOf(0L) }
    LaunchedEffect(rippleWave?.triggerId) {
        val wave = rippleWave ?: return@LaunchedEffect
        if (wave.targetAppPageIndex != appPageIndex || !isCurrentPage || wave.triggerId == lastPlayedWaveId) {
            return@LaunchedEffect
        }
        lastPlayedWaveId = wave.triggerId
        activeWaveOrigin = wave.originInWorkspace
        waveProgress.snapTo(0f)
        if (wave.delayMs > 0L) delay(wave.delayMs)
        waveProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1150, easing = FastOutSlowInEasing)
        )
    }
    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && waveProgress.value < 1f) {
            waveProgress.snapTo(1f)
        }
    }
    LaunchedEffect(dragController.isDragging) {
        if (dragController.isDragging && waveProgress.value < 1f) {
            waveProgress.snapTo(1f)
        }
    }

    LaunchedEffect(pageItems, dragController.draggingItem) {
        if (!dragController.isDragging) {
            val validIds = pageItems.mapTo(HashSet(pageItems.size)) { it.id }
            dragController.pageIconRects[appPageIndex]?.keys?.retainAll(validIds)
        }
    }

    val displayItems = remember(
        pageItems,
        appPageIndex,
        columns,
        rows,
        dragController.draggingItem,
        dragController.originAppPageIndex,
        dragController.activeAppPageIndex,
        dragController.reorderTargetIdx
    ) {
        buildAppDrawerPreviewItems(
            pageItems = pageItems,
            appPageIndex = appPageIndex,
            maxPerPage = columns * rows,
            dragController = dragController
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 66.dp, bottom = 6.dp)
    ) {
        if (pageItems.isEmpty() && !dragController.isDragging) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = s.loadingAppsLabel,
                    color = ObsidianColors.DimSilver,
                    fontSize = 12.sp
                )
            }
        } else {
            // GPU-accelerated 2D spring-animated fixed grid matching screen dimensions & chosen icon size
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 4.dp, bottom = 16.dp)
                    .onGloballyPositioned { coords ->
                        val wsRoot = dragController.workspaceCoords
                        if (isCurrentPage && !dragController.isDragging &&
                            wsRoot != null && wsRoot.isAttached && coords.isAttached
                        ) {
                            dragController.gridRectInWorkspace =
                                wsRoot.localBoundingBoxOf(coords, clipBounds = false)
                        }
                    }
            ) {
                val gapPx = with(density) { 6.dp.toPx() }
                val cellW = ((constraints.maxWidth.toFloat() - gapPx * (columns - 1).coerceAtLeast(0)) / columns)
                    .coerceAtLeast(1f)
                val cellH = ((constraints.maxHeight.toFloat() - gapPx * (rows - 1).coerceAtLeast(0)) / rows)
                    .coerceAtLeast(1f)
                val cellWDp = with(density) { cellW.toDp() }
                val cellHDp = with(density) { cellH.toDp() }

                val gridW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val gridH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val maxWaveRadius = hypot(gridW, gridH).coerceAtLeast(1f)
                val waveLengthPx = with(density) { 360.dp.toPx() }
                val gridOriginX = dragController.gridRectInWorkspace?.left ?: with(density) { 24.dp.toPx() }
                val gridOriginY = dragController.gridRectInWorkspace?.top ?: with(density) { 70.dp.toPx() }

                displayItems.forEachIndexed { slotIdx, item ->
                    key(item.id) {
                        val targetCol = slotIdx % columns
                        val targetRow = slotIdx / columns
                        val targetOffset = Offset(
                            x = targetCol * (cellW + gapPx),
                            y = targetRow * (cellH + gapPx)
                        )
                        val animOffset by animateOffsetAsState(
                            targetValue = targetOffset,
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
                            label = "gridSlotGlide"
                        )

                        val isDraggedSlot = dragController.draggingItem?.id == item.id
                        val isQuickActionTarget = item is ResolvedAppDrawerItem.SingleApp &&
                            item.app.packageName == quickActionPackageName
                        val isMergeTarget = dragController.mergeTargetSlotId == item.id
                        val isPressedSlot = pressedItemId == item.id && !isDraggedSlot && !isQuickActionTarget
                        val slotAlpha by animateFloatAsState(
                            targetValue = when {
                                isQuickActionTarget -> 0f
                                isDraggedSlot -> 0.22f
                                else -> 1f
                            },
                            animationSpec = tween(140),
                            label = "slotAlpha"
                        )
                        val targetScale by animateFloatAsState(
                            targetValue = when {
                                isMergeTarget -> 1.13f
                                isPressedSlot -> 0.86f
                                else -> 1f
                            },
                            animationSpec = if (isPressedSlot) {
                                tween(durationMillis = 220, easing = FastOutSlowInEasing)
                            } else {
                                spring(stiffness = 440f, dampingRatio = 0.74f)
                            },
                            label = "mergeScale"
                        )
                        val haloScale by animateFloatAsState(
                            targetValue = if (isMergeTarget) 1f else 0.82f,
                            animationSpec = spring(stiffness = 420f, dampingRatio = 0.78f),
                            label = "haloScale"
                        )
                        val haloAlpha by animateFloatAsState(
                            targetValue = if (isMergeTarget) 1f else 0f,
                            animationSpec = tween(140),
                            label = "haloAlpha"
                        )

                        Box(
                            modifier = Modifier
                                .size(cellWDp, cellHDp)
                                .graphicsLayer {
                                    translationX = animOffset.x
                                    translationY = animOffset.y
                                    val p = waveProgress.value
                                    var pulseScale = 1f
                                    if (p > 0.001f && p < 0.999f && !dragController.isDragging) {
                                        val dx = (animOffset.x + cellW * 0.5f) - (activeWaveOrigin.x - gridOriginX)
                                        val dy = (animOffset.y + cellH * 0.5f) - (activeWaveOrigin.y - gridOriginY)
                                        val dist = hypot(dx, dy)
                                        val waveFront = p * (maxWaveRadius + waveLengthPx * 1.05f)
                                        val behind = waveFront - dist
                                        if (behind > 0f && behind < waveLengthPx) {
                                            val u = behind / waveLengthPx // 0..1 smooth swaying breath: soft press-in -> float rebound -> rest
                                            val bell = 0.5f * (1f - cos((u * 2.0 * PI).toFloat()))
                                            val sway = -sin((u * 1.5 * PI).toFloat())
                                            val tailFade = ((1f - p) / 0.16f).coerceIn(0f, 1f)
                                            val distAtten = 1f / (1f + dist / (maxWaveRadius * 1.6f))
                                            pulseScale = (1f + bell * sway * 0.125f * tailFade * distAtten).coerceIn(0.88f, 1.04f)
                                        }
                                    }
                                    scaleX = pulseScale
                                    scaleY = pulseScale
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { alpha = slotAlpha },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(iconSize.iconDp.dp)
                                        .onGloballyPositioned { coords ->
                                            val wsRoot = dragController.workspaceCoords
                                            if (isCurrentPage && !dragController.isDragging &&
                                                wsRoot != null && wsRoot.isAttached && coords.isAttached
                                            ) {
                                                val pageMap = dragController.pageIconRects
                                                    .getOrPut(appPageIndex) { mutableMapOf() }
                                                pageMap[item.id] =
                                                    wsRoot.localBoundingBoxOf(coords, clipBounds = false)
                                            }
                                        }
                                        .graphicsLayer {
                                            scaleX = targetScale
                                            scaleY = targetScale
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (haloAlpha > 0.01f) {
                                        Box(
                                            modifier = Modifier
                                                .size((iconSize.iconDp + 10).dp)
                                                .graphicsLayer {
                                                    scaleX = haloScale
                                                    scaleY = haloScale
                                                    alpha = haloAlpha
                                                }
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color(0x662A364B))
                                                .border(
                                                    width = 1.8.dp,
                                                    color = ObsidianColors.PureSilver,
                                                    shape = RoundedCornerShape(14.dp)
                                                )
                                        )
                                    }

                                    if (isDraggedSlot) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(Color(0x24FFFFFF))
                                                .border(
                                                    width = 1.1.dp,
                                                    color = ObsidianColors.PureSilver.copy(alpha = 0.55f),
                                                    shape = RoundedCornerShape(11.dp)
                                                )
                                        )
                                    } else {
                                        when (item) {
                                            is ResolvedAppDrawerItem.SingleApp -> {
                                                val app = item.app
                                                val isPinned = pinnedPackages.contains(app.packageName)
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(11.dp)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    AppIconBitmapImage(
                                                        packageName = app.packageName,
                                                        contentDescription = app.label,
                                                        iconSizePx = 128,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }

                                                if (isPinned) {
                                                    val pinSizeDp = when (iconSize) {
                                                        AppIconSize.SMALL -> 18.dp
                                                        AppIconSize.MEDIUM -> 22.dp
                                                        AppIconSize.LARGE -> 26.dp
                                                    }
                                                    val pinOffsetDp = when (iconSize) {
                                                        AppIconSize.SMALL -> 4.dp
                                                        AppIconSize.MEDIUM -> 5.dp
                                                        AppIconSize.LARGE -> 6.dp
                                                    }
                                                    TiltedPinVectorIcon(
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .offset(x = pinOffsetDp, y = -pinOffsetDp)
                                                            .size(pinSizeDp)
                                                    )
                                                }
                                            }

                                            is ResolvedAppDrawerItem.Folder -> {
                                                AppFolderPreviewIcon(
                                                    folder = item,
                                                    iconSize = iconSize,
                                                    isMergeTarget = isMergeTarget
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(5.dp))
                                val labelText = when (item) {
                                    is ResolvedAppDrawerItem.SingleApp -> item.app.label
                                    is ResolvedAppDrawerItem.Folder -> item.name
                                }
                                Text(
                                    text = labelText,
                                    color = ObsidianColors.PureSilver,
                                    fontSize = iconSize.labelSp.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating overlay hosted inside the stationary workspace Box above HorizontalPager so the
 * dragged app icon, Top Pin/Unpin drop pill, and page-edge glow bars stay glued under the finger
 * throughout smooth cross-page slides.
 */
@Composable
fun BoxScope.AppDrawerDragOverlay(
    dragController: AppDrawerDragController,
    iconSize: AppIconSize,
    pinnedPackages: List<String>
) {
    val density = LocalDensity.current
    val s = appStrings()
    val activeDrag = dragController.draggingItem
    val isHoveringPinZone = dragController.isHoveringPinZone

    // Top Pin / Unpin Drop Zone (smooth slide + fade + color transition)
    AnimatedVisibility(
        visible = activeDrag is ResolvedAppDrawerItem.SingleApp,
        enter = fadeIn(tween(160)) + slideInVertically(tween(180)) { -it / 2 },
        exit = fadeOut(tween(130)) + slideOutVertically(tween(140)) { -it / 2 },
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 12.dp)
    ) {
        val draggedSingle = activeDrag as? ResolvedAppDrawerItem.SingleApp
        val isCurrentlyPinned = draggedSingle != null &&
            pinnedPackages.contains(draggedSingle.app.packageName)
        val pillBg by animateColorAsState(
            targetValue = if (isHoveringPinZone) Color(0xFF243047) else Color(0xF5161B26),
            animationSpec = tween(140),
            label = "pinPillBg"
        )
        val pillBorder by animateColorAsState(
            targetValue = if (isHoveringPinZone) ObsidianColors.PureSilver
            else ObsidianColors.ObsidianSubBorder,
            animationSpec = tween(140),
            label = "pinPillBorder"
        )
        val pillScale by animateFloatAsState(
            targetValue = if (isHoveringPinZone) 1.05f else 1f,
            animationSpec = spring(dampingRatio = 0.8f, stiffness = 460f),
            label = "pinPillScale"
        )

        Row(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pillScale
                    scaleY = pillScale
                }
                .onGloballyPositioned { coords ->
                    val wsRoot = dragController.workspaceCoords
                    if (wsRoot != null && wsRoot.isAttached && coords.isAttached) {
                        dragController.pinZoneRectInWorkspace =
                            wsRoot.localBoundingBoxOf(coords, clipBounds = false)
                    }
                }
                .shadow(12.dp, RoundedCornerShape(18.dp))
                .clip(RoundedCornerShape(18.dp))
                .background(pillBg)
                .border(
                    width = if (isHoveringPinZone) 1.5.dp else 0.9.dp,
                    color = pillBorder,
                    shape = RoundedCornerShape(18.dp)
                )
                .padding(horizontal = 18.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TiltedPinVectorIcon(modifier = Modifier.size(16.dp))
            Text(
                text = if (isCurrentlyPinned) s.dropToUnpinHint else s.dropToPinHint,
                color = if (isHoveringPinZone) ObsidianColors.PureSilver else ObsidianColors.MutedSilver,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    if (activeDrag != null) {
        // Floating lifted drag ghost following finger across pages with zero-jump Animatable handoff
        val iconPx = with(density) { iconSize.iconDp.dp.toPx() }
        val cellWidthPx = with(density) { iconSize.cellWidthDp.dp.toPx() }
        val grabOffset = remember(activeDrag.id) { dragController.initialGrabOffset }
        val fromQuickMenu = remember(activeDrag.id) { dragController.startedFromQuickMenu }
        val startScale = remember(activeDrag.id) { if (fromQuickMenu) 1.08f else 1.0f }
        val liftAnim = remember(activeDrag.id) { Animatable(0f) }
        val baseScaleAnim = remember(activeDrag.id) { Animatable(startScale) }
        LaunchedEffect(activeDrag.id) {
            if (!fromQuickMenu) {
                launch {
                    liftAnim.animateTo(
                        with(density) { 4.dp.toPx() },
                        spring(stiffness = 400f, dampingRatio = 0.84f)
                    )
                }
            }
            launch {
                baseScaleAnim.animateTo(1.10f, spring(stiffness = 420f, dampingRatio = 0.84f))
            }
        }
        val mergeScale by animateFloatAsState(
            targetValue = if (dragController.mergeTargetSlotId != null) 0.78f else 1f,
            animationSpec = spring(stiffness = 460f, dampingRatio = 0.78f),
            label = "dragMergeScale"
        )
        val ghostScale = baseScaleAnim.value * mergeScale
        Column(
            modifier = Modifier
                .offset {
                    val fingerPos = dragController.fingerInWorkspace
                    IntOffset(
                        x = (fingerPos.x - cellWidthPx / 2f + grabOffset.x).roundToInt(),
                        y = (fingerPos.y - iconPx / 2f - liftAnim.value + grabOffset.y).roundToInt()
                    )
                }
                .width(iconSize.cellWidthDp.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(iconSize.iconDp.dp)
                    .graphicsLayer {
                        scaleX = ghostScale
                        scaleY = ghostScale
                    }
                    .shadow(20.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
            ) {
                when (activeDrag) {
                    is ResolvedAppDrawerItem.SingleApp -> {
                        AppIconBitmapImage(
                            packageName = activeDrag.app.packageName,
                            contentDescription = activeDrag.app.label,
                            iconSizePx = 128,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    is ResolvedAppDrawerItem.Folder -> {
                        AppFolderPreviewIcon(
                            folder = activeDrag,
                            iconSize = iconSize,
                            isMergeTarget = false
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = when (activeDrag) {
                    is ResolvedAppDrawerItem.SingleApp -> activeDrag.app.label
                    is ResolvedAppDrawerItem.Folder -> activeDrag.name
                },
                color = ObsidianColors.PureSilver,
                fontSize = iconSize.labelSp.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * iOS/iPadOS-inspired contextual Quick Actions Menu shown above an App Drawer icon on long-press.
 * Keeps the held app icon crisp over a heavily blurred workspace, stays open if released, or dismisses
 * cleanly when the user continues sliding to drag/reorder/group the app.
 */
@Composable
fun BoxScope.AppQuickActionOverlay(
    state: AppQuickActionState?,
    iconSize: AppIconSize,
    dockInsetStart: Dp,
    dockInsetTop: Dp,
    dockInsetEnd: Dp,
    dockInsetBottom: Dp,
    pullOffsetProvider: () -> Offset = { Offset.Zero },
    pullProgressProvider: () -> Float = { 0f },
    isHeld: Boolean = false,
    isDragging: Boolean = false,
    onTogglePinToDock: (InstalledAppInfo) -> Unit,
    onAppInfo: (InstalledAppInfo) -> Unit,
    onUninstall: (InstalledAppInfo) -> Unit,
    onDismiss: () -> Unit
) {
    var lastState by remember { mutableStateOf<AppQuickActionState?>(null) }
    if (state != null) lastState = state
    val current = lastState
    val isId = LocalAppLanguage.current == AppLanguage.ID
    val density = LocalDensity.current

    AnimatedVisibility(
        visible = state != null && current != null,
        enter = fadeIn(tween(150)),
        exit = if (isDragging) ExitTransition.None else fadeOut(tween(130)),
        modifier = Modifier.fillMaxSize()
    ) {
        if (current != null) {
            val isMenuVisible = state != null
            val popScaleAnim = remember(current.app.packageName) { Animatable(0.86f) }
            LaunchedEffect(current.app.packageName, isMenuVisible, isHeld) {
                if (isMenuVisible && isHeld) {
                    if (popScaleAnim.value < 0.96f) {
                        popScaleAnim.snapTo(0.86f)
                    }
                    popScaleAnim.animateTo(
                        targetValue = 1.10f,
                        animationSpec = spring(dampingRatio = 0.56f, stiffness = 380f)
                    )
                } else if (isMenuVisible && !isHeld) {
                    if (popScaleAnim.value < 1.04f) {
                        popScaleAnim.animateTo(
                            targetValue = 1.07f,
                            animationSpec = tween(durationMillis = 80, easing = FastOutSlowInEasing)
                        )
                    }
                    popScaleAnim.animateTo(
                        targetValue = 1.0f,
                        animationSpec = spring(dampingRatio = 0.66f, stiffness = 280f)
                    )
                } else if (!isDragging) {
                    popScaleAnim.animateTo(
                        targetValue = 1.0f,
                        animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing)
                    )
                }
            }
            val popScale = popScaleAnim.value
            val pullProgress = if (isDragging) 1f else pullProgressProvider()
            val baseScrimAlpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.48f else 0.76f
            val scrimAlpha = if (isDragging) 0f else (baseScrimAlpha * (1f - pullProgress * 0.85f)).coerceIn(0f, 1f)
            val scrimColor = Color(0xFF05070C).copy(alpha = scrimAlpha)
            val menuPullAlpha = if (isDragging) 0f else (1f - pullProgress * 1.25f).coerceIn(0f, 1f)
            val menuPullScale = 1f - 0.12f * pullProgress

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor)
                    .pointerInput(Unit) {
                        detectTapGestures { onDismiss() }
                    }
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = dockInsetStart,
                            top = dockInsetTop,
                            end = dockInsetEnd,
                            bottom = dockInsetBottom
                        )
                ) {
                    val iconRect = current.iconRectInWorkspace
                    val cellW = iconSize.cellWidthDp.dp
                    val cellWPx = with(density) { cellW.toPx() }
                    val iconPx = with(density) { iconSize.iconDp.dp.toPx() }
                    val menuWidth = 188.dp
                    val menuWidthPx = with(density) { menuWidth.toPx() }
                    val estimatedMenuHeightPx = with(density) {
                        if (current.canUninstall) 136.dp.toPx() else 92.dp.toPx()
                    }
                    val menuGapPx = with(density) { 12.dp.toPx() }
                    val belowGapPx = with(density) { 28.dp.toPx() }
                    val marginPx = with(density) { 12.dp.toPx() }
                    val maxW = constraints.maxWidth.toFloat()
                    val maxH = constraints.maxHeight.toFloat()

                    val placeAbove = (iconRect.top - estimatedMenuHeightPx - menuGapPx) >= marginPx
                    val menuX = (iconRect.center.x - menuWidthPx / 2f)
                        .coerceIn(marginPx, (maxW - menuWidthPx - marginPx).coerceAtLeast(marginPx))
                    val menuY = if (placeAbove) {
                        (iconRect.top - estimatedMenuHeightPx - menuGapPx).coerceAtLeast(marginPx)
                    } else {
                        (iconRect.bottom + belowGapPx)
                            .coerceAtMost((maxH - estimatedMenuHeightPx - marginPx).coerceAtLeast(marginPx))
                    }

                    val bubbleSlideStartPx = with(density) { (if (placeAbove) 18.dp else (-18).dp).toPx() }
                    val bubbleSlideEndPx = with(density) { (if (placeAbove) 12.dp else (-12).dp).toPx() }
                    val bubblePivot = TransformOrigin(
                        pivotFractionX = ((iconRect.center.x - menuX) / menuWidthPx).coerceIn(0.15f, 0.85f),
                        pivotFractionY = if (placeAbove) 1f else 0f
                    )
                    val menuScaleAnim = remember(current.app.packageName) { Animatable(0.36f) }
                    val menuAlphaAnim = remember(current.app.packageName) { Animatable(0f) }
                    val menuSlideAnim = remember(current.app.packageName) { Animatable(bubbleSlideStartPx) }
                    LaunchedEffect(current.app.packageName, isMenuVisible) {
                        if (isMenuVisible) {
                            menuScaleAnim.snapTo(0.36f)
                            menuSlideAnim.snapTo(bubbleSlideStartPx)
                            menuAlphaAnim.snapTo(0f)
                            launch {
                                menuScaleAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(dampingRatio = 0.58f, stiffness = 360f)
                                )
                            }
                            launch {
                                menuSlideAnim.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 400f)
                                )
                            }
                            launch {
                                menuAlphaAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing)
                                )
                            }
                        } else if (!isDragging) {
                            launch {
                                menuScaleAnim.animateTo(
                                    targetValue = 0.52f,
                                    animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
                                )
                            }
                            launch {
                                menuSlideAnim.animateTo(
                                    targetValue = bubbleSlideEndPx,
                                    animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
                                )
                            }
                            launch {
                                menuAlphaAnim.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing)
                                )
                            }
                        }
                    }

                    // Crisp Pop-Out Focused App Icon + Label (hidden instantly once drag ghost takes over)
                    if (!isDragging) {
                        Column(
                            modifier = Modifier
                                .offset {
                                    val pull = pullOffsetProvider()
                                    IntOffset(
                                        x = (iconRect.center.x - cellWPx / 2f + pull.x).roundToInt(),
                                        y = (iconRect.center.y - iconPx / 2f + pull.y).roundToInt()
                                    )
                                }
                                .width(cellW),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(iconSize.iconDp.dp)
                                    .graphicsLayer {
                                        scaleX = popScale
                                        scaleY = popScale
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .shadow(20.dp, RoundedCornerShape(12.dp))
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AppIconBitmapImage(
                                        packageName = current.app.packageName,
                                        contentDescription = current.app.label,
                                        iconSizePx = 128,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                if (current.isPinned) {
                                    val pinSizeDp = when (iconSize) {
                                        AppIconSize.SMALL -> 18.dp
                                        AppIconSize.MEDIUM -> 22.dp
                                        AppIconSize.LARGE -> 26.dp
                                    }
                                    val pinOffsetDp = when (iconSize) {
                                        AppIconSize.SMALL -> 4.dp
                                        AppIconSize.MEDIUM -> 5.dp
                                        AppIconSize.LARGE -> 6.dp
                                    }
                                    TiltedPinVectorIcon(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = pinOffsetDp, y = -pinOffsetDp)
                                            .size(pinSizeDp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = current.app.label,
                                color = ObsidianColors.PureSilver,
                                fontSize = iconSize.labelSp.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Contextual Quick Actions Glass Menu (spring-bubble bloom anchored to held app icon)
                    Column(
                        modifier = Modifier
                            .offset {
                                IntOffset(x = menuX.roundToInt(), y = menuY.roundToInt())
                            }
                            .graphicsLayer {
                                transformOrigin = bubblePivot
                                translationY = menuSlideAnim.value
                                val s = menuScaleAnim.value * menuPullScale
                                scaleX = s
                                scaleY = s
                                alpha = menuAlphaAnim.value * menuPullAlpha
                            }
                            .width(menuWidth)
                            .shadow(24.dp, RoundedCornerShape(16.dp))
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xF5151923))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {}
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTogglePinToDock(current.app) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    current.isPinned -> if (isId) "Lepas dari Dock" else "Unpin from Dock"
                                    else -> if (isId) "Pin ke Dock" else "Pin to Dock"
                                },
                                color = ObsidianColors.PureSilver,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            TiltedPinVectorIcon(modifier = Modifier.size(16.dp))
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.7.dp)
                                .background(Color(0x1EFFFFFF))
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAppInfo(current.app) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isId) "Info Aplikasi" else "App Info",
                                color = ObsidianColors.PureSilver,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            QuickMenuInfoIcon(
                                tint = ObsidianColors.PureSilver,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        if (current.canUninstall) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(0.7.dp)
                                    .background(Color(0x1EFFFFFF))
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onUninstall(current.app) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Uninstall",
                                    color = ObsidianColors.CrimsonAlert,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                QuickMenuTrashIcon(
                                    tint = ObsidianColors.CrimsonAlert,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickMenuInfoIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        val r = size.minDimension / 2f - stroke * 0.6f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            color = tint,
            radius = r,
            center = c,
            style = Stroke(width = stroke)
        )
        drawCircle(
            color = tint,
            radius = stroke * 0.65f,
            center = Offset(c.x, c.y - r * 0.42f)
        )
        drawLine(
            color = tint,
            start = Offset(c.x, c.y - r * 0.08f),
            end = Offset(c.x, c.y + r * 0.48f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun QuickMenuTrashIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        val w = size.width
        val h = size.height
        // Top handle
        drawLine(
            color = tint,
            start = Offset(w * 0.38f, h * 0.16f),
            end = Offset(w * 0.62f, h * 0.16f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        // Lid bar
        drawLine(
            color = tint,
            start = Offset(w * 0.18f, h * 0.28f),
            end = Offset(w * 0.82f, h * 0.28f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        // Bucket body
        val bodyPath = Path().apply {
            moveTo(w * 0.26f, h * 0.30f)
            lineTo(w * 0.32f, h * 0.84f)
            lineTo(w * 0.68f, h * 0.84f)
            lineTo(w * 0.74f, h * 0.30f)
        }
        drawPath(
            path = bodyPath,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Two inner vertical ribs
        drawLine(
            color = tint,
            start = Offset(w * 0.43f, h * 0.44f),
            end = Offset(w * 0.44f, h * 0.72f),
            strokeWidth = stroke * 0.85f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.57f, h * 0.44f),
            end = Offset(w * 0.56f, h * 0.72f),
            strokeWidth = stroke * 0.85f,
            cap = StrokeCap.Round
        )
    }
}

/**
 * macOS Spotlight (Cmd+Space)-inspired centered floating search modal for the App Drawer.
 * Auto-focuses a large search input in the upper-middle area and lists instant matches below.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BoxScope.AppSpotlightSearchOverlay(
    visible: Boolean,
    allApps: List<InstalledAppInfo>,
    pinnedPackages: List<String>,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onTogglePinApp: (InstalledAppInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val s = appStrings()
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(visible) {
        if (visible) {
            delay(60L)
            runCatching { focusRequester.requestFocus() }
        } else {
            query = ""
        }
    }

    val matches = remember(allApps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else allApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    if (visible) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.58f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() }
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(130)),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 56.dp, start = 24.dp, end = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.62f)
                .widthIn(max = 560.dp)
                .shadow(
                    elevation = 28.dp,
                    shape = RoundedCornerShape(16.dp),
                    ambientColor = Color.Black,
                    spotColor = Color.Black
                )
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xF5151922), Color(0xF50E1118))
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            // Large centered Spotlight search input row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val w = size.width
                    val h = size.height
                    val stroke = 1.8.dp.toPx()
                    val radius = w * 0.30f
                    val center = Offset(w * 0.42f, h * 0.42f)
                    drawCircle(
                        color = ObsidianColors.MutedSilver,
                        radius = radius,
                        center = center,
                        style = Stroke(width = stroke)
                    )
                    drawLine(
                        color = ObsidianColors.MutedSilver,
                        start = Offset(center.x + radius * 0.72f, center.y + radius * 0.72f),
                        end = Offset(w * 0.86f, h * 0.86f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = s.searchAppsPlaceholder,
                            color = ObsidianColors.DimSilver,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = ObsidianColors.PureSilver,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Normal
                        ),
                        cursorBrush = SolidColor(ObsidianColors.CobaltAccent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                matches.firstOrNull()?.let { onLaunchApp(it) }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                }

                // Clear / Close X vector button
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (query.isNotEmpty()) query = "" else onDismiss()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(12.dp)) {
                        val w = size.width
                        val h = size.height
                        val stroke = 1.6.dp.toPx()
                        drawLine(
                            color = ObsidianColors.MutedSilver,
                            start = Offset(w * 0.15f, h * 0.15f),
                            end = Offset(w * 0.85f, h * 0.85f),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = ObsidianColors.MutedSilver,
                            start = Offset(w * 0.85f, h * 0.15f),
                            end = Offset(w * 0.15f, h * 0.85f),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            if (query.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(ObsidianColors.ObsidianHairline)
                )

                if (matches.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = s.noAppsFoundLabel,
                            color = ObsidianColors.DimSilver,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                    ) {
                        items(matches, key = { it.packageName }) { app ->
                            val isPinned = pinnedPackages.contains(app.packageName)
                            val iconStyle by IconStyler.style.collectAsState()
                            val iconPack by IconStyler.iconPack.collectAsState()
                            val iconBitmap by produceState<ImageBitmap?>(
                                initialValue = null,
                                key1 = app.packageName,
                                key2 = iconStyle to iconPack
                            ) {
                                value = withContext(Dispatchers.IO) {
                                    InstalledAppsRepository
                                        .getAppIconBitmap(context, app.packageName, 128)
                                        ?.asImageBitmap()
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = { onLaunchApp(app) },
                                        onLongClick = { onTogglePinApp(app) }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (iconBitmap != null) {
                                    Image(
                                        bitmap = iconBitmap!!,
                                        contentDescription = app.label,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(ObsidianColors.ObsidianPanel)
                                    )
                                }

                                Text(
                                    text = app.label,
                                    color = ObsidianColors.PureSilver,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                if (isPinned) {
                                    TiltedPinVectorIcon(modifier = Modifier.size(16.dp))
                                }

                                Text(
                                    text = "›",
                                    color = ObsidianColors.DimSilver,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LauncherSearchIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val w = size.width
            val h = size.height
            val stroke = 1.6.dp.toPx()
            val tint = ObsidianColors.MutedSilver
            val radius = w * 0.30f
            val center = Offset(w * 0.42f, h * 0.42f)
            drawCircle(
                color = tint,
                radius = radius,
                center = center,
                style = Stroke(width = stroke)
            )
            drawLine(
                color = tint,
                start = Offset(center.x + radius * 0.72f, center.y + radius * 0.72f),
                end = Offset(w * 0.86f, h * 0.86f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

/** "Smart organize" glyph: a 2x2 grid with a small sparkle. */
@Composable
private fun LauncherAutoOrganizeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val w = size.width
            val stroke = 1.5.dp.toPx()
            val tint = ObsidianColors.MutedSilver
            val cell = w * 0.30f
            val gap = w * 0.10f
            val corner = androidx.compose.ui.geometry.CornerRadius(w * 0.07f)
            listOf(Offset(0f, w - cell * 2 - gap), Offset(cell + gap, w - cell * 2 - gap), Offset(0f, w - cell), Offset(cell + gap, w - cell))
                .forEach { tl ->
                    drawRoundRect(color = tint, topLeft = tl, size = androidx.compose.ui.geometry.Size(cell, cell), cornerRadius = corner, style = Stroke(width = stroke))
                }
            // sparkle (top-right)
            val c = Offset(w * 0.80f, w * 0.20f)
            val r = w * 0.17f
            drawLine(tint, Offset(c.x, c.y - r), Offset(c.x, c.y + r), stroke, StrokeCap.Round)
            drawLine(tint, Offset(c.x - r, c.y), Offset(c.x + r, c.y), stroke, StrokeCap.Round)
        }
    }
}

@Composable
internal fun LauncherHomeIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val w = size.width
            val h = size.height
            val p = Path().apply {
                moveTo(w * 0.14f, h * 0.48f)
                lineTo(w * 0.50f, h * 0.16f)
                lineTo(w * 0.86f, h * 0.48f)
                moveTo(w * 0.24f, h * 0.44f)
                lineTo(w * 0.24f, h * 0.84f)
                lineTo(w * 0.76f, h * 0.84f)
                lineTo(w * 0.76f, h * 0.44f)
            }
            drawPath(
                path = p,
                color = ObsidianColors.PureSilver,
                style = Stroke(width = 1.65.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
private fun LauncherSettingsGearButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        SettingsGearVectorIcon(
            tint = ObsidianColors.MutedSilver,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Monochrome luxury pushpin vector icon (Dark Grey cap/collar + muted Light Grey center body +
 * cool Steel needle + bold Black outer contrast border, tilted 36°).
 */
@Composable
internal fun TiltedPinVectorIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val darkGreyCap = Color(0xFF424854)
        val mutedLightGreyBody = Color(0xFF9AA3B2)
        val steelNeedle = Color(0xFF858D9D)
        val outlineBlack = Color(0xF7050507)

        rotate(degrees = 36f, pivot = Offset(w * 0.5f, h * 0.5f)) {
            val fullHeadPath = Path().apply {
                moveTo(w * 0.30f, h * 0.16f)
                lineTo(w * 0.70f, h * 0.16f)
                lineTo(w * 0.70f, h * 0.25f)
                lineTo(w * 0.62f, h * 0.28f)
                lineTo(w * 0.62f, h * 0.42f)
                lineTo(w * 0.74f, h * 0.54f)
                lineTo(w * 0.26f, h * 0.54f)
                lineTo(w * 0.38f, h * 0.42f)
                lineTo(w * 0.38f, h * 0.28f)
                lineTo(w * 0.30f, h * 0.25f)
                close()
            }

            // Slightly thicker black contrast border so the pin reads cleanly on bright & dark icons
            drawPath(
                path = fullHeadPath,
                color = outlineBlack,
                style = Stroke(width = 3.4.dp.toPx(), join = StrokeJoin.Round)
            )
            drawLine(
                color = outlineBlack,
                start = Offset(w * 0.50f, h * 0.53f),
                end = Offset(w * 0.50f, h * 0.89f),
                strokeWidth = 3.4.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Steel needle
            drawLine(
                color = steelNeedle,
                start = Offset(w * 0.50f, h * 0.53f),
                end = Offset(w * 0.50f, h * 0.88f),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Dark-grey center body
            val centerBody = Path().apply {
                moveTo(w * 0.38f, h * 0.25f)
                lineTo(w * 0.62f, h * 0.25f)
                lineTo(w * 0.62f, h * 0.44f)
                lineTo(w * 0.38f, h * 0.44f)
                close()
            }
            drawPath(path = centerBody, color = darkGreyCap)

            // Muted light-grey top cap & flared collar
            val capBar = Path().apply {
                moveTo(w * 0.30f, h * 0.16f)
                lineTo(w * 0.70f, h * 0.16f)
                lineTo(w * 0.70f, h * 0.26f)
                lineTo(w * 0.30f, h * 0.26f)
                close()
            }
            val collarBase = Path().apply {
                moveTo(w * 0.38f, h * 0.42f)
                lineTo(w * 0.62f, h * 0.42f)
                lineTo(w * 0.74f, h * 0.54f)
                lineTo(w * 0.26f, h * 0.54f)
                close()
            }
            drawPath(path = capBar, color = mutedLightGreyBody)
            drawPath(path = collarBase, color = mutedLightGreyBody)
        }
    }
}

/**
 * Procedural monochrome dark/light/black/white luxury Canvas background for App Drawer pages
 * and miniature Settings preview swatches.
 */
@Composable
fun AppDrawerBackgroundCanvas(
    preset: AppDrawerBackground,
    isPreview: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.clipToBounds()) {
        val w = size.width
        val h = size.height

        when (preset) {
            AppDrawerBackground.OBSIDIAN_PURE -> {
                drawRect(color = ObsidianColors.DeepObsidian)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF1A1E27).copy(alpha = 0.55f),
                            ObsidianColors.DeepObsidian
                        ),
                        center = Offset(w * 0.5f, h * 0.12f),
                        radius = w * 0.85f
                    )
                )
            }

            AppDrawerBackground.CARBON_WEAVE -> {
                drawRect(color = Color(0xFF07080B))
                val cell = if (isPreview) 6.dp.toPx() else 16.dp.toPx()
                val cols = (w / cell).toInt() + 2
                val rows = (h / cell).toInt() + 2
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val isLightCell = (r + c) % 2 == 0
                        val x = c * cell
                        val y = r * cell
                        drawRect(
                            color = if (isLightCell) Color(0xFF13161D) else Color(0xFF090B0E),
                            topLeft = Offset(x, y),
                            size = Size(cell * 0.92f, cell * 0.48f)
                        )
                        drawRect(
                            color = if (isLightCell) Color(0xFF1E232E) else Color(0xFF101319),
                            topLeft = Offset(x, y + cell * 0.5f),
                            size = Size(cell * 0.48f, cell * 0.44f)
                        )
                    }
                }
                // Soft dark vignette so app icons pop cleanly
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xC8050507)
                        ),
                        center = Offset(w * 0.5f, h * 0.5f),
                        radius = maxOf(w, h) * 0.68f
                    )
                )
            }

            AppDrawerBackground.BRUSHED_TITANIUM -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF171B22),
                            Color(0xFF090B0F),
                            Color(0xFF12151C)
                        )
                    )
                )
                // Diagonal silver-white metallic sheen
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.08f),
                            Color(0xFFD8DEE9).copy(alpha = 0.11f),
                            Color.Transparent
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w, h)
                    )
                )
                val step = if (isPreview) 3.dp.toPx() else 5.dp.toPx()
                val strokeW = if (isPreview) 0.5.dp.toPx() else 0.7.dp.toPx()
                var y = 0f
                var idx = 0
                while (y < h) {
                    val alpha = if (idx % 3 == 0) 0.045f else 0.02f
                    drawLine(
                        color = Color.White.copy(alpha = alpha),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = strokeW
                    )
                    y += step
                    idx++
                }
            }

            AppDrawerBackground.TOPO_CONTOUR -> {
                drawRect(color = Color(0xFF06070A))
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.78f, h * 0.24f),
                        radius = maxOf(w, h) * 0.6f
                    )
                )
                val lineCount = if (isPreview) 6 else 12
                val baseStroke = if (isPreview) 0.8.dp.toPx() else 1.2.dp.toPx()
                for (i in 0 until lineCount) {
                    val frac = i / (lineCount - 1f).coerceAtLeast(1f)
                    val yStart = h * (0.12f + frac * 0.85f)
                    val yEnd = h * (0.04f + frac * 0.92f)
                    val path = Path().apply {
                        moveTo(-w * 0.05f, yStart)
                        cubicTo(
                            w * 0.30f, yStart - h * (0.18f - frac * 0.08f),
                            w * 0.65f, yEnd + h * (0.16f - frac * 0.06f),
                            w * 1.05f, yEnd
                        )
                    }
                    val toneAlpha = 0.05f + (1f - kotlin.math.abs(frac - 0.5f) * 2f) * 0.11f
                    drawPath(
                        path = path,
                        color = Color(0xFFECEFF4).copy(alpha = toneAlpha),
                        style = Stroke(width = baseStroke, cap = StrokeCap.Round)
                    )
                }
            }

            AppDrawerBackground.MONOLITH_GRID -> {
                drawRect(color = Color(0xFF050608))
                val facet1 = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w * 0.62f, 0f)
                    lineTo(w * 0.36f, h)
                    lineTo(0f, h)
                    close()
                }
                val facet2 = Path().apply {
                    moveTo(w * 0.62f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h * 0.58f)
                    lineTo(w * 0.36f, h)
                    close()
                }
                val facet3 = Path().apply {
                    moveTo(w, h * 0.58f)
                    lineTo(w, h)
                    lineTo(w * 0.36f, h)
                    close()
                }
                drawPath(facet1, color = Color(0xFF12151D))
                drawPath(facet2, color = Color(0xFF090B0F))
                drawPath(facet3, color = Color(0xFF252A35).copy(alpha = 0.65f))

                val lineStroke = if (isPreview) 0.7.dp.toPx() else 1.0.dp.toPx()
                drawLine(
                    color = Color.White.copy(alpha = 0.14f),
                    start = Offset(w * 0.62f, 0f),
                    end = Offset(w * 0.36f, h),
                    strokeWidth = lineStroke
                )
                drawLine(
                    color = Color(0xFFD8DEE9).copy(alpha = 0.12f),
                    start = Offset(w, h * 0.58f),
                    end = Offset(w * 0.36f, h),
                    strokeWidth = lineStroke
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(0f, h * 0.32f),
                    end = Offset(w * 0.85f, h * 0.14f),
                    strokeWidth = lineStroke
                )
            }

            AppDrawerBackground.CHAMPAGNE_GOLD -> {
                drawRect(color = Color(0xFF0A0907))
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFD8B580).copy(alpha = 0.26f),
                            Color(0xFF705836).copy(alpha = 0.15f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.72f, h * 0.22f),
                        radius = maxOf(w, h) * 0.72f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF4A3922).copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.20f, h * 0.85f),
                        radius = maxOf(w, h) * 0.58f
                    )
                )
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFFEBD0A4).copy(alpha = 0.08f),
                            Color(0xFFD8B580).copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        start = Offset(0f, h * 0.15f),
                        end = Offset(w, h * 0.85f)
                    )
                )
                val strokeW = if (isPreview) 0.6.dp.toPx() else 1.0.dp.toPx()
                val lineCount = if (isPreview) 4 else 7
                for (i in 0 until lineCount) {
                    val frac = i / (lineCount - 1f).coerceAtLeast(1f)
                    val alpha = if (i % 2 == 0) 0.14f else 0.06f
                    drawLine(
                        color = Color(0xFFEBD0A4).copy(alpha = alpha),
                        start = Offset(w * (-0.05f + frac * 0.55f), h * 1.05f),
                        end = Offset(w * (0.45f + frac * 0.65f), -h * 0.05f),
                        strokeWidth = strokeW
                    )
                }
            }

            AppDrawerBackground.ESPRESSO_BRONZE -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF271912),
                            Color(0xFF100A07),
                            Color(0xFF1E130D)
                        )
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFBA845A).copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.22f, h * 0.24f),
                        radius = maxOf(w, h) * 0.65f
                    )
                )
                val step = if (isPreview) 4.dp.toPx() else 7.dp.toPx()
                val strokeW = if (isPreview) 0.5.dp.toPx() else 0.8.dp.toPx()
                var offset = -h
                var idx = 0
                while (offset < w + h) {
                    val alpha = if (idx % 3 == 0) 0.08f else 0.045f
                    drawLine(
                        color = Color(0xFFDCA980).copy(alpha = alpha),
                        start = Offset(offset, h),
                        end = Offset(offset + h * 0.65f, 0f),
                        strokeWidth = strokeW
                    )
                    offset += step
                    idx++
                }
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xB8060403)
                        ),
                        center = Offset(w * 0.5f, h * 0.5f),
                        radius = maxOf(w, h) * 0.72f
                    )
                )
            }

            AppDrawerBackground.VELVET_MAROON -> {
                drawRect(color = Color(0xFF0B0507))
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF7D2437).copy(alpha = 0.40f),
                            Color(0xFF42111E).copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.30f, h * 0.25f),
                        radius = maxOf(w, h) * 0.72f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF561829).copy(alpha = 0.25f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.82f, h * 0.80f),
                        radius = maxOf(w, h) * 0.62f
                    )
                )
                val waveCount = if (isPreview) 5 else 9
                val baseStroke = if (isPreview) 0.7.dp.toPx() else 1.2.dp.toPx()
                for (i in 0 until waveCount) {
                    val frac = i / (waveCount - 1f).coerceAtLeast(1f)
                    val yStart = h * (0.14f + frac * 0.80f)
                    val yEnd = h * (0.06f + frac * 0.86f)
                    val path = Path().apply {
                        moveTo(-w * 0.05f, yStart)
                        cubicTo(
                            w * 0.32f, yStart + h * (0.16f - frac * 0.12f),
                            w * 0.68f, yEnd - h * (0.14f - frac * 0.08f),
                            w * 1.05f, yEnd
                        )
                    }
                    val alpha = 0.06f + (1f - kotlin.math.abs(frac - 0.5f) * 2f) * 0.08f
                    drawPath(
                        path = path,
                        color = Color(0xFFD48494).copy(alpha = alpha),
                        style = Stroke(width = baseStroke, cap = StrokeCap.Round)
                    )
                }
            }

            AppDrawerBackground.MIDNIGHT_SAPPHIRE -> {
                drawRect(color = Color(0xFF05080F))
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF1E4378).copy(alpha = 0.42f),
                            Color(0xFF102342).copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.75f, h * 0.20f),
                        radius = maxOf(w, h) * 0.74f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF1A355C).copy(alpha = 0.22f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.18f, h * 0.78f),
                        radius = maxOf(w, h) * 0.56f
                    )
                )
                val glassFacet1 = Path().apply {
                    moveTo(w * 0.48f, 0f)
                    lineTo(w * 0.92f, 0f)
                    lineTo(w * 0.60f, h)
                    lineTo(w * 0.24f, h)
                    close()
                }
                val glassFacet2 = Path().apply {
                    moveTo(w * 0.74f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h * 0.68f)
                    lineTo(w * 0.54f, h)
                    close()
                }
                drawPath(glassFacet1, color = Color(0xFF285592).copy(alpha = 0.14f))
                drawPath(glassFacet2, color = Color(0xFF1A3D6E).copy(alpha = 0.18f))

                val strokeW = if (isPreview) 0.7.dp.toPx() else 1.1.dp.toPx()
                drawLine(
                    color = Color(0xFF9AC2F2).copy(alpha = 0.14f),
                    start = Offset(w * 0.48f, 0f),
                    end = Offset(w * 0.24f, h),
                    strokeWidth = strokeW
                )
                drawLine(
                    color = Color(0xFF9AC2F2).copy(alpha = 0.10f),
                    start = Offset(w * 0.92f, 0f),
                    end = Offset(w * 0.60f, h),
                    strokeWidth = strokeW
                )
                drawLine(
                    color = Color(0xFF9AC2F2).copy(alpha = 0.07f),
                    start = Offset(w, h * 0.68f),
                    end = Offset(w * 0.54f, h),
                    strokeWidth = strokeW
                )
            }

            AppDrawerBackground.EMERALD_NOIR -> {
                drawRect(color = Color(0xFF050B09))
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF1B5746).copy(alpha = 0.40f),
                            Color(0xFF0D2E25).copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.28f, h * 0.22f),
                        radius = maxOf(w, h) * 0.74f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF295E4F).copy(alpha = 0.20f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.80f, h * 0.82f),
                        radius = maxOf(w, h) * 0.60f
                    )
                )
                val waveCount = if (isPreview) 5 else 10
                val baseStroke = if (isPreview) 0.7.dp.toPx() else 1.1.dp.toPx()
                for (i in 0 until waveCount) {
                    val frac = i / (waveCount - 1f).coerceAtLeast(1f)
                    val yStart = h * (0.10f + frac * 0.82f)
                    val yEnd = h * (0.18f + frac * 0.78f)
                    val path = Path().apply {
                        moveTo(-w * 0.05f, yStart)
                        cubicTo(
                            w * 0.28f, yStart - h * (0.14f - frac * 0.06f),
                            w * 0.66f, yEnd + h * (0.15f - frac * 0.07f),
                            w * 1.05f, yEnd
                        )
                    }
                    val alpha = 0.06f + (1f - kotlin.math.abs(frac - 0.5f) * 2f) * 0.07f
                    drawPath(
                        path = path,
                        color = Color(0xFF83C7B1).copy(alpha = alpha),
                        style = Stroke(width = baseStroke, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

fun appDrawerBackgroundLabel(preset: AppDrawerBackground, s: AppStrings): String = when (preset) {
    AppDrawerBackground.OBSIDIAN_PURE -> s.bgObsidian
    AppDrawerBackground.CARBON_WEAVE -> s.bgCarbon
    AppDrawerBackground.BRUSHED_TITANIUM -> s.bgTitanium
    AppDrawerBackground.TOPO_CONTOUR -> s.bgContour
    AppDrawerBackground.MONOLITH_GRID -> s.bgPrism
    AppDrawerBackground.CHAMPAGNE_GOLD -> s.bgChampagneGold
    AppDrawerBackground.ESPRESSO_BRONZE -> s.bgEspressoBronze
    AppDrawerBackground.VELVET_MAROON -> s.bgVelvetMaroon
    AppDrawerBackground.MIDNIGHT_SAPPHIRE -> s.bgMidnightSapphire
    AppDrawerBackground.EMERALD_NOIR -> s.bgEmeraldNoir
}

private fun showroomAmbientColor(preset: AppDrawerBackground): Color = when (preset) {
    AppDrawerBackground.OBSIDIAN_PURE -> Color(0xFF9AA7BC)
    AppDrawerBackground.CARBON_WEAVE -> Color(0xFF8C97AB)
    AppDrawerBackground.BRUSHED_TITANIUM -> Color(0xFFC8D2E2)
    AppDrawerBackground.TOPO_CONTOUR -> Color(0xFFB4C0D2)
    AppDrawerBackground.MONOLITH_GRID -> Color(0xFFA6B4CC)
    AppDrawerBackground.CHAMPAGNE_GOLD -> Color(0xFFDAB77E)
    AppDrawerBackground.ESPRESSO_BRONZE -> Color(0xFFC58A5D)
    AppDrawerBackground.VELVET_MAROON -> Color(0xFFB84359)
    AppDrawerBackground.MIDNIGHT_SAPPHIRE -> Color(0xFF4C86D8)
    AppDrawerBackground.EMERALD_NOIR -> Color(0xFF3E9E80)
}

internal const val HOME_SHOWROOM_HORIZON_Y_FRAC = 0.75f // lowered after removing door/trunk buttons

/**
 * Showroom Spotlight + Horizon backdrop for the Home hero stage that stays faithful to Deep Obsidian
 * while subtly auto-syncing its studio lighting and floor reflection hue to the Widgets & Apps themes.
 */
@Composable
fun HomeShowroomStageBackdrop(
    widgetsPreset: AppDrawerBackground,
    appsPreset: AppDrawerBackground,
    modifier: Modifier = Modifier,
    contentStartInset: Dp = 0.dp,
    contentEndInset: Dp = 0.dp,
    contentTopInset: Dp = 0.dp,
    contentBottomInset: Dp = 0.dp
) {
    val leftAccent by animateColorAsState(
        targetValue = showroomAmbientColor(widgetsPreset),
        animationSpec = tween(420),
        label = "homeShowroomLeftAccent"
    )
    val rightAccent by animateColorAsState(
        targetValue = showroomAmbientColor(appsPreset),
        animationSpec = tween(420),
        label = "homeShowroomRightAccent"
    )
    val centerAccent = lerp(leftAccent, rightAccent, 0.5f)

    Canvas(modifier = modifier.clipToBounds()) {
        val w = size.width
        val h = size.height
        val leftPx = contentStartInset.toPx()
        val rightPx = (w - contentEndInset.toPx()).coerceAtLeast(leftPx + 1f)
        val topPx = contentTopInset.toPx()
        val bottomPx = (h - contentBottomInset.toPx()).coerceAtLeast(topPx + 1f)
        val contentW = rightPx - leftPx
        val contentH = bottomPx - topPx
        val centerX = leftPx + contentW * 0.5f
        val horizonY = topPx + contentH * HOME_SHOWROOM_HORIZON_Y_FRAC

        // 1. Deep Obsidian base (covers entire edge-to-edge canvas behind the dock)
        drawRect(color = ObsidianColors.DeepObsidian)

        // 2. Soft overhead studio spotlight illuminating the shifted 360° car stage
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    centerAccent.copy(alpha = 0.18f),
                    centerAccent.copy(alpha = 0.06f),
                    Color.Transparent
                ),
                center = Offset(centerX, topPx + contentH * 0.06f),
                radius = contentW * 0.58f
            )
        )

        // 3. Subtle peripheral side ambient washes harmonizing left (Widgets) and right (Apps) themes
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    leftAccent.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = Offset(leftPx + contentW * 0.14f, topPx + contentH * 0.54f),
                radius = contentW * 0.36f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    rightAccent.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = Offset(leftPx + contentW * 0.86f, topPx + contentH * 0.54f),
                radius = contentW * 0.36f
            )
        )

        // 4. Subtle atmospheric mist resting just above the showroom horizon
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    centerAccent.copy(alpha = 0.055f),
                    Color.Transparent
                ),
                startY = horizonY - contentH * 0.12f,
                endY = horizonY + contentH * 0.03f
            )
        )

        // 5. Floor reflection pool beneath the vehicle clipped at the horizon line
        clipRect(top = horizonY) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        centerAccent.copy(alpha = 0.14f),
                        centerAccent.copy(alpha = 0.04f),
                        Color.Transparent
                    ),
                    center = Offset(centerX, horizonY + contentH * 0.06f),
                    radius = contentW * 0.42f
                )
            )
        }

        // 6. Crisp tapered showroom horizon hairline behind the vehicle
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    leftAccent.copy(alpha = 0.18f),
                    centerAccent.copy(alpha = 0.36f),
                    rightAccent.copy(alpha = 0.18f),
                    Color.Transparent
                ),
                startX = leftPx + contentW * 0.08f,
                endX = leftPx + contentW * 0.92f
            ),
            start = Offset(leftPx + contentW * 0.08f, horizonY),
            end = Offset(leftPx + contentW * 0.92f, horizonY),
            strokeWidth = 0.9.dp.toPx(),
            cap = StrokeCap.Round
        )

        // 7. Gentle bottom dark fade so footer alert banner and liquid dots remain razor sharp
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    ObsidianColors.DeepObsidian.copy(alpha = 0.85f)
                ),
                startY = h * 0.82f,
                endY = h
            )
        )
    }
}

/**
 * Interactive slide-up bottom preset carousel rendered directly over the live Widgets/Apps screens
 * so the user immediately sees background changes in real time for Widgets, Apps, or Both
 * and taps outside to finish.
 */
@Composable
fun BoxScope.AppDrawerBackgroundPickerOverlay(
    visible: Boolean,
    selectedTarget: BackgroundTarget,
    widgetsBackground: AppDrawerBackground,
    appDrawerBackground: AppDrawerBackground,
    onSelectTarget: (BackgroundTarget) -> Unit,
    onSelectBackground: (BackgroundTarget, AppDrawerBackground) -> Unit,
    onDismiss: () -> Unit
) {
    val s = appStrings()
    val activePreset: AppDrawerBackground? = when (selectedTarget) {
        BackgroundTarget.WIDGETS -> widgetsBackground
        BackgroundTarget.APPS -> appDrawerBackground
        BackgroundTarget.BOTH -> if (widgetsBackground == appDrawerBackground) appDrawerBackground else null
    }

    // 100% transparent outside-tap catcher so live background changes remain clearly visible
    if (visible) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() }
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(220)) { it } + fadeIn(tween(180)),
        exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(150)),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 24.dp,
                    shape = RectangleShape,
                    ambientColor = Color.Black,
                    spotColor = Color.Black
                )
                .background(Color(0xF011141B))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.8.dp)
                    .background(ObsidianColors.ObsidianSubBorder.copy(alpha = 0.75f))
            )

            val targetTabs = listOf(
                BackgroundTarget.WIDGETS to s.bgTargetWidgets,
                BackgroundTarget.APPS to s.bgTargetApps,
                BackgroundTarget.BOTH to s.bgTargetBoth
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                targetTabs.forEach { (target, label) ->
                    val isSelected = selectedTarget == target
                    Column(
                        modifier = Modifier
                            .width(IntrinsicSize.Max)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelectTarget(target) },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) ObsidianColors.PureSilver else ObsidianColors.MutedSilver,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            modifier = Modifier.padding(top = 9.dp, bottom = 7.dp)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) ObsidianColors.PureSilver else Color.Transparent
                                )
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.75.dp)
                    .background(Color(0xFF1D222D))
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
            ) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds(),
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(AppDrawerBackground.entries, key = { it.name }) { preset ->
                        val selected = preset == activePreset
                        Column(
                            modifier = Modifier
                                .width(132.dp)
                                .clickable { onSelectBackground(selectedTarget, preset) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(96.dp)
                                    .clipToBounds()
                            ) {
                                AppDrawerBackgroundCanvas(
                                    preset = preset,
                                    isPreview = true,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .height(2.dp)
                                            .background(ObsidianColors.PureSilver)
                                    )
                                }
                            }
                            Text(
                                text = appDrawerBackgroundLabel(preset, s),
                                color = if (selected) ObsidianColors.PureSilver else ObsidianColors.MutedSilver,
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * In-app Compose mirror of the Obsidian macOS Dock shown when Android's "Display over other apps"
 * permission has not been granted yet, keeping Home + Apps fixed while pinned shortcuts scroll independently
 * and supporting both live drag reordering inside the dock and drag-outside-dock to unpin.
 */
@Composable
fun BoxScope.InAppObsidianDock(
    settings: LauncherSettings,
    onGoHome: () -> Unit,
    onOpenApps: () -> Unit,
    onLaunchApp: (String) -> Unit,
    onUnpinApp: (String) -> Unit = {},
    onReorderPinnedApp: (String, Int) -> Unit = { _, _ -> },
    onDockPillBoundsChanged: (Rect?) -> Unit = {}
) {
    if (!settings.dockEnabled) return

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var transientEdge by remember(settings.dockDisplayMode) { mutableStateOf<DockPosition?>(null) }
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var dockBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    val tileRectsInRoot = remember { mutableStateMapOf<String, Rect>() }

    var draggedPkg by remember { mutableStateOf<String?>(null) }
    var activeDragDockPos by remember { mutableStateOf(settings.dockPosition) }
    var dragFingerInRoot by remember { mutableStateOf(Offset.Zero) }
    var dragAxisCenters by remember { mutableStateOf<List<Pair<String, Float>>>(emptyList()) }
    var dragOriginIdx by remember { mutableIntStateOf(-1) }
    var reorderTargetIdx by remember { mutableIntStateOf(-1) }

    val detachThresholdPx = with(density) { 14.dp.toPx() }
    val isDraggedOutsideDock = remember(draggedPkg, dragFingerInRoot, dockBoundsInRoot, detachThresholdPx) {
        val bounds = dockBoundsInRoot
        draggedPkg != null && bounds != null && !bounds.inflate(detachThresholdPx).contains(dragFingerInRoot)
    }

    LaunchedEffect(transientEdge, draggedPkg) {
        if (transientEdge != null && draggedPkg == null) {
            delay(4500L)
            transientEdge = null
        }
    }

    val currentOnDockPillBoundsChanged by rememberUpdatedState(onDockPillBoundsChanged)
    LaunchedEffect(dockBoundsInRoot, settings.dockDisplayMode) {
        currentOnDockPillBoundsChanged(
            if (settings.dockDisplayMode == DockDisplayMode.ALWAYS_VISIBLE) dockBoundsInRoot else null
        )
    }
    DisposableEffect(Unit) {
        onDispose { currentOnDockPillBoundsChanged(null) }
    }

    fun startDrag(pkg: String, fingerRoot: Offset, dockPos: DockPosition, orderedVisible: List<String>) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val isHoriz = dockPos == DockPosition.BOTTOM || dockPos == DockPosition.TOP
        val centers = orderedVisible.mapNotNull { p ->
            val rect = tileRectsInRoot[p] ?: return@mapNotNull null
            p to (if (isHoriz) rect.center.x else rect.center.y)
        }
        val origin = orderedVisible.indexOf(pkg)
        activeDragDockPos = dockPos
        dragAxisCenters = centers
        dragOriginIdx = origin
        reorderTargetIdx = origin
        draggedPkg = pkg
        dragFingerInRoot = fingerRoot
    }

    fun moveDrag(fingerRoot: Offset) {
        dragFingerInRoot = fingerRoot
        val activePkg = draggedPkg ?: return
        val outside = dockBoundsInRoot?.inflate(detachThresholdPx)?.contains(fingerRoot) == false
        if (outside) {
            reorderTargetIdx = dragOriginIdx
        } else if (dragAxisCenters.isNotEmpty()) {
            val isHoriz = activeDragDockPos == DockPosition.BOTTOM || activeDragDockPos == DockPosition.TOP
            val axisPos = if (isHoriz) fingerRoot.x else fingerRoot.y
            val nextTarget = dragAxisCenters
                .count { (id, center) -> id != activePkg && center < axisPos }
                .coerceIn(0, (dragAxisCenters.size - 1).coerceAtLeast(0))
            if (nextTarget != reorderTargetIdx) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                reorderTargetIdx = nextTarget
            }
        }
    }

    fun endDrag(pkg: String, orderedVisible: List<String>) {
        val droppedOutside = dockBoundsInRoot?.inflate(detachThresholdPx)
            ?.contains(dragFingerInRoot) == false
        val origin = dragOriginIdx
        val target = reorderTargetIdx
        draggedPkg = null
        dragOriginIdx = -1
        reorderTargetIdx = -1
        dragAxisCenters = emptyList()
        if (droppedOutside) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onUnpinApp(pkg)
        } else if (target >= 0 && target != origin && target in orderedVisible.indices) {
            val targetPkgAtSlot = orderedVisible[target]
            val targetGlobalIdx = settings.pinnedPackages.indexOf(targetPkgAtSlot)
            if (targetGlobalIdx >= 0) {
                onReorderPinnedApp(pkg, targetGlobalIdx)
            }
        }
    }

    val pillScale by animateFloatAsState(
        targetValue = if (isDraggedOutsideDock) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
        label = "inAppDockScale"
    )

    val visiblePinned = remember(settings.pinnedPackages) {
        settings.pinnedPackages
            .filter { pkg -> InstalledAppsRepository.isAppInstalled(context, pkg) }
            .take(LauncherSettings.MAX_PINNED_APPS)
    }

    val displayPinned = remember(visiblePinned, draggedPkg, dragOriginIdx, reorderTargetIdx, isDraggedOutsideDock) {
        val active = draggedPkg
        if (active == null || isDraggedOutsideDock || dragOriginIdx < 0 || reorderTargetIdx < 0) {
            visiblePinned
        } else {
            val from = visiblePinned.indexOf(active)
            if (from < 0) {
                visiblePinned
            } else {
                val mutable = visiblePinned.toMutableList()
                mutable.removeAt(from)
                mutable.add(reorderTargetIdx.coerceIn(0, mutable.size), active)
                mutable
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootCoords = it }
    ) {
        if (settings.dockDisplayMode == DockDisplayMode.ALWAYS_VISIBLE) {
            val alignment = when (settings.dockPosition) {
                DockPosition.BOTTOM -> Alignment.BottomCenter
                DockPosition.TOP -> Alignment.TopCenter
                DockPosition.LEFT -> Alignment.CenterStart
                DockPosition.RIGHT -> Alignment.CenterEnd
            }
            Box(
                modifier = Modifier
                    .align(alignment)
                    .padding(6.dp)
            ) {
                ObsidianDockPill(
                    position = settings.dockPosition,
                    dockSize = settings.dockSize,
                    pinnedPackages = displayPinned,
                    draggedPkg = draggedPkg,
                    onGoHome = onGoHome,
                    onOpenApps = onOpenApps,
                    onLaunchApp = onLaunchApp,
                    onTilePositioned = { pkg, rect -> tileRectsInRoot[pkg] = rect },
                    onStartDragPkg = { pkg, fingerRoot ->
                        startDrag(pkg, fingerRoot, settings.dockPosition, visiblePinned)
                    },
                    onMoveDragPkg = { fingerRoot -> moveDrag(fingerRoot) },
                    onEndDragPkg = { pkg -> endDrag(pkg, visiblePinned) },
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = pillScale
                            scaleY = pillScale
                        }
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) dockBoundsInRoot = coords.boundsInRoot()
                        }
                )
            }
        } else {
            // 4 subtle edge-swipe handles so user can swipe in from any edge
            DockPosition.entries.forEach { edge ->
                val align = when (edge) {
                    DockPosition.BOTTOM -> Alignment.BottomCenter
                    DockPosition.TOP -> Alignment.TopCenter
                    DockPosition.LEFT -> Alignment.CenterStart
                    DockPosition.RIGHT -> Alignment.CenterEnd
                }
                val isHoriz = edge == DockPosition.BOTTOM || edge == DockPosition.TOP
                Box(
                    modifier = Modifier
                        .align(align)
                        .then(
                            if (isHoriz) Modifier.width(160.dp).height(16.dp)
                            else Modifier.width(16.dp).height(130.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { transientEdge = edge }
                        .pointerInput(edge) {
                            var triggered = false
                            var totalX = 0f
                            var totalY = 0f
                            detectDragGestures(
                                onDragStart = {
                                    triggered = false
                                    totalX = 0f
                                    totalY = 0f
                                }
                            ) { change, dragAmount ->
                                change.consume()
                                totalX += dragAmount.x
                                totalY += dragAmount.y
                                if (!triggered) {
                                    val swipedIn = when (edge) {
                                        DockPosition.BOTTOM -> totalY <= -14f
                                        DockPosition.TOP -> totalY >= 14f
                                        DockPosition.LEFT -> totalX >= 14f
                                        DockPosition.RIGHT -> totalX <= -14f
                                    }
                                    if (swipedIn) {
                                        triggered = true
                                        transientEdge = edge
                                    }
                                }
                            }
                        }
                )
            }

            // Outside-tap catcher when transient dock is visible
            if (transientEdge != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { transientEdge = null }
                )
            }

            val activeEdge = transientEdge
            if (activeEdge != null) {
                val align = when (activeEdge) {
                    DockPosition.BOTTOM -> Alignment.BottomCenter
                    DockPosition.TOP -> Alignment.TopCenter
                    DockPosition.LEFT -> Alignment.CenterStart
                    DockPosition.RIGHT -> Alignment.CenterEnd
                }
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn() + when (activeEdge) {
                        DockPosition.BOTTOM -> slideInVertically { it / 2 }
                        DockPosition.TOP -> slideInVertically { -it / 2 }
                        DockPosition.LEFT -> slideInHorizontally { -it / 2 }
                        DockPosition.RIGHT -> slideInHorizontally { it / 2 }
                    },
                    exit = fadeOut() + when (activeEdge) {
                        DockPosition.BOTTOM -> slideOutVertically { it / 2 }
                        DockPosition.TOP -> slideOutVertically { -it / 2 }
                        DockPosition.LEFT -> slideOutHorizontally { -it / 2 }
                        DockPosition.RIGHT -> slideOutHorizontally { it / 2 }
                    },
                    modifier = Modifier
                        .align(align)
                        .padding(6.dp)
                ) {
                    ObsidianDockPill(
                        position = activeEdge,
                        dockSize = settings.dockSize,
                        pinnedPackages = displayPinned,
                        draggedPkg = draggedPkg,
                        onGoHome = {
                            transientEdge = null
                            onGoHome()
                        },
                        onOpenApps = {
                            transientEdge = null
                            onOpenApps()
                        },
                        onLaunchApp = { pkg ->
                            transientEdge = null
                            onLaunchApp(pkg)
                        },
                        onTilePositioned = { pkg, rect -> tileRectsInRoot[pkg] = rect },
                        onStartDragPkg = { pkg, fingerRoot ->
                            startDrag(pkg, fingerRoot, activeEdge, visiblePinned)
                        },
                        onMoveDragPkg = { fingerRoot -> moveDrag(fingerRoot) },
                        onEndDragPkg = { pkg -> endDrag(pkg, visiblePinned) },
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = pillScale
                                scaleY = pillScale
                            }
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) dockBoundsInRoot = coords.boundsInRoot()
                            }
                    )
                }
            }
        }

        // Floating drag ghost when reordering or pulling a pinned app out of the Dock
        val ghostPkg = draggedPkg
        val localPos = remember(ghostPkg, dragFingerInRoot, rootCoords) {
            val coords = rootCoords
            if (ghostPkg != null && coords != null && coords.isAttached) {
                dragFingerInRoot - coords.localToRoot(Offset.Zero)
            } else null
        }
        var ghostLifted by remember(ghostPkg) { mutableStateOf(false) }
        LaunchedEffect(ghostPkg) { ghostLifted = ghostPkg != null }
        val ghostScale by animateFloatAsState(
            targetValue = when {
                isDraggedOutsideDock -> 0.88f
                ghostLifted -> 1.16f
                else -> 1.0f
            },
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
            label = "inAppDockGhostScale"
        )
        val ghostAlpha by animateFloatAsState(
            targetValue = if (isDraggedOutsideDock) 0.78f else 1f,
            animationSpec = tween(130),
            label = "inAppDockGhostAlpha"
        )
        val ghostLiftPx by animateFloatAsState(
            targetValue = if (ghostLifted) with(density) { 12.dp.toPx() } else 0f,
            animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f),
            label = "inAppDockGhostLift"
        )

        if (ghostPkg != null && localPos != null) {
            val dockSize = settings.dockSize
            val ghostSizePx = with(density) { dockSize.tileDp.dp.toPx() }
            val tileCorner = dockSize.tileCornerDp.dp
            val iconCorner = (dockSize.tileCornerDp - 3).coerceAtLeast(6).dp
            val ghostIconStyle by IconStyler.style.collectAsState()
            val ghostIconPack by IconStyler.iconPack.collectAsState()
            val ghostBmp by produceState<ImageBitmap?>(
                initialValue = null,
                key1 = ghostPkg,
                key2 = ghostIconStyle to ghostIconPack
            ) {
                value = withContext(Dispatchers.IO) {
                    InstalledAppsRepository.getAppIconBitmap(context, ghostPkg, 128)?.asImageBitmap()
                }
            }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (localPos.x - ghostSizePx / 2f).roundToInt(),
                            y = (localPos.y - ghostSizePx / 2f - ghostLiftPx).roundToInt()
                        )
                    }
                    .size(dockSize.tileDp.dp)
                    .graphicsLayer {
                        scaleX = ghostScale
                        scaleY = ghostScale
                        alpha = ghostAlpha
                    }
                    .shadow(16.dp, RoundedCornerShape(tileCorner))
                    .clip(RoundedCornerShape(tileCorner))
                    .background(Color(0xD9161B26))
                    .padding(dockSize.iconInnerPadDp.dp),
                contentAlignment = Alignment.Center
            ) {
                if (ghostBmp != null) {
                    Image(
                        bitmap = ghostBmp!!,
                        contentDescription = ghostPkg,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(iconCorner))
                    )
                }
            }
        }
    }
}

@Composable
private fun ObsidianDockPill(
    position: DockPosition,
    dockSize: DockSize,
    pinnedPackages: List<String>,
    draggedPkg: String?,
    onGoHome: () -> Unit,
    onOpenApps: () -> Unit,
    onLaunchApp: (String) -> Unit,
    onTilePositioned: (String, Rect) -> Unit,
    onStartDragPkg: (String, Offset) -> Unit,
    onMoveDragPkg: (Offset) -> Unit,
    onEndDragPkg: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isHorizontal = position == DockPosition.BOTTOM || position == DockPosition.TOP
    val shape = RoundedCornerShape(dockSize.pillCornerDp.dp)
    val itemSpacing = dockSize.itemSpacingDp.dp
    val dividerLen = dockSize.dividerLengthDp.dp

    val containerMod = modifier
        .clip(shape)
        .background(Color(0xEB0E1016))
        .border(1.dp, Color(0x444A5160), shape)

    if (isHorizontal) {
        val maxW = if (dockSize == DockSize.LARGE) 420.dp else 340.dp
        Row(
            modifier = containerMod.padding(
                horizontal = dockSize.pillMainPadDp.dp,
                vertical = dockSize.pillCrossPadDp.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(itemSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Fixed Home + Apps icons
            DockFixedCoreButtons(dockSize = dockSize, onGoHome = onGoHome, onOpenApps = onOpenApps)

            if (pinnedPackages.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(dividerLen)
                        .background(ObsidianColors.MutedSilver.copy(alpha = 0.28f))
                )
                // Only the pinned list scrolls horizontally
                Row(
                    modifier = Modifier
                        .widthIn(max = maxW)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    pinnedPackages.forEach { pkg ->
                        key(pkg) {
                            DockPinnedAppTile(
                                context = context,
                                packageName = pkg,
                                dockSize = dockSize,
                                isBeingDragged = draggedPkg == pkg,
                                onPositioned = { rect -> onTilePositioned(pkg, rect) },
                                onClick = { onLaunchApp(pkg) },
                                onStartDrag = { fingerRoot -> onStartDragPkg(pkg, fingerRoot) },
                                onMoveDrag = onMoveDragPkg,
                                onEndDrag = { onEndDragPkg(pkg) }
                            )
                        }
                    }
                }
            }
        }
    } else {
        val maxH = if (dockSize == DockSize.LARGE) 290.dp else 240.dp
        Column(
            modifier = containerMod.padding(
                horizontal = dockSize.pillCrossPadDp.dp,
                vertical = dockSize.pillMainPadDp.dp
            ),
            verticalArrangement = Arrangement.spacedBy(itemSpacing),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Fixed Home + Apps icons
            DockFixedCoreButtons(dockSize = dockSize, onGoHome = onGoHome, onOpenApps = onOpenApps)

            if (pinnedPackages.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .width(dividerLen)
                        .height(1.dp)
                        .background(ObsidianColors.MutedSilver.copy(alpha = 0.28f))
                )
                // Only the pinned list scrolls vertically
                Column(
                    modifier = Modifier
                        .heightIn(max = maxH)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(itemSpacing),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    pinnedPackages.forEach { pkg ->
                        key(pkg) {
                            DockPinnedAppTile(
                                context = context,
                                packageName = pkg,
                                dockSize = dockSize,
                                isBeingDragged = draggedPkg == pkg,
                                onPositioned = { rect -> onTilePositioned(pkg, rect) },
                                onClick = { onLaunchApp(pkg) },
                                onStartDrag = { fingerRoot -> onStartDragPkg(pkg, fingerRoot) },
                                onMoveDrag = onMoveDragPkg,
                                onEndDrag = { onEndDragPkg(pkg) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockFixedCoreButtons(
    dockSize: DockSize,
    onGoHome: () -> Unit,
    onOpenApps: () -> Unit
) {
    DockVectorButton(dockSize = dockSize, onClick = onGoHome) {
        Canvas(modifier = Modifier.size(dockSize.homeGlyphDp.dp)) {
            val w = size.width
            val h = size.height
            val p = Path().apply {
                moveTo(w * 0.14f, h * 0.48f)
                lineTo(w * 0.50f, h * 0.16f)
                lineTo(w * 0.86f, h * 0.48f)
                moveTo(w * 0.24f, h * 0.44f)
                lineTo(w * 0.24f, h * 0.84f)
                lineTo(w * 0.76f, h * 0.84f)
                lineTo(w * 0.76f, h * 0.44f)
            }
            drawPath(
                path = p,
                color = ObsidianColors.PureSilver,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    DockVectorButton(dockSize = dockSize, onClick = onOpenApps) {
        Canvas(modifier = Modifier.size(dockSize.drawerGlyphDp.dp)) {
            val coords = listOf(0.20f, 0.50f, 0.80f)
            val cell = size.width * 0.18f
            val corner = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            coords.forEach { ry ->
                coords.forEach { rx ->
                    drawRoundRect(
                        color = ObsidianColors.ChampagneAccent,
                        topLeft = Offset(size.width * rx - cell * 0.5f, size.height * ry - cell * 0.5f),
                        size = Size(cell, cell),
                        cornerRadius = corner
                    )
                }
            }
        }
    }
}

@Composable
private fun DockPinnedAppTile(
    context: android.content.Context,
    packageName: String,
    dockSize: DockSize,
    isBeingDragged: Boolean,
    onPositioned: (Rect) -> Unit,
    onClick: () -> Unit,
    onStartDrag: (Offset) -> Unit,
    onMoveDrag: (Offset) -> Unit,
    onEndDrag: () -> Unit
) {
    val iconStyle by IconStyler.style.collectAsState()
    val iconPack by IconStyler.iconPack.collectAsState()
    val bmp by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = packageName,
        key2 = iconStyle to iconPack
    ) {
        value = withContext(Dispatchers.IO) {
            InstalledAppsRepository.getAppIconBitmap(context, packageName, 128)?.asImageBitmap()
        }
    }
    var tileCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val currentOnPositioned by rememberUpdatedState(onPositioned)
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnStartDrag by rememberUpdatedState(onStartDrag)
    val currentOnMoveDrag by rememberUpdatedState(onMoveDrag)
    val currentOnEndDrag by rememberUpdatedState(onEndDrag)

    val tileAlpha by animateFloatAsState(
        targetValue = if (isBeingDragged) 0.16f else 1f,
        animationSpec = tween(140),
        label = "dockTileAlpha"
    )
    val tileCorner = dockSize.tileCornerDp.dp
    val iconCorner = (dockSize.tileCornerDp - 3).coerceAtLeast(6).dp

    Box(
        modifier = Modifier
            .size(dockSize.tileDp.dp)
            .graphicsLayer { alpha = tileAlpha }
            .onGloballyPositioned { coords ->
                tileCoords = coords
                if (coords.isAttached) {
                    currentOnPositioned(coords.boundsInRoot())
                }
            }
            .clip(RoundedCornerShape(tileCorner))
            .background(Color(0x162C313B))
            .pointerInput(packageName) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val downPos = down.position
                    val touchSlop = viewConfiguration.touchSlop
                    val longPressMs = minOf(viewConfiguration.longPressTimeoutMillis, 320L)
                    val deadline = SystemClock.uptimeMillis() + longPressMs
                    var liftedEarly = false
                    var movedPastSlop = false

                    while (true) {
                        val remaining = deadline - SystemClock.uptimeMillis()
                        if (remaining <= 0L) break
                        val event = withTimeoutOrNull(remaining) { awaitPointerEvent() } ?: break
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            liftedEarly = true
                            change.consume()
                            break
                        }
                        if ((change.position - downPos).getDistance() > touchSlop) {
                            movedPastSlop = true
                            break
                        }
                    }

                    if (liftedEarly) {
                        currentOnClick()
                        return@awaitEachGesture
                    }

                    if (movedPastSlop) {
                        // Let horizontal/vertical Dock scroll handle normal swipe
                        return@awaitEachGesture
                    }

                    // Held past long-press -> drag outside Dock pill to unpin
                    currentOnStartDrag(tileCoords?.localToRoot(downPos) ?: Offset.Zero)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            change.consume()
                            val fingerRoot = tileCoords?.localToRoot(change.position) ?: Offset.Zero
                            currentOnMoveDrag(fingerRoot)
                            if (!change.pressed) {
                                break
                            }
                        }
                    } finally {
                        currentOnEndDrag()
                    }
                }
            }
            .padding(dockSize.iconInnerPadDp.dp),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp!!,
                contentDescription = packageName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(iconCorner))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(dockSize.homeGlyphDp.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(ObsidianColors.ObsidianSubPanel)
            )
        }
    }
}

@Composable
private fun DockVectorButton(
    dockSize: DockSize,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(dockSize.tileDp.dp)
            .clip(RoundedCornerShape(dockSize.tileCornerDp.dp))
            .background(Color(0x1A2C313B))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        icon()
    }
}

/**
 * Circular page indicator with a water-droplet / magnetic metaball bridge effect:
 * the active dot always stays round when settled, and while swiping left or right it
 * stretches and flows smoothly into the target dot proportional to scroll progress.
 */
@Composable
fun LiquidMagneticPageIndicator(
    totalPages: Int,
    currentPagePosition: Float,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (totalPages <= 0) return

    val dotPitch = 16.dp
    val sidePadding = 10.dp
    val totalWidth = dotPitch * (totalPages - 1).coerceAtLeast(0) + sidePadding * 2

    Canvas(
        modifier = modifier
            .size(width = totalWidth, height = 18.dp)
            .pointerInput(totalPages) {
                detectTapGestures { offset ->
                    val pitchPx = dotPitch.toPx()
                    val padPx = sidePadding.toPx()
                    val rawIndex = ((offset.x - padPx) / pitchPx)
                    val tappedIndex = kotlin.math.round(rawIndex).toInt().coerceIn(0, totalPages - 1)
                    onSelectPage(tappedIndex)
                }
            }
    ) {
        val pitch = dotPitch.toPx()
        val firstX = sidePadding.toPx()
        val cy = size.height * 0.5f
        val inactiveRadius = 2.8.dp.toPx()
        val activeRadius = 4.0.dp.toPx()

        // 1. Stationary base dots
        for (i in 0 until totalPages) {
            drawCircle(
                color = ObsidianColors.DimSilver.copy(alpha = 0.55f),
                radius = inactiveRadius,
                center = Offset(firstX + i * pitch, cy)
            )
        }

        val maxIdx = (totalPages - 1).coerceAtLeast(0)
        val clamped = currentPagePosition.coerceIn(0f, maxIdx.toFloat())
        val leftIdx = kotlin.math.floor(clamped).toInt().coerceIn(0, maxIdx)
        val rightIdx = (leftIdx + 1).coerceAtMost(maxIdx)
        val t = (clamped - leftIdx).coerceIn(0f, 1f)

        val xL = firstX + leftIdx * pitch
        val xR = firstX + rightIdx * pitch

        if (leftIdx == rightIdx || t <= 0.002f || t >= 0.998f) {
            val activeX = if (t >= 0.998f) xR else xL
            drawCircle(
                color = ObsidianColors.PureSilver.copy(alpha = 0.14f),
                radius = activeRadius * 1.45f,
                center = Offset(activeX, cy)
            )
            drawCircle(
                color = ObsidianColors.PureSilver,
                radius = activeRadius,
                center = Offset(activeX, cy)
            )
            return@Canvas
        }

        // 2. Active swipe: magnetic pull + fluid volume transfer + concave liquid bridge
        val pull = kotlin.math.sin(t * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
        val r1 = activeRadius * (1f - t).pow(0.42f)
        val r2 = activeRadius * t.pow(0.42f)

        val cL = xL + pitch * 0.25f * t * pull
        val cR = xR - pitch * 0.25f * (1f - t) * pull

        if (r1 > 0.35f) {
            drawCircle(
                color = ObsidianColors.PureSilver.copy(alpha = (r1 / activeRadius) * 0.14f),
                radius = r1 * 1.45f,
                center = Offset(cL, cy)
            )
            drawCircle(
                color = ObsidianColors.PureSilver,
                radius = r1,
                center = Offset(cL, cy)
            )
        }
        if (r2 > 0.35f) {
            drawCircle(
                color = ObsidianColors.PureSilver.copy(alpha = (r2 / activeRadius) * 0.14f),
                radius = r2 * 1.45f,
                center = Offset(cR, cy)
            )
            drawCircle(
                color = ObsidianColors.PureSilver,
                radius = r2,
                center = Offset(cR, cy)
            )
        }

        val d = (cR - cL).coerceAtLeast(0.001f)
        if (pull > 0.16f && r1 > 0.6f && r2 > 0.6f && d > kotlin.math.abs(r1 - r2) + 0.2f) {
            val cosAlpha = ((r1 - r2) / d).coerceIn(-0.96f, 0.96f)
            val sinAlpha = kotlin.math.sqrt((1f - cosAlpha * cosAlpha).coerceAtLeast(0f))

            val p1Top = Offset(cL + r1 * cosAlpha, cy - r1 * sinAlpha)
            val p2Top = Offset(cR + r2 * cosAlpha, cy - r2 * sinAlpha)
            val p1Bottom = Offset(cL + r1 * cosAlpha, cy + r1 * sinAlpha)
            val p2Bottom = Offset(cR + r2 * cosAlpha, cy + r2 * sinAlpha)

            if (p2Top.x > p1Top.x + 0.1f) {
                val bridgeTension = ((pull - 0.16f) / 0.84f).coerceIn(0f, 1f)
                val waistHalf = minOf(r1, r2) * (0.08f + 0.36f * bridgeTension)
                val midX = (p1Top.x + p2Top.x) * 0.5f

                val h1 = ((midX - p1Top.x) * 0.55f).coerceAtLeast(0f)
                val h2 = ((p2Top.x - midX) * 0.55f).coerceAtLeast(0f)

                val bridgePath = Path().apply {
                    moveTo(p1Top.x, p1Top.y)
                    cubicTo(
                        p1Top.x + sinAlpha * h1, p1Top.y + cosAlpha * h1,
                        midX - h1, cy - waistHalf,
                        midX, cy - waistHalf
                    )
                    cubicTo(
                        midX + h2, cy - waistHalf,
                        p2Top.x - sinAlpha * h2, p2Top.y - cosAlpha * h2,
                        p2Top.x, p2Top.y
                    )
                    lineTo(p2Bottom.x, p2Bottom.y)
                    cubicTo(
                        p2Bottom.x - sinAlpha * h2, p2Bottom.y + cosAlpha * h2,
                        midX + h2, cy + waistHalf,
                        midX, cy + waistHalf
                    )
                    cubicTo(
                        midX - h1, cy + waistHalf,
                        p1Bottom.x + sinAlpha * h1, p1Bottom.y - cosAlpha * h1,
                        p1Bottom.x, p1Bottom.y
                    )
                    close()
                }
                drawPath(path = bridgePath, color = ObsidianColors.PureSilver)
            }
        }
    }
}
