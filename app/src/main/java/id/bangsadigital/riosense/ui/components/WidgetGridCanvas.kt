package id.bangsadigital.riosense.ui.components

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.ui.TopBarVoiceMicButton
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toBitmap
import id.bangsadigital.riosense.launcher.AvailableAppWidget
import id.bangsadigital.riosense.launcher.MediaSessionBridge
import id.bangsadigital.riosense.launcher.NowPlayingState
import id.bangsadigital.riosense.launcher.RioSenseAppWidgetController
import id.bangsadigital.riosense.launcher.WeatherCondition
import id.bangsadigital.riosense.launcher.WeatherRepository
import id.bangsadigital.riosense.launcher.WeatherSnapshot
import id.bangsadigital.riosense.model.BuiltInWidgetType
import id.bangsadigital.riosense.model.MaintenanceState
import id.bangsadigital.riosense.model.OdometerSource
import id.bangsadigital.riosense.model.PlacedWidgetItem
import id.bangsadigital.riosense.model.VehicleTelemetry
import id.bangsadigital.riosense.model.WidgetItemKind
import id.bangsadigital.riosense.model.resolveWidgetReflow
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import id.bangsadigital.riosense.ui.i18n.AppStrings
import id.bangsadigital.riosense.ui.i18n.LocalAppLanguage
import id.bangsadigital.riosense.ui.i18n.appStrings
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class GridCellRect(
    val col: Int,
    val row: Int,
    val colSpan: Int,
    val rowSpan: Int
)

private enum class ResizeHandle {
    LEFT,
    RIGHT,
    TOP,
    BOTTOM,
    BOTTOM_RIGHT
}

/**
 * Shared drag-and-drop state holder hoisted above HorizontalPager so dragged Widgets
 * remain lifted continuously under the user's finger across smooth cross-page slides.
 */
class WidgetDragController {
    var draggingItem by mutableStateOf<PlacedWidgetItem?>(null)
    var originWidgetPageIndex by mutableIntStateOf(-1)
    var activeWidgetPageIndex by mutableIntStateOf(-1)
    var selectedItemId by mutableStateOf<String?>(null)
    var isResizing by mutableStateOf(false)
    var fingerInWorkspace by mutableStateOf(Offset.Zero)
    var grabOffsetInWidgetPx by mutableStateOf(Offset.Zero)
    var widgetWidthPx by mutableFloatStateOf(0f)
    var widgetHeightPx by mutableFloatStateOf(0f)
    var hasDraftPage by mutableStateOf(false)
    var activePagePreviewItems by mutableStateOf<List<PlacedWidgetItem>?>(null)
    var previewRect by mutableStateOf<GridCellRect?>(null)

    var workspaceCoords: LayoutCoordinates? = null
    var canvasRectInWorkspace: Rect? = null
    var cellW: Float = 0f
    var cellH: Float = 0f
    var gapPx: Float = 0f
    var stepX: Float = 0f
    var stepY: Float = 0f
    val pageWidgetRects = mutableMapOf<Int, MutableMap<String, Rect>>()
    val pageControlRects = mutableMapOf<Int, MutableMap<String, Rect>>()

    val isDragging: Boolean
        get() = draggingItem != null

    fun startDrag(
        item: PlacedWidgetItem,
        originPage: Int,
        finger: Offset,
        grabOffset: Offset,
        widthPx: Float,
        heightPx: Float,
        initialPreviewItems: List<PlacedWidgetItem>
    ) {
        draggingItem = item
        originWidgetPageIndex = originPage
        activeWidgetPageIndex = originPage
        selectedItemId = item.id
        fingerInWorkspace = finger
        grabOffsetInWidgetPx = grabOffset
        widgetWidthPx = widthPx
        widgetHeightPx = heightPx
        hasDraftPage = false
        activePagePreviewItems = initialPreviewItems
        previewRect = GridCellRect(item.col, item.row, item.colSpan, item.rowSpan)
    }

    fun reset() {
        draggingItem = null
        originWidgetPageIndex = -1
        activeWidgetPageIndex = -1
        isResizing = false
        hasDraftPage = false
        activePagePreviewItems = null
        previewRect = null
    }
}

/**
 * Stationary top header bar rendered above the Widgets pager (matching [LauncherAppDrawerHeader])
 * so only the widget grid content slides when moving between widget pages.
 */
@Composable
fun LauncherWidgetsHeader(
    widgetPageIndex: Int,
    totalWidgetPages: Int,
    gridCols: Int,
    gridRows: Int,
    isEditMode: Boolean,
    onToggleEditMode: (Boolean) -> Unit,
    onOpenWidgetPicker: () -> Unit,
    onBackToHome: () -> Unit,
    modifier: Modifier = Modifier,
    showVoiceMic: Boolean = false,
    isVoiceListening: Boolean = false,
    onToggleVoiceListening: () -> Unit = {},
    onScreenOff: () -> Unit = {}
) {
    val s = appStrings()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = s.widgetsTitle,
                color = ObsidianColors.PureSilver,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (totalWidgetPages > 1) {
                Text(
                    text = "${widgetPageIndex + 1}/$totalWidgetPages",
                    color = ObsidianColors.DimSilver,
                    fontSize = 12.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                )
            }
            if (isEditMode) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF171B24))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${gridCols}×${gridRows}",
                        color = ObsidianColors.MutedSilver,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (isEditMode) {
            HeaderPlusIconButton(onClick = onOpenWidgetPicker)
        } else {
            Row(
                modifier = Modifier.tourTarget(AppTourTarget.WIDGETS_ACTIONS),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showVoiceMic) {
                    TopBarVoiceMicButton(
                        isListening = isVoiceListening,
                        onClick = onToggleVoiceListening
                    )
                }
                HeaderPlusIconButton(onClick = onOpenWidgetPicker)
                HeaderEditGridIconButton(onClick = { onToggleEditMode(true) })
                TopBarScreenOffButton(onClick = onScreenOff)
                LauncherHomeIconButton(onClick = onBackToHome)
            }
        }
    }
}

/**
 * Tablet/iPadOS-style customizable widget grid page featuring iPhone-like jiggle edit mode,
 * borderless monochrome Obsidian styling with top-left `−` remove badges, smooth spring-animated
 * neighbor reflow when dragging or resizing near other widgets, and support for both RioSense
 * built-in cards and real third-party Android app widgets.
 */
@Composable
fun CustomizableWidgetGridPage(
    pageIndex: Int,
    items: List<PlacedWidgetItem>,
    gridCols: Int,
    gridRows: Int,
    telemetry: VehicleTelemetry,
    maintenance: MaintenanceState,
    isPageVisible: Boolean,
    isEditMode: Boolean,
    hasLocationPermission: Boolean = false,
    onRequestLocationPermission: () -> Unit = {},
    appWidgetController: RioSenseAppWidgetController,
    dragController: WidgetDragController,
    onOpenWidgetPicker: () -> Unit,
    onCommitPageLayout: (List<PlacedWidgetItem>) -> Unit,
    onRemoveItem: (id: String) -> Unit,
    onOpenControlsTab: (ControlsTab) -> Unit,
    onSyncOdometer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = appStrings()
    val isId = LocalAppLanguage.current == AppLanguage.ID

    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var isSystemMusicActive by remember { mutableStateOf(false) }

    LaunchedEffect(isPageVisible) {
        if (!isPageVisible) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            val millisIntoMinute = nowMs % 60_000L
            delay((60_000L - millisIntoMinute).coerceAtLeast(1000L))
        }
    }

    LaunchedEffect(isPageVisible) {
        if (!isPageVisible) return@LaunchedEffect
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

    var liveResizeItems by remember(pageIndex) { mutableStateOf(items) }
    var activeResizeId by remember(pageIndex, isEditMode) { mutableStateOf<String?>(null) }

    LaunchedEffect(items, activeResizeId) {
        if (activeResizeId == null) {
            liveResizeItems = items
        }
    }

    LaunchedEffect(items, pageIndex) {
        val validIds = items.mapTo(HashSet(items.size)) { it.id }
        dragController.pageWidgetRects[pageIndex]?.keys?.retainAll(validIds)
    }

    LaunchedEffect(isEditMode, items, dragController.selectedItemId, pageIndex) {
        if (!isEditMode) {
            dragController.pageControlRects[pageIndex]?.clear()
            dragController.isResizing = false
        }
    }

    LaunchedEffect(activeResizeId, isPageVisible) {
        if (isPageVisible) {
            dragController.isResizing = activeResizeId != null
        }
    }

    DisposableEffect(pageIndex) {
        onDispose {
            dragController.pageWidgetRects.remove(pageIndex)
            dragController.pageControlRects.remove(pageIndex)
            if (activeResizeId != null) {
                dragController.isResizing = false
            }
        }
    }

    val draggedWidgetId = dragController.draggingItem?.id
    val isDraggingActiveOnThisPage = dragController.isDragging &&
        dragController.activeWidgetPageIndex == pageIndex
    val isDraggingOriginOnThisPage = dragController.isDragging &&
        dragController.originWidgetPageIndex == pageIndex

    val displayedItems = when {
        activeResizeId != null -> liveResizeItems
        isDraggingActiveOnThisPage ->
            dragController.activePagePreviewItems ?: items.filterNot { it.id == draggedWidgetId }
        isDraggingOriginOnThisPage -> items.filterNot { it.id == draggedWidgetId }
        else -> items
    }

    // Smooth sinusoidal pendulum jiggle running only while in Edit Mode on the visible page
    val jiggleAngle = if (isEditMode && isPageVisible) {
        val transition = rememberInfiniteTransition(label = "widgetJiggle")
        val angle by transition.animateFloat(
            initialValue = -0.65f,
            targetValue = 0.65f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 320, easing = EaseInOutSine),
                repeatMode = RepeatMode.Reverse
            ),
            label = "widgetJiggleAngle"
        )
        angle
    } else {
        0f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 58.dp, bottom = 34.dp)
    ) {
        // Interactive Adaptive Grid Canvas
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    val wsRoot = dragController.workspaceCoords
                    if (isPageVisible && wsRoot != null && wsRoot.isAttached && coords.isAttached) {
                        dragController.canvasRectInWorkspace =
                            wsRoot.localBoundingBoxOf(coords, clipBounds = false)
                    }
                }
        ) {
            val cellGap = 12.dp
            val density = LocalDensity.current
            val gapPx = with(density) { cellGap.toPx() }
            val totalW = with(density) { maxWidth.toPx() }
            val totalH = with(density) { maxHeight.toPx() }
            val cellW = ((totalW - gapPx * (gridCols - 1)) / gridCols).coerceAtLeast(24f)
            val cellH = ((totalH - gapPx * (gridRows - 1)) / gridRows).coerceAtLeast(24f)
            val stepX = cellW + gapPx
            val stepY = cellH + gapPx

            LaunchedEffect(isPageVisible, cellW, cellH, gapPx, stepX, stepY) {
                if (isPageVisible) {
                    dragController.cellW = cellW
                    dragController.cellH = cellH
                    dragController.gapPx = gapPx
                    dragController.stepX = stepX
                    dragController.stepY = stepY
                }
            }

            // Minimal obsidian alignment dots in Edit Mode (no grey grid boxes)
            if (isEditMode) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val dotRadius = 2.dp.toPx()
                    val dotColor = Color(0xFF252B38)
                    for (r in 0 until gridRows) {
                        for (c in 0 until gridCols) {
                            drawCircle(
                                color = dotColor,
                                radius = dotRadius,
                                center = Offset(c * stepX + cellW * 0.5f, r * stepY + cellH * 0.5f)
                            )
                        }
                    }
                }
            }

            // Empty page call-to-action (hidden while dragging a widget over this page)
            if (displayedItems.isEmpty() && !isDraggingActiveOnThisPage) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isId) "Halaman widget ini masih kosong" else "This widget page is empty",
                            color = ObsidianColors.MutedSilver,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        HeaderActionPill(
                            label = if (isId) "+ Tambah Widget" else "+ Add Widget",
                            bgColor = Color(0xFF191D26),
                            textColor = ObsidianColors.PureSilver,
                            onClick = onOpenWidgetPicker
                        )
                    }
                }
            }

            // Subtle shadow-only landing footprint while dragging (not shown during resize)
            if (isDraggingActiveOnThisPage && activeResizeId == null) {
                dragController.previewRect?.let { rect ->
                    val pLeft = rect.col * stepX
                    val pTop = rect.row * stepY
                    val pWidth = rect.colSpan * cellW + (rect.colSpan - 1) * gapPx
                    val pHeight = rect.rowSpan * cellH + (rect.rowSpan - 1) * gapPx
                    val shape = RoundedCornerShape(22.dp)
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(pLeft.roundToInt(), pTop.roundToInt()) }
                            .size(
                                width = with(density) { pWidth.toDp() },
                                height = with(density) { pHeight.toDp() }
                            )
                            .shadow(18.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                            .clip(shape)
                            .background(Color(0x8C0A0C10))
                    )
                }
            }

            val latestLiveItems by rememberUpdatedState(displayedItems)
            val latestPersistedItems by rememberUpdatedState(items)

            displayedItems.forEachIndexed { idx, item ->
                if (item.id == draggedWidgetId) return@forEachIndexed
                key(item.id) {
                    val clampedCol = item.col.coerceIn(0, (gridCols - 1).coerceAtLeast(0))
                    val clampedRow = item.row.coerceIn(0, (gridRows - 1).coerceAtLeast(0))
                    val clampedSpanW = item.colSpan.coerceIn(1, gridCols - clampedCol)
                    val clampedSpanH = item.rowSpan.coerceIn(1, gridRows - clampedRow)

                    val targetLeftPx = clampedCol * stepX
                    val targetTopPx = clampedRow * stepY
                    val targetWPx = clampedSpanW * cellW + (clampedSpanW - 1) * gapPx
                    val targetHPx = clampedSpanH * cellH + (clampedSpanH - 1) * gapPx

                    val springSpec = remember { spring<Float>(dampingRatio = 0.82f, stiffness = 420f) }
                    val animLeftPx by animateFloatAsState(targetLeftPx, springSpec, label = "wx")
                    val animTopPx by animateFloatAsState(targetTopPx, springSpec, label = "wy")
                    val animWPx by animateFloatAsState(targetWPx, springSpec, label = "ww")
                    val animHPx by animateFloatAsState(targetHPx, springSpec, label = "wh")

                    val isResizingThis = isEditMode && activeResizeId == item.id
                    val curWPx = animWPx
                    val curHPx = animHPx

                    val boxWDp = with(density) { curWPx.coerceAtLeast(24f).toDp() }
                    val boxHDp = with(density) { curHPx.coerceAtLeast(24f).toDp() }

                    val isSelected = isEditMode && dragController.selectedItemId == item.id
                    val minSpanW = item.builtInType?.minColSpan ?: 1
                    val minSpanH = item.builtInType?.minRowSpan ?: 1
                    val latestItem by rememberUpdatedState(item)

                    val widgetRotation = when {
                        !isEditMode || isResizingThis -> 0f
                        idx % 2 == 0 -> jiggleAngle
                        else -> -jiggleAngle
                    }
                    val widgetScale = when {
                        isEditMode -> 0.985f
                        else -> 1f
                    }
                    val widgetAlpha = when {
                        isEditMode -> 0.92f
                        else -> 1f
                    }

                    Box(
                        modifier = Modifier
                            .zIndex(if (isResizingThis) 10f else if (isSelected) 5f else 1f)
                            .offset { IntOffset(animLeftPx.roundToInt(), animTopPx.roundToInt()) }
                            .size(width = boxWDp, height = boxHDp)
                            .onGloballyPositioned { coords ->
                                if (!dragController.isDragging) {
                                    val wsRoot = dragController.workspaceCoords
                                    if (wsRoot != null && wsRoot.isAttached && coords.isAttached) {
                                        dragController.pageWidgetRects
                                            .getOrPut(pageIndex) { mutableMapOf() }[item.id] =
                                            wsRoot.localBoundingBoxOf(coords, clipBounds = false)
                                    }
                                }
                            }
                            .graphicsLayer {
                                rotationZ = widgetRotation
                                scaleX = widgetScale
                                scaleY = widgetScale
                                clip = false
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (isResizingThis) {
                                        Modifier.shadow(
                                            elevation = 26.dp,
                                            shape = RoundedCornerShape(22.dp),
                                            ambientColor = Color.Black,
                                            spotColor = Color.Black
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .graphicsLayer {
                                    alpha = widgetAlpha
                                }
                        ) {
                            WidgetCardContent(
                                item = item,
                                timeStr = timeStr,
                                dateStr = dateStr,
                                nowPlaying = nowPlaying,
                                isAudioActive = isAudioActive,
                                isPageVisible = isPageVisible,
                                trackProgress = trackProgress,
                                weather = weather,
                                telemetry = telemetry,
                                dueCount = dueCount,
                                odoText = odoText,
                                odometerSynced = maintenance.odometerSynced,
                                odometerSource = maintenance.odometerSource,
                                isId = isId,
                                isEditMode = isEditMode,
                                s = s,
                                widthDp = boxWDp.value.roundToInt(),
                                heightDp = boxHDp.value.roundToInt(),
                                appWidgetController = appWidgetController,
                                onRefreshWeather = {
                                    if (hasLocationPermission) {
                                        scope.launch { WeatherRepository.refreshIfStale(context, force = true) }
                                    } else {
                                        onRequestLocationPermission()
                                    }
                                },
                                onOpenControlsTab = onOpenControlsTab,
                                onSyncOdometer = onSyncOdometer
                            )
                        }

                        if (isEditMode) {
                            // Touch shield preventing AndroidView widgets from intercepting taps during Edit Mode
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(22.dp))
                                    .pointerInput(item.id) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false)
                                        }
                                    }
                            )

                            // Unclipped full-circle monochrome Obsidian `−` remove button protruding cleanly outside top-left
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .offset(x = (-6).dp, y = (-6).dp)
                                    .zIndex(2f)
                                    .size(24.dp)
                                    .aspectRatio(1f)
                                    .onGloballyPositioned { coords ->
                                        val wsRoot = dragController.workspaceCoords
                                        if (wsRoot != null && wsRoot.isAttached && coords.isAttached) {
                                            dragController.pageControlRects
                                                .getOrPut(pageIndex) { mutableMapOf() }["remove:${item.id}"] =
                                                wsRoot.localBoundingBoxOf(coords, clipBounds = false).inflate(6f)
                                        }
                                    }
                                    .shadow(8.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                                    .clip(CircleShape)
                                    .background(Color(0xF51A1E28))
                                    .border(2.dp, ObsidianColors.MutedSilver.copy(alpha = 0.78f), CircleShape)
                                    .clickable {
                                        if (dragController.selectedItemId == item.id) {
                                            dragController.selectedItemId = null
                                        }
                                        onRemoveItem(item.id)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.size(10.dp)) {
                                    drawLine(
                                        color = ObsidianColors.PureSilver,
                                        start = Offset(0f, size.height * 0.5f),
                                        end = Offset(size.width, size.height * 0.5f),
                                        strokeWidth = 1.7.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }

                            // Subtle monochrome resize handles (corner always visible; 4 edge pills when selected)
                            val handles = if (isSelected) {
                                listOf(
                                    ResizeHandle.LEFT,
                                    ResizeHandle.RIGHT,
                                    ResizeHandle.TOP,
                                    ResizeHandle.BOTTOM,
                                    ResizeHandle.BOTTOM_RIGHT
                                )
                            } else {
                                listOf(ResizeHandle.BOTTOM_RIGHT)
                            }

                            handles.forEach { handle ->
                                ResizeHandlePill(
                                    handle = handle,
                                    highlighted = isSelected,
                                    itemId = item.id,
                                    getCurrentItem = { latestItem },
                                    getLivePageItems = { latestLiveItems },
                                    getPersistedItems = { latestPersistedItems },
                                    minColSpan = minSpanW,
                                    minRowSpan = minSpanH,
                                    gridCols = gridCols,
                                    gridRows = gridRows,
                                    stepX = stepX,
                                    stepY = stepY,
                                    onPositioned = { coords ->
                                        val wsRoot = dragController.workspaceCoords
                                        if (wsRoot != null && wsRoot.isAttached && coords.isAttached) {
                                            dragController.pageControlRects
                                                .getOrPut(pageIndex) { mutableMapOf() }["resize:${item.id}:${handle.name}"] =
                                                wsRoot.localBoundingBoxOf(coords, clipBounds = false).inflate(6f)
                                        }
                                    },
                                    onStart = {
                                        dragController.selectedItemId = latestItem.id
                                        dragController.isResizing = true
                                        activeResizeId = latestItem.id
                                    },
                                    onLiveReflow = { _, updatedLayout ->
                                        if (updatedLayout != null) {
                                            liveResizeItems = updatedLayout
                                        }
                                    },
                                    onCommit = { finalLayout ->
                                        activeResizeId = null
                                        dragController.isResizing = false
                                        liveResizeItems = finalLayout
                                        onCommitPageLayout(finalLayout)
                                    },
                                    onCancel = { fallbackLayout ->
                                        activeResizeId = null
                                        dragController.isResizing = false
                                        liveResizeItems = fallbackLayout
                                    }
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
internal fun WidgetCardContent(
    item: PlacedWidgetItem,
    timeStr: String,
    dateStr: String,
    nowPlaying: NowPlayingState,
    isAudioActive: Boolean,
    isPageVisible: Boolean,
    trackProgress: Float,
    weather: WeatherSnapshot,
    telemetry: VehicleTelemetry,
    dueCount: Int,
    odoText: String,
    odometerSynced: Boolean,
    odometerSource: OdometerSource,
    isId: Boolean,
    isEditMode: Boolean,
    s: AppStrings,
    widthDp: Int,
    heightDp: Int,
    appWidgetController: RioSenseAppWidgetController,
    onRefreshWeather: () -> Unit,
    onOpenControlsTab: (ControlsTab) -> Unit,
    onSyncOdometer: () -> Unit = {}
) {
    when (item.kind) {
        WidgetItemKind.BUILT_IN -> {
            when (item.builtInType) {
                BuiltInWidgetType.CLOCK -> {
                    RioSenseClockWidgetCard(
                        timeStr = timeStr,
                        dateStr = dateStr,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                BuiltInWidgetType.MUSIC -> {
                    RioSenseMusicWidgetCard(
                        nowPlaying = nowPlaying,
                        isAudioActive = isAudioActive,
                        isPageVisible = isPageVisible,
                        trackProgress = trackProgress,
                        isId = isId,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                BuiltInWidgetType.WEATHER -> {
                    RioSenseWeatherWidgetCard(
                        weather = weather,
                        isId = isId,
                        onRefresh = {
                            if (!isEditMode) {
                                onRefreshWeather()
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                BuiltInWidgetType.VEHICLE -> {
                    RioSenseVehicleWidgetCard(
                        telemetry = telemetry,
                        dueCount = dueCount,
                        odoText = odoText,
                        odometerSynced = odometerSynced,
                        odometerSource = odometerSource,
                        s = s,
                        onOpenControlsTab = { tab ->
                            if (!isEditMode) onOpenControlsTab(tab)
                        },
                        onSyncOdometer = {
                            if (!isEditMode) onSyncOdometer()
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                null -> Unit
            }
        }

        WidgetItemKind.APP_WIDGET -> {
            ExternalAppWidgetCard(
                appWidgetId = item.appWidgetId,
                fallbackTitle = item.providerComponent?.substringAfterLast('.') ?: "Widget",
                widthDp = widthDp,
                heightDp = heightDp,
                appWidgetController = appWidgetController,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Floating lifted drag ghost rendered above HorizontalPager so a dragged widget stays
 * continuously held under the finger across smooth cross-page slides.
 */
@Composable
fun BoxScope.WidgetDragOverlay(
    dragController: WidgetDragController,
    telemetry: VehicleTelemetry,
    maintenance: MaintenanceState,
    appWidgetController: RioSenseAppWidgetController
) {
    val activeDrag = dragController.draggingItem ?: return
    val density = LocalDensity.current
    val context = LocalContext.current
    val s = appStrings()
    val isId = LocalAppLanguage.current == AppLanguage.ID

    val nowPlaying by MediaSessionBridge.nowPlaying.collectAsState()
    val weatherState by WeatherRepository.weather.collectAsState()
    val weather = weatherState ?: remember { WeatherRepository.loadCached(context) }
    val nowMs = remember(activeDrag.id) { System.currentTimeMillis() }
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

    var lifted by remember(activeDrag.id) { mutableStateOf(false) }
    LaunchedEffect(activeDrag.id) { lifted = true }
    val ghostScale by animateFloatAsState(
        targetValue = if (lifted) 1.03f else 0.985f,
        animationSpec = spring(stiffness = 460f, dampingRatio = 0.78f),
        label = "widgetGhostScale"
    )

    val fingerPos = dragController.fingerInWorkspace
    val grabOffset = dragController.grabOffsetInWidgetPx
    val widthPx = dragController.widgetWidthPx.coerceAtLeast(24f)
    val heightPx = dragController.widgetHeightPx.coerceAtLeast(24f)
    val widthDp = with(density) { widthPx.toDp() }
    val heightDp = with(density) { heightPx.toDp() }
    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = Modifier
            .zIndex(20f)
            .offset {
                IntOffset(
                    (fingerPos.x - grabOffset.x).roundToInt(),
                    (fingerPos.y - grabOffset.y).roundToInt()
                )
            }
            .size(width = widthDp, height = heightDp)
            .graphicsLayer {
                scaleX = ghostScale
                scaleY = ghostScale
                alpha = 0.96f
            }
            .shadow(
                elevation = 26.dp,
                shape = shape,
                ambientColor = Color.Black,
                spotColor = Color.Black
            )
    ) {
        WidgetCardContent(
            item = activeDrag,
            timeStr = timeStr,
            dateStr = dateStr,
            nowPlaying = nowPlaying,
            isAudioActive = nowPlaying.isPlaying,
            isPageVisible = true,
            trackProgress = if (nowPlaying.durationMs > 0L) {
                (nowPlaying.positionMs.toFloat() / nowPlaying.durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            },
            weather = weather,
            telemetry = telemetry,
            dueCount = dueCount,
            odoText = odoText,
            odometerSynced = maintenance.odometerSynced,
            odometerSource = maintenance.odometerSource,
            isId = isId,
            isEditMode = true,
            s = s,
            widthDp = widthDp.value.roundToInt(),
            heightDp = heightDp.value.roundToInt(),
            appWidgetController = appWidgetController,
            onRefreshWeather = {},
            onOpenControlsTab = {}
        )
    }
}

@Composable
private fun BoxScope.ResizeHandlePill(
    handle: ResizeHandle,
    highlighted: Boolean,
    itemId: String,
    getCurrentItem: () -> PlacedWidgetItem,
    getLivePageItems: () -> List<PlacedWidgetItem>,
    getPersistedItems: () -> List<PlacedWidgetItem>,
    minColSpan: Int,
    minRowSpan: Int,
    gridCols: Int,
    gridRows: Int,
    stepX: Float,
    stepY: Float,
    onPositioned: (LayoutCoordinates) -> Unit,
    onStart: () -> Unit,
    onLiveReflow: (GridCellRect?, List<PlacedWidgetItem>?) -> Unit,
    onCommit: (List<PlacedWidgetItem>) -> Unit,
    onCancel: (List<PlacedWidgetItem>) -> Unit
) {
    val alignment = when (handle) {
        ResizeHandle.LEFT -> Alignment.CenterStart
        ResizeHandle.RIGHT -> Alignment.CenterEnd
        ResizeHandle.TOP -> Alignment.TopCenter
        ResizeHandle.BOTTOM -> Alignment.BottomCenter
        ResizeHandle.BOTTOM_RIGHT -> Alignment.BottomEnd
    }

    val touchSizeModifier = when (handle) {
        ResizeHandle.LEFT, ResizeHandle.RIGHT -> Modifier.size(width = 22.dp, height = 38.dp)
        ResizeHandle.TOP, ResizeHandle.BOTTOM -> Modifier.size(width = 38.dp, height = 22.dp)
        ResizeHandle.BOTTOM_RIGHT -> Modifier.size(28.dp)
    }

    val touchOffset = when (handle) {
        ResizeHandle.LEFT -> Modifier.offset(x = (-6).dp)
        ResizeHandle.RIGHT -> Modifier.offset(x = 6.dp)
        ResizeHandle.TOP -> Modifier.offset(y = (-6).dp)
        ResizeHandle.BOTTOM -> Modifier.offset(y = 6.dp)
        ResizeHandle.BOTTOM_RIGHT -> Modifier.offset(x = 3.dp, y = 3.dp)
    }

    val latestStart by rememberUpdatedState(onStart)
    val latestLiveReflow by rememberUpdatedState(onLiveReflow)
    val latestCommit by rememberUpdatedState(onCommit)
    val latestCancel by rememberUpdatedState(onCancel)

    Box(
        modifier = Modifier
            .align(alignment)
            .then(touchOffset)
            .then(touchSizeModifier)
            .onGloballyPositioned(onPositioned)
            .pointerInput(itemId, handle, gridCols, gridRows, stepX, stepY) {
                var totalDelta = Offset.Zero
                var startItem: PlacedWidgetItem? = null
                var baseItems: List<PlacedWidgetItem> = emptyList()
                var lastResolvedLayout: List<PlacedWidgetItem>? = null

                detectDragGestures(
                    onDragStart = {
                        totalDelta = Offset.Zero
                        val cur = getCurrentItem()
                        startItem = cur
                        baseItems = getLivePageItems()
                        lastResolvedLayout = baseItems
                        latestStart()
                        latestLiveReflow(GridCellRect(cur.col, cur.row, cur.colSpan, cur.rowSpan), null)
                    },
                    onDragCancel = {
                        totalDelta = Offset.Zero
                        startItem = null
                        latestCancel(getPersistedItems())
                    },
                    onDragEnd = {
                        val finalLayout = lastResolvedLayout ?: getLivePageItems()
                        totalDelta = Offset.Zero
                        startItem = null
                        latestCommit(finalLayout)
                    }
                ) { change, dragAmount ->
                    change.consume()
                    totalDelta += dragAmount
                    val cur = startItem ?: return@detectDragGestures
                    val dCols = (totalDelta.x / stepX).roundToInt()
                    val dRows = (totalDelta.y / stepY).roundToInt()

                    val next = when (handle) {
                        ResizeHandle.RIGHT -> GridCellRect(
                            col = cur.col,
                            row = cur.row,
                            colSpan = (cur.colSpan + dCols).coerceIn(minColSpan, (gridCols - cur.col).coerceAtLeast(minColSpan)),
                            rowSpan = cur.rowSpan
                        )

                        ResizeHandle.LEFT -> {
                            val rightEdge = cur.col + cur.colSpan
                            val newCol = (cur.col + dCols).coerceIn(0, (rightEdge - minColSpan).coerceAtLeast(0))
                            GridCellRect(
                                col = newCol,
                                row = cur.row,
                                colSpan = (rightEdge - newCol).coerceAtLeast(minColSpan),
                                rowSpan = cur.rowSpan
                            )
                        }

                        ResizeHandle.BOTTOM -> GridCellRect(
                            col = cur.col,
                            row = cur.row,
                            colSpan = cur.colSpan,
                            rowSpan = (cur.rowSpan + dRows).coerceIn(minRowSpan, (gridRows - cur.row).coerceAtLeast(minRowSpan))
                        )

                        ResizeHandle.TOP -> {
                            val bottomEdge = cur.row + cur.rowSpan
                            val newRow = (cur.row + dRows).coerceIn(0, (bottomEdge - minRowSpan).coerceAtLeast(0))
                            GridCellRect(
                                col = cur.col,
                                row = newRow,
                                colSpan = cur.colSpan,
                                rowSpan = (bottomEdge - newRow).coerceAtLeast(minRowSpan)
                            )
                        }

                        ResizeHandle.BOTTOM_RIGHT -> GridCellRect(
                            col = cur.col,
                            row = cur.row,
                            colSpan = (cur.colSpan + dCols).coerceIn(minColSpan, (gridCols - cur.col).coerceAtLeast(minColSpan)),
                            rowSpan = (cur.rowSpan + dRows).coerceIn(minRowSpan, (gridRows - cur.row).coerceAtLeast(minRowSpan))
                        )
                    }

                    val reflowed = resolveWidgetReflow(
                        pageItems = baseItems,
                        movingId = cur.id,
                        targetCol = next.col,
                        targetRow = next.row,
                        targetColSpan = next.colSpan,
                        targetRowSpan = next.rowSpan,
                        gridCols = gridCols,
                        gridRows = gridRows
                    )
                    if (reflowed != null) {
                        lastResolvedLayout = reflowed
                        latestLiveReflow(next, reflowed)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val pillColor = if (highlighted) {
            ObsidianColors.PureSilver.copy(alpha = 0.34f)
        } else {
            ObsidianColors.MutedSilver.copy(alpha = 0.24f)
        }
        when (handle) {
            ResizeHandle.LEFT, ResizeHandle.RIGHT -> {
                Box(
                    modifier = Modifier
                        .size(width = 3.5.dp, height = 20.dp)
                        .clip(CircleShape)
                        .background(pillColor)
                )
            }

            ResizeHandle.TOP, ResizeHandle.BOTTOM -> {
                Box(
                    modifier = Modifier
                        .size(width = 20.dp, height = 3.5.dp)
                        .clip(CircleShape)
                        .background(pillColor)
                )
            }

            ResizeHandle.BOTTOM_RIGHT -> {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .shadow(4.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                        .clip(CircleShape)
                        .background(Color(0x88222733)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(6.dp)) {
                        drawCircle(color = pillColor, radius = 2.dp.toPx())
                    }
                }
            }
        }
    }
}

@Composable
private fun ExternalAppWidgetCard(
    appWidgetId: Int,
    fallbackTitle: String,
    widthDp: Int,
    heightDp: Int,
    appWidgetController: RioSenseAppWidgetController,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hostView = remember(appWidgetId) {
        appWidgetController.createHostView(context, appWidgetId)
    }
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
            .background(Color(0xFF0E1117)),
        contentAlignment = Alignment.Center
    ) {
        if (hostView != null) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        (hostView.parent as? ViewGroup)?.removeView(hostView)
                        addView(
                            hostView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                update = { frame ->
                    if (hostView.parent !== frame) {
                        (hostView.parent as? ViewGroup)?.removeView(hostView)
                        frame.removeAllViews()
                        frame.addView(
                            hostView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                    appWidgetController.updateHostViewSize(hostView, widthDp, heightDp)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Text(
                    text = fallbackTitle,
                    color = ObsidianColors.MutedSilver,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Widget Unavailable",
                    color = ObsidianColors.DimSilver,
                    fontSize = 10.sp
                )
            }
        }
    }
}

/**
 * Centered Spotlight-style Obsidian modal allowing users to add RioSense built-in widgets or
 * third-party Android app widgets to their customizable multi-page widget grid.
 */
@Composable
fun WidgetPickerOverlay(
    visible: Boolean,
    gridCols: Int,
    appWidgetController: RioSenseAppWidgetController,
    onAddBuiltInWidget: (BuiltInWidgetType) -> Unit,
    onSelectAppWidget: (AvailableAppWidget) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isId = LocalAppLanguage.current == AppLanguage.ID
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = RioSense, 1 = Android Apps
    var query by remember { mutableStateOf("") }
    var availableAppWidgets by remember { mutableStateOf<List<AvailableAppWidget>>(emptyList()) }
    var isLoadingAppWidgets by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(visible, gridCols) {
        if (visible) {
            query = ""
            isLoadingAppWidgets = true
            availableAppWidgets = withContext(Dispatchers.IO) {
                appWidgetController.loadInstalledWidgets(gridCols)
            }
            isLoadingAppWidgets = false
        }
    }

    LaunchedEffect(visible, selectedTab) {
        if (visible && selectedTab == 1) {
            delay(80L)
            runCatching { focusRequester.requestFocus() }
        }
    }

    val filteredAppWidgets = remember(availableAppWidgets, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            availableAppWidgets
        } else {
            availableAppWidgets.filter {
                it.appLabel.lowercase().contains(q) ||
                    it.widgetLabel.lowercase().contains(q)
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.94f),
        exit = fadeOut() + scaleOut(targetScale = 0.94f),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            val modalShape = RoundedCornerShape(22.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .widthIn(max = 760.dp)
                    .fillMaxHeight(0.84f)
                    .heightIn(max = 500.dp)
                    .shadow(
                        elevation = 28.dp,
                        shape = modalShape,
                        ambientColor = Color.Black,
                        spotColor = Color.Black
                    )
                    .clip(modalShape)
                    .background(Color(0xF711141C))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (isId) "Tambah Widget" else "Add Widget",
                        color = ObsidianColors.PureSilver,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val tabs = listOf(
                        "Default",
                        if (isId) "Widget Aplikasi" else "App Widgets"
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tabs.forEachIndexed { index, label ->
                            val isSelected = selectedTab == index
                            Column(
                                modifier = Modifier
                                    .width(IntrinsicSize.Max)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { selectedTab = index },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelected) ObsidianColors.PureSilver else ObsidianColors.MutedSilver,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    modifier = Modifier.padding(vertical = 6.dp)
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
                }

                if (selectedTab == 0) {
                    val builtInItems = remember(gridCols) {
                        val rightCols = (gridCols - 2).coerceAtLeast(2)
                        listOf(
                            Triple(
                                BuiltInWidgetType.CLOCK,
                                if (isId) "Jam & Tanggal Dot-Matrix" else "Dot-Matrix Clock & Date",
                                "2×2"
                            ),
                            Triple(
                                BuiltInWidgetType.MUSIC,
                                if (isId) "Pemutar Musik & Spektrum" else "Music Player & Spectrum",
                                "2×2"
                            ),
                            Triple(
                                BuiltInWidgetType.WEATHER,
                                if (isId) "Cuaca & Prakiraan 5 Hari" else "Weather & 5-Day Forecast",
                                "${rightCols}×2"
                            ),
                            Triple(
                                BuiltInWidgetType.VEHICLE,
                                if (isId) "Info Kendaraan & Shortcut" else "Vehicle Info & Shortcuts",
                                "${rightCols}×2"
                            )
                        )
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(builtInItems, key = { it.first.name }) { (type, title, spanLabel) ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onAddBuiltInWidget(type) }
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(94.dp)
                                        .shadow(
                                            elevation = 10.dp,
                                            shape = RoundedCornerShape(16.dp),
                                            ambientColor = Color.Black,
                                            spotColor = Color.Black
                                        )
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFF141821)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BuiltInWidgetMiniPreview(type)
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = title,
                                        color = ObsidianColors.PureSilver,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = spanLabel,
                                        color = ObsidianColors.DimSilver,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF161A23))
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = if (isId) "Cari widget aplikasi (Spotify, Maps, Kalender...)" else "Search app widgets...",
                                color = ObsidianColors.DimSilver,
                                fontSize = 12.sp
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            cursorBrush = SolidColor(ObsidianColors.PureSilver),
                            textStyle = TextStyle(
                                color = ObsidianColors.PureSilver,
                                fontSize = 12.sp
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {}),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }

                    when {
                        isLoadingAppWidgets -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isId) "Memuat preview widget aplikasi..." else "Loading app widget previews...",
                                    color = ObsidianColors.MutedSilver,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        filteredAppWidgets.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isId) "Tidak ada widget aplikasi yang cocok" else "No matching app widgets found",
                                    color = ObsidianColors.DimSilver,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        else -> {
                            val groupedAppWidgets = remember(filteredAppWidgets) {
                                filteredAppWidgets.groupBy { it.appPackage }.values.toList()
                            }

                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 152.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                groupedAppWidgets.forEach { group ->
                                    val first = group.first()
                                    item(
                                        key = "header_${first.appPackage}",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        val groupIconBitmap by produceState<ImageBitmap?>(
                                            initialValue = null,
                                            first.appPackage
                                        ) {
                                            value = withContext(Dispatchers.IO) {
                                                runCatching {
                                                    context.packageManager
                                                        .getApplicationIcon(first.appPackage)
                                                        .toBitmap(width = 48, height = 48)
                                                        .asImageBitmap()
                                                }.getOrNull()
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            val hdrIcon = groupIconBitmap
                                            if (hdrIcon != null) {
                                                Image(
                                                    bitmap = hdrIcon,
                                                    contentDescription = first.appLabel,
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                )
                                            }
                                            Text(
                                                text = first.appLabel,
                                                color = ObsidianColors.PureSilver,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${group.size}",
                                                color = ObsidianColors.DimSilver,
                                                fontSize = 10.5.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }

                                    items(
                                        group,
                                        key = { it.providerInfo.provider.flattenToString() }
                                    ) { widget ->
                                        val previewBitmap by produceState<ImageBitmap?>(
                                            initialValue = null,
                                            widget.providerInfo.provider
                                        ) {
                                            value = appWidgetController
                                                .loadWidgetPreviewBitmap(context, widget.providerInfo)
                                                ?.asImageBitmap()
                                        }

                                        val iconBitmap by produceState<ImageBitmap?>(
                                            initialValue = null,
                                            widget.appPackage
                                        ) {
                                            value = withContext(Dispatchers.IO) {
                                                runCatching {
                                                    context.packageManager
                                                        .getApplicationIcon(widget.appPackage)
                                                        .toBitmap(width = 64, height = 64)
                                                        .asImageBitmap()
                                                }.getOrNull()
                                            }
                                        }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable { onSelectAppWidget(widget) }
                                                .padding(vertical = 4.dp, horizontal = 2.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(92.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                val previewBmp = previewBitmap
                                                val iconBmp = iconBitmap
                                                if (previewBmp != null) {
                                                    Image(
                                                        bitmap = previewBmp,
                                                        contentDescription = widget.widgetLabel,
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clip(RoundedCornerShape(12.dp))
                                                    )
                                                } else if (iconBmp != null) {
                                                    Image(
                                                        bitmap = iconBmp,
                                                        contentDescription = widget.appLabel,
                                                        modifier = Modifier.size(42.dp)
                                                    )
                                                }
                                            }

                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = widget.widgetLabel,
                                                    color = ObsidianColors.PureSilver,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${widget.defaultColSpan}×${widget.defaultRowSpan}",
                                                    color = ObsidianColors.DimSilver,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuiltInWidgetMiniPreview(type: BuiltInWidgetType) {
    when (type) {
        BuiltInWidgetType.CLOCK -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DotMatrixText(
                    text = "07:38",
                    dotSize = 2.6.dp,
                    dotGap = 1.0.dp,
                    charGap = 3.0.dp,
                    color = ObsidianColors.PureSilver
                )
                Box(
                    modifier = Modifier
                        .size(width = 76.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(ObsidianColors.DimSilver.copy(alpha = 0.6f))
                )
            }
        }

        BuiltInWidgetType.MUSIC -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF191D27)),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(16.dp)) {
                            drawCircle(
                                color = ObsidianColors.MutedSilver.copy(alpha = 0.6f),
                                radius = size.minDimension * 0.42f,
                                style = Stroke(width = 1.2.dp.toPx())
                            )
                            drawCircle(
                                color = ObsidianColors.PureSilver,
                                radius = size.minDimension * 0.12f
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(ObsidianColors.PureSilver.copy(alpha = 0.8f))
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawCircle(
                                        color = ObsidianColors.PureSilver.copy(alpha = 0.7f),
                                        style = Stroke(width = 1.2.dp.toPx())
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(width = 24.dp, height = 3.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianColors.DimSilver)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    val heights = listOf(8, 13, 18, 11, 20, 15, 9, 17, 12, 7)
                    heights.forEach { h ->
                        Box(
                            modifier = Modifier
                                .size(width = 6.dp, height = h.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(ObsidianColors.CobaltAccent.copy(alpha = 0.75f))
                        )
                    }
                }
            }
        }

        BuiltInWidgetType.WEATHER -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DotMatrixWeatherIcon(
                            condition = WeatherCondition.PARTLY_CLOUDY,
                            modifier = Modifier.size(22.dp)
                        )
                        DotMatrixText(
                            text = "29°",
                            dotSize = 2.0.dp,
                            dotGap = 0.8.dp,
                            charGap = 2.4.dp,
                            color = ObsidianColors.PureSilver
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(ObsidianColors.MutedSilver.copy(alpha = 0.55f))
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val icons = listOf(
                        WeatherCondition.SUNNY,
                        WeatherCondition.PARTLY_CLOUDY,
                        WeatherCondition.CLOUDY,
                        WeatherCondition.RAIN,
                        WeatherCondition.SUNNY
                    )
                    icons.forEach { cond ->
                        DotMatrixWeatherIcon(
                            condition = cond,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        BuiltInWidgetType.VEHICLE -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DotMatrixText(
                        text = "48,250",
                        dotSize = 1.7.dp,
                        dotGap = 0.7.dp,
                        charGap = 2.0.dp,
                        color = ObsidianColors.PureSilver
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 28.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(ObsidianColors.EmeraldNominal.copy(alpha = 0.75f))
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ServiceWrenchVectorIcon(
                        tint = ObsidianColors.MutedSilver,
                        modifier = Modifier.size(13.dp)
                    )
                    TripRouteVectorIcon(
                        tint = ObsidianColors.MutedSilver,
                        modifier = Modifier.size(13.dp)
                    )
                    SettingsGearVectorIcon(
                        tint = ObsidianColors.MutedSilver,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderActionPill(
    label: String,
    bgColor: Color,
    textColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun HeaderPlusIconButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val stroke = 1.7.dp.toPx()
            val c = ObsidianColors.PureSilver
            drawLine(
                color = c,
                start = Offset(size.width * 0.5f, size.height * 0.14f),
                end = Offset(size.width * 0.5f, size.height * 0.86f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = c,
                start = Offset(size.width * 0.14f, size.height * 0.5f),
                end = Offset(size.width * 0.86f, size.height * 0.5f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun HeaderEditGridIconButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val cell = size.width * 0.36f
            val r = CornerRadius(2.dp.toPx())
            val stroke = 1.4.dp.toPx()
            val c = ObsidianColors.MutedSilver
            val positions = listOf(
                Offset(size.width * 0.08f, size.height * 0.08f),
                Offset(size.width * 0.56f, size.height * 0.08f),
                Offset(size.width * 0.08f, size.height * 0.56f),
                Offset(size.width * 0.56f, size.height * 0.56f)
            )
            positions.forEach { pos ->
                drawRoundRect(
                    color = c,
                    topLeft = pos,
                    size = Size(cell, cell),
                    cornerRadius = r,
                    style = Stroke(width = stroke)
                )
            }
        }
    }
}
