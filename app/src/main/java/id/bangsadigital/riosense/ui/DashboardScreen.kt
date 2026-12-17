package id.bangsadigital.riosense.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.BuildConfig
import id.bangsadigital.riosense.R
import id.bangsadigital.riosense.VoiceDashboardNavigation
import id.bangsadigital.riosense.audio.VoiceLanguageMode
import id.bangsadigital.riosense.audio.VoiceReplyPolicy
import android.net.Uri
import id.bangsadigital.riosense.data.AppUpdateManager
import id.bangsadigital.riosense.data.LiveMapNavigationEngine
import id.bangsadigital.riosense.data.SimRoutePoint
import id.bangsadigital.riosense.data.SimulatedMapDriveController
import id.bangsadigital.riosense.data.VehicleRepository
import id.bangsadigital.riosense.launcher.InstalledAppsRepository
import id.bangsadigital.riosense.launcher.MediaSessionBridge
import id.bangsadigital.riosense.launcher.RioSenseAppWidgetController
import id.bangsadigital.riosense.launcher.RioSenseDockOverlayGuard
import id.bangsadigital.riosense.launcher.ScreenBlackoutController
import id.bangsadigital.riosense.model.BackgroundTarget
import id.bangsadigital.riosense.model.BuiltInWidgetType
import id.bangsadigital.riosense.model.DockDisplayMode
import id.bangsadigital.riosense.model.DockPosition
import id.bangsadigital.riosense.model.HomeStageBackdropMode
import id.bangsadigital.riosense.model.InstalledAppInfo
import id.bangsadigital.riosense.model.KiaRioPaintColor
import id.bangsadigital.riosense.model.LAUNCHER_PAGE_APPS
import id.bangsadigital.riosense.model.LAUNCHER_PAGE_HOME
import id.bangsadigital.riosense.model.LAUNCHER_PAGE_WIDGETS
import id.bangsadigital.riosense.model.MAX_WIDGET_PAGES
import id.bangsadigital.riosense.model.MaintenanceState
import id.bangsadigital.riosense.model.MaintenanceStatus
import id.bangsadigital.riosense.model.PlacedWidgetItem
import id.bangsadigital.riosense.model.ResolvedAppDrawerItem
import id.bangsadigital.riosense.model.TopBarBrandLogo
import id.bangsadigital.riosense.model.VehicleTelemetry
import id.bangsadigital.riosense.model.VoiceButtonStyle
import id.bangsadigital.riosense.model.WIDGET_GRID_ROWS
import id.bangsadigital.riosense.model.WidgetItemKind
import id.bangsadigital.riosense.model.findFirstFreeSlot
import id.bangsadigital.riosense.model.resolveAppDrawerPages
import id.bangsadigital.riosense.model.resolveWidgetReflowWithNudge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import id.bangsadigital.riosense.ui.components.AppDrawerBackgroundCanvas
import id.bangsadigital.riosense.ui.components.rememberIsDefaultLauncher
import id.bangsadigital.riosense.ui.components.rememberHasMediaAccess
import id.bangsadigital.riosense.ui.components.AppDrawerBackgroundPickerOverlay
import id.bangsadigital.riosense.ui.components.AppDrawerDragController
import id.bangsadigital.riosense.ui.components.AppDrawerDragOverlay
import id.bangsadigital.riosense.ui.components.AppDrawerRippleWave
import id.bangsadigital.riosense.ui.components.AppFolderModalOverlay
import id.bangsadigital.riosense.ui.components.AppQuickActionOverlay
import id.bangsadigital.riosense.ui.components.AppQuickActionState
import id.bangsadigital.riosense.ui.components.AppSpotlightSearchOverlay
import id.bangsadigital.riosense.ui.components.AppTourOverlay
import id.bangsadigital.riosense.ui.components.DynamicIsland
import id.bangsadigital.riosense.ui.components.ObsidianTextAction
import id.bangsadigital.riosense.ui.components.ObsidianToggle
import id.bangsadigital.riosense.ui.components.ObsidianVolumeSlider
import id.bangsadigital.riosense.ui.components.PermissionGuideDialog
import id.bangsadigital.riosense.ui.components.SystemPermissionGuide
import id.bangsadigital.riosense.ui.components.permissionActionColor
import id.bangsadigital.riosense.ui.components.OdometerSetupCard
import id.bangsadigital.riosense.ui.components.AppTourRegistry
import id.bangsadigital.riosense.ui.components.AppTourStep
import id.bangsadigital.riosense.ui.components.AppTourTarget
import id.bangsadigital.riosense.ui.components.ControlsMenuSheet
import id.bangsadigital.riosense.ui.components.ControlsTab
import id.bangsadigital.riosense.ui.components.CustomizableWidgetGridPage
import id.bangsadigital.riosense.ui.components.GridCellRect
import id.bangsadigital.riosense.ui.components.HomeShowroomStageBackdrop
import id.bangsadigital.riosense.ui.components.InAppObsidianDock
import id.bangsadigital.riosense.ui.components.KiaRioInteractiveStage
import id.bangsadigital.riosense.ui.components.LauncherAppDrawerHeader
import id.bangsadigital.riosense.ui.components.LauncherAppDrawerPage
import id.bangsadigital.riosense.ui.components.LauncherWidgetsHeader
import id.bangsadigital.riosense.ui.components.LeftSpeedAndSecurityPanel
import id.bangsadigital.riosense.ui.components.LiquidMagneticPageIndicator
import id.bangsadigital.riosense.ui.components.LiveMapNavigationHudOverlay
import id.bangsadigital.riosense.ui.components.LiveMapSearchOverlay
import id.bangsadigital.riosense.ui.components.LiveRoadMapBackdrop
import id.bangsadigital.riosense.ui.components.LocalAppTourRegistry
import id.bangsadigital.riosense.ui.components.PipMiniDashboard
import id.bangsadigital.riosense.ui.components.RightEngineTelemetryPanel
import id.bangsadigital.riosense.ui.components.RoadMotionBackdrop
import id.bangsadigital.riosense.ui.components.RoadMotionDirection
import id.bangsadigital.riosense.ui.components.SimulatorAndSettingsSheet
import id.bangsadigital.riosense.ui.components.TopBarScreenOffButton
import id.bangsadigital.riosense.ui.components.TripRouteVectorIcon
import id.bangsadigital.riosense.ui.components.WidgetDragController
import id.bangsadigital.riosense.ui.components.WidgetDragOverlay
import id.bangsadigital.riosense.ui.components.WidgetPickerOverlay
import id.bangsadigital.riosense.ui.components.buildAppDrawerPreviewItems
import id.bangsadigital.riosense.ui.components.tourTarget
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import id.bangsadigital.riosense.ui.i18n.LocalAppLanguage
import id.bangsadigital.riosense.ui.i18n.appStrings
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import id.bangsadigital.riosense.voice.VoiceUiState

/**
 * Single feature flag to hide the Simulator badge and drawer once live USB OBD-II testing is complete.
 */
private val SHOW_SIMULATOR_TOOLS: Boolean get() = BuildConfig.DEBUG

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RioSenseDashboardScreen(
    telemetry: VehicleTelemetry,
    repository: VehicleRepository,
    voiceUiState: VoiceUiState,
    voiceNavigation: VoiceDashboardNavigation?,
    appWidgetController: RioSenseAppWidgetController,
    requestedLauncherPage: Pair<Int, Long>? = null,
    hasOverlayPermission: Boolean = false,
    hasLocationPermission: Boolean = false,
    hasPreciseLocationPermission: Boolean = hasLocationPermission,
    hasMicPermission: Boolean = false,
    onRequestOverlayPermission: () -> Unit = {},
    onRequestLocationPermission: () -> Unit = {},
    onRequestPreciseLocationPermission: () -> Unit = onRequestLocationPermission,
    onRequestMicPermission: () -> Unit = {},
    onOpenHomeLauncherSettings: () -> Unit = {},
    onToggleVoiceListening: () -> Unit,
    onDismissVoiceFeedback: () -> Unit,
    onEnterPipMode: () -> Unit,
    isInPip: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = appStrings()
    var showSimulatorDrawer by remember { mutableStateOf(false) }
    var showControlsDrawer by remember { mutableStateOf(false) }
    var showBackgroundPicker by remember { mutableStateOf(false) }
    var backgroundPickerTarget by remember { mutableStateOf(BackgroundTarget.APPS) }
    var showSpotlightSearch by remember { mutableStateOf(false) }
    var showLiveMapSearch by remember { mutableStateOf(false) }
    var isLiveMapExpanded by remember { mutableStateOf(false) }
    var isLiveMapExploring by remember { mutableStateOf(false) }
    var liveMapZoomCommand by remember { mutableStateOf<Pair<Long, Double>?>(null) }
    var liveMapRecenterTrigger by remember { mutableLongStateOf(0L) }
    var topBarMeasuredHeightPx by remember { mutableIntStateOf(0) }
    var prefilledLiveMapSearch by remember { mutableStateOf<VoiceDashboardNavigation.OpenLiveMapSearch?>(null) }
    var showVolumePopover by remember { mutableStateOf(false) }
    var showMediaPermissionGuide by remember { mutableStateOf(false) }
    var volumePopoverTouchMs by remember { mutableLongStateOf(0L) }
    var controlsInitialTab by remember { mutableStateOf<ControlsTab?>(null) }
    var autoEditOdometerTrigger by remember { mutableLongStateOf(0L) }
    var pendingEnableTripAfterLocation by remember { mutableStateOf(false) }
    LaunchedEffect(showVolumePopover, volumePopoverTouchMs) {
        if (!showVolumePopover) return@LaunchedEffect
        delay(4_500L)
        showVolumePopover = false
    }
    LaunchedEffect(hasPreciseLocationPermission) {
        if (hasPreciseLocationPermission && pendingEnableTripAfterLocation) {
            pendingEnableTripAfterLocation = false
            repository.setTripRecordingEnabled(true)
        }
    }
    LaunchedEffect(showControlsDrawer) {
        if (!showControlsDrawer) {
            autoEditOdometerTrigger = 0L
        }
    }
    var isCarDragging by remember { mutableStateOf(false) }
    var homeRoadDirection by remember { mutableStateOf<RoadMotionDirection?>(null) }

    val simMapDrive by SimulatedMapDriveController.state.collectAsState()
    val liveMapNavState by LiveMapNavigationEngine.state.collectAsState()
    val voiceLangMode by VoiceReplyPolicy.languageMode.collectAsState()
    val navVoiceIsId = when (voiceLangMode) {
        VoiceLanguageMode.AUTO -> LocalAppLanguage.current == AppLanguage.ID
        VoiceLanguageMode.ID -> true
        VoiceLanguageMode.EN -> false
    }
    val latestSimSpeed by rememberUpdatedState(telemetry.speedKmh)
    LaunchedEffect(telemetry.simulatorMode) {
        if (!telemetry.simulatorMode) {
            SimulatedMapDriveController.clear()
        }
    }
    LaunchedEffect(telemetry.simulatorMode, simMapDrive.activePresetId, simMapDrive.isPlaying) {
        if (!telemetry.simulatorMode || simMapDrive.activePresetId == null || !simMapDrive.isPlaying) {
            return@LaunchedEffect
        }
        while (telemetry.simulatorMode && SimulatedMapDriveController.state.value.isPlaying) {
            delay(100L)
            SimulatedMapDriveController.advance(dtSec = 0.1f, speedKmh = latestSimSpeed)
            if (SimulatedMapDriveController.state.value.arrivedAtDestination) {
                repository.setSpeedAndRpm(0, 780)
                break
            }
        }
    }

    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var pinFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        installedApps = withContext(Dispatchers.IO) {
            InstalledAppsRepository.loadInstalledApps(context)
        }
    }

    DisposableEffect(context) {
        val pkgFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        val pkgReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                InstalledAppsRepository.clearIconCache()
                scope.launch {
                    installedApps = withContext(Dispatchers.IO) {
                        InstalledAppsRepository.loadInstalledApps(context)
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            pkgReceiver,
            pkgFilter,
            ContextCompat.RECEIVER_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(pkgReceiver) }
        }
    }

    LaunchedEffect(pinFeedback) {
        if (pinFeedback != null) {
            delay(2600L)
            pinFeedback = null
        }
    }

    val errorLogs by repository.errorLogs.collectAsState()
    val activityLogs by repository.activityLogs.collectAsState()
    val isActivityPaused by repository.activityLogPaused.collectAsState()
    val maintenance by repository.maintenance.collectAsState()
    val tripHistory by repository.tripHistory.collectAsState()
    val activeTrip by repository.activeTrip.collectAsState()
    val launcherSettings by repository.launcherSettings.collectAsState()
    val widgetWorkspace by repository.widgetWorkspace.collectAsState()
    val appDrawerPages by repository.appDrawerPages.collectAsState()
    val hasCompletedAppTour by repository.hasCompletedAppTour.collectAsState()
    val isScreenOff by ScreenBlackoutController.isScreenOff.collectAsState()
    val appUpdateState by AppUpdateManager.state.collectAsState()
    val tourRegistry = remember { AppTourRegistry() }
    var activeTourStep by remember { mutableStateOf<AppTourStep?>(null) }
    var initialTourEvaluated by remember { mutableStateOf(false) }
    // Live statuses for the tour setup steps (re-checked when returning from system settings)
    val isDefaultLauncher = rememberIsDefaultLauncher()
    val hasMediaAccess = rememberHasMediaAccess()
    fun isTourSetupDone(step: AppTourStep): Boolean = when (step) {
        AppTourStep.LAUNCHER_SETUP -> isDefaultLauncher
        AppTourStep.OVERLAY_SETUP -> hasOverlayPermission
        AppTourStep.MEDIA_SETUP -> hasMediaAccess
        AppTourStep.ODO_SETUP -> maintenance.odometerSynced
        AppTourStep.LOCATION_SETUP -> hasLocationPermission
        else -> false
    }
    // Numbered steps for this run: info steps + only the setup steps still needed (snapshot at tour start,
    // so "7 / 10" stays stable even when a permission gets granted mid-step)
    var tourPlan by remember { mutableStateOf<List<AppTourStep>>(emptyList()) }
    fun buildTourPlan(current: AppTourStep?): List<AppTourStep> =
        AppTourStep.entries.filter { it != AppTourStep.WELCOME && (!isTourSetupDone(it) || it == current) }
    SideEffect {
        tourRegistry.activeStep = activeTourStep
    }
    fun navigateToTourStep(nextStep: AppTourStep?) {
        if (nextStep == AppTourStep.WELCOME || (nextStep != null && nextStep !in tourPlan)) {
            tourPlan = buildTourPlan(nextStep)
        }
        activeTourStep = nextStep
        tourRegistry.activeStep = nextStep
        repository.saveAppTourResumeStep(nextStep?.name)
        when (nextStep) {
            AppTourStep.SERVICE_ODO -> {
                showSimulatorDrawer = false
                autoEditOdometerTrigger = 0L
                controlsInitialTab = ControlsTab.SERVICE
                showControlsDrawer = true
            }

            AppTourStep.SETTINGS_DOCK -> {
                showSimulatorDrawer = false
                autoEditOdometerTrigger = 0L
                controlsInitialTab = ControlsTab.SETTINGS
                showControlsDrawer = true
            }

            AppTourStep.WELCOME,
            AppTourStep.CONTROLS_MENU,
            AppTourStep.HOME_VOICE,
            AppTourStep.WIDGETS_PAGE,
            AppTourStep.APPS_PAGE,
            AppTourStep.LAUNCHER_SETUP,
            AppTourStep.OVERLAY_SETUP,
            AppTourStep.MEDIA_SETUP,
            AppTourStep.ODO_SETUP,
            AppTourStep.LOCATION_SETUP -> {
                showSimulatorDrawer = false
                showControlsDrawer = false
            }

            null -> {
                showControlsDrawer = false
            }
        }
    }
    LaunchedEffect(hasCompletedAppTour) {
        if (!initialTourEvaluated) {
            initialTourEvaluated = true
            if (!hasCompletedAppTour) {
                delay(450L)
                // Resume where the user left off (e.g. app restarted after choosing the default launcher)
                val resumeStep = repository.getAppTourResumeStep()
                    ?.let { name -> AppTourStep.entries.firstOrNull { it.name == name } }
                navigateToTourStep(resumeStep ?: AppTourStep.WELCOME)
            }
        }
    }
    val dueServiceItems = remember(maintenance) { maintenance.dueOrOverdueItems() }
    var isWidgetEditMode by remember { mutableStateOf(false) }
    var showWidgetPicker by remember { mutableStateOf(false) }
    var pendingTargetWidgetPage by remember { mutableStateOf<Int?>(null) }
    val appDragController = remember { AppDrawerDragController() }
    val isAppDragging = appDragController.isDragging
    val widgetDragController = remember { WidgetDragController() }
    val isWidgetDragging = widgetDragController.isDragging
    var openFolderId by remember { mutableStateOf<String?>(null) }
    var pressedAppDrawerItemId by remember { mutableStateOf<String?>(null) }
    var quickActionApp by remember { mutableStateOf<AppQuickActionState?>(null) }
    var isHoldingQuickAction by remember { mutableStateOf(false) }
    var appDrawerRippleWave by remember { mutableStateOf<AppDrawerRippleWave?>(null) }
    LaunchedEffect(appDrawerRippleWave?.triggerId) {
        if (appDrawerRippleWave != null) {
            delay(1400L)
            appDrawerRippleWave = null
        }
    }
    var quickActionPullOffset by remember { mutableStateOf(Offset.Zero) }
    var quickActionPullProgress by remember { mutableFloatStateOf(0f) }
    fun dismissQuickActionMenu(forDrag: Boolean = false) {
        quickActionApp = null
        isHoldingQuickAction = false
        if (forDrag) {
            quickActionPullProgress = 1f
        } else {
            quickActionPullOffset = Offset.Zero
            quickActionPullProgress = 0f
        }
    }

    LaunchedEffect(isWidgetEditMode) {
        if (!isWidgetEditMode) {
            widgetDragController.selectedItemId = null
        }
    }

    LaunchedEffect(installedApps) {
        if (installedApps.isNotEmpty()) {
            repository.syncPinnedAppsWithInstalled(installedApps)
        }
    }

    // Picture-in-Picture: a dedicated glanceable mini dashboard instead of the full layout
    if (isInPip) {
        PipMiniDashboard(telemetry = telemetry)
        return
    }

    CompositionLocalProvider(LocalAppTourRegistry provides tourRegistry) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianColors.DeepObsidian)
                .onGloballyPositioned { tourRegistry.rootCoords = it }
        ) {
        // Reserve non-overlapping macOS-style workspace margin when Always-Visible Dock is active
        val reserveDockSpace = launcherSettings.dockEnabled &&
            launcherSettings.dockDisplayMode == DockDisplayMode.ALWAYS_VISIBLE
        val dockReservedDp = launcherSettings.dockSize.reservedSpaceDp.dp
        val targetDockTop = if (reserveDockSpace && launcherSettings.dockPosition == DockPosition.TOP) dockReservedDp else 0.dp
        val targetDockBottom = if (reserveDockSpace && launcherSettings.dockPosition == DockPosition.BOTTOM) dockReservedDp else 0.dp
        val targetDockStart = if (reserveDockSpace && launcherSettings.dockPosition == DockPosition.LEFT) dockReservedDp else 0.dp
        val targetDockEnd = if (reserveDockSpace && launcherSettings.dockPosition == DockPosition.RIGHT) dockReservedDp else 0.dp

        val dockAnimSpec = spring<androidx.compose.ui.unit.Dp>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 380f
        )
        val rawDockInsetTop by animateDpAsState(targetDockTop, dockAnimSpec, label = "dockInsetTop")
        val rawDockInsetBottom by animateDpAsState(targetDockBottom, dockAnimSpec, label = "dockInsetBottom")
        val rawDockInsetStart by animateDpAsState(targetDockStart, dockAnimSpec, label = "dockInsetStart")
        val rawDockInsetEnd by animateDpAsState(targetDockEnd, dockAnimSpec, label = "dockInsetEnd")
        val dockInsetTop = rawDockInsetTop.coerceAtLeast(0.dp)
        val dockInsetBottom = rawDockInsetBottom.coerceAtLeast(0.dp)
        val dockInsetStart = rawDockInsetStart.coerceAtLeast(0.dp)
        val dockInsetEnd = rawDockInsetEnd.coerceAtLeast(0.dp)

        val availGridW = (maxWidth - targetDockStart - targetDockEnd - 48.dp).coerceAtLeast(280.dp)
        val availGridH = (maxHeight - targetDockTop - targetDockBottom - 106.dp).coerceAtLeast(160.dp)
        val appGridCols = (availGridW / launcherSettings.appIconSize.cellWidthDp.dp).toInt().coerceAtLeast(3)
        val appGridRows = (availGridH / launcherSettings.appIconSize.cellHeightDp.dp).toInt().coerceAtLeast(2)
        val appsPerPage = (appGridCols * appGridRows).coerceAtLeast(6)

        LaunchedEffect(installedApps, appsPerPage) {
            if (installedApps.isNotEmpty()) {
                repository.syncAppDrawerWithInstalled(installedApps, appsPerPage)
            }
        }
        // First install: smart auto-organize once, so the app list opens already grouped
        val organizeIsId = LocalAppLanguage.current == AppLanguage.ID
        LaunchedEffect(installedApps.isNotEmpty()) {
            if (installedApps.isNotEmpty() && !repository.isAppDrawerAutoOrganized()) {
                delay(300L) // let the drawer sync above settle first
                withContext(Dispatchers.IO) {
                    repository.autoOrganizeAppDrawer(context, installedApps, appsPerPage, organizeIsId)
                }
            }
        }
        var showAutoOrganizeConfirm by remember { mutableStateOf(false) }
        var autoOrganizeUndoToken by remember { mutableLongStateOf(0L) }
        var autoOrganizeNothingToken by remember { mutableLongStateOf(0L) }

        val appChunks = remember(appDrawerPages, installedApps, appsPerPage, s.defaultFolderName) {
            resolveAppDrawerPages(appDrawerPages, installedApps, appsPerPage, s.defaultFolderName)
                .ifEmpty { listOf(emptyList()) }
        }
        val activeOpenFolder = remember(appChunks, openFolderId) {
            appChunks.asSequence()
                .flatten()
                .filterIsInstance<ResolvedAppDrawerItem.Folder>()
                .firstOrNull { it.id == openFolderId }
        }
        LaunchedEffect(activeOpenFolder) {
            if (openFolderId != null && activeOpenFolder == null) {
                openFolderId = null
            }
        }
        val widgetGridCols = if (maxWidth - targetDockStart - targetDockEnd >= 840.dp) 8 else 6
        val widgetGridRows = WIDGET_GRID_ROWS

        LaunchedEffect(widgetGridCols) {
            repository.ensureWidgetWorkspaceInitialized(widgetGridCols)
        }

        val persistedWidgetPageCount = widgetWorkspace.pageCount.coerceIn(1, MAX_WIDGET_PAGES)
        val widgetPageCount = if (widgetDragController.hasDraftPage) {
            (persistedWidgetPageCount + 1).coerceAtMost(MAX_WIDGET_PAGES)
        } else {
            persistedWidgetPageCount
        }
        val homePageIndex = widgetPageCount
        val appsStartPageIndex = widgetPageCount + 1
        val totalPages = widgetPageCount + 1 + appChunks.size

        val pagerState = rememberPagerState(
            initialPage = homePageIndex,
            pageCount = { totalPages }
        )

        LaunchedEffect(
            telemetry.homeStageBackdropMode,
            pagerState.currentPage,
            showLiveMapSearch,
            showControlsDrawer,
            showSimulatorDrawer,
            showSpotlightSearch
        ) {
            if (telemetry.homeStageBackdropMode != HomeStageBackdropMode.LIVE_MAP ||
                pagerState.currentPage != homePageIndex ||
                showLiveMapSearch ||
                showControlsDrawer ||
                showSimulatorDrawer ||
                showSpotlightSearch
            ) {
                isLiveMapExpanded = false
                isLiveMapExploring = false
            }
        }
        LaunchedEffect(isLiveMapExpanded) {
            if (!isLiveMapExpanded) {
                isLiveMapExploring = false
            }
        }

        fun finishTour() {
            navigateToTourStep(null)
            repository.markAppTourCompleted()
            scope.launch { pagerState.animateScrollToPage(homePageIndex) }
        }
        /** Next planned step after [from], skipping setup steps that got done meanwhile; null = tour finished. */
        fun nextTourStep(from: AppTourStep): AppTourStep? =
            AppTourStep.entries.drop(from.ordinal + 1)
                .firstOrNull { it in tourPlan && !(it.ordinal >= AppTourStep.LAUNCHER_SETUP.ordinal && isTourSetupDone(it)) }
        fun previousTourStep(from: AppTourStep): AppTourStep =
            AppTourStep.entries.take(from.ordinal).lastOrNull {
                it == AppTourStep.WELCOME || (it in tourPlan && !(it.ordinal >= AppTourStep.LAUNCHER_SETUP.ordinal && isTourSetupDone(it)))
            } ?: AppTourStep.WELCOME
        fun goToNextTourStep(from: AppTourStep) {
            val next = nextTourStep(from)
            if (next != null) navigateToTourStep(next) else finishTour()
        }

        LaunchedEffect(activeTourStep, homePageIndex, appsStartPageIndex) {
            when (activeTourStep) {
                AppTourStep.WELCOME -> {
                    showWidgetPicker = false
                    openFolderId = null
                    showSpotlightSearch = false
                    showBackgroundPicker = false
                    showSimulatorDrawer = false
                    showControlsDrawer = false
                    pagerState.animateScrollToPage(homePageIndex)
                }

                AppTourStep.CONTROLS_MENU -> {
                    showSimulatorDrawer = false
                    showControlsDrawer = false
                    pagerState.animateScrollToPage(homePageIndex)
                }

                AppTourStep.SERVICE_ODO -> {
                    showSimulatorDrawer = false
                    autoEditOdometerTrigger = 0L
                    controlsInitialTab = ControlsTab.SERVICE
                    showControlsDrawer = true
                }

                AppTourStep.SETTINGS_DOCK -> {
                    showSimulatorDrawer = false
                    autoEditOdometerTrigger = 0L
                    controlsInitialTab = ControlsTab.SETTINGS
                    showControlsDrawer = true
                }

                AppTourStep.HOME_VOICE -> {
                    showControlsDrawer = false
                    pagerState.animateScrollToPage(homePageIndex)
                }

                AppTourStep.WIDGETS_PAGE -> {
                    showControlsDrawer = false
                    isWidgetEditMode = false
                    pagerState.animateScrollToPage((homePageIndex - 1).coerceAtLeast(0))
                }

                AppTourStep.APPS_PAGE -> {
                    showControlsDrawer = false
                    pagerState.animateScrollToPage(appsStartPageIndex)
                }

                AppTourStep.LAUNCHER_SETUP,
                AppTourStep.OVERLAY_SETUP,
                AppTourStep.MEDIA_SETUP,
                AppTourStep.ODO_SETUP,
                AppTourStep.LOCATION_SETUP -> {
                    showSimulatorDrawer = false
                    showControlsDrawer = false
                    pagerState.animateScrollToPage(homePageIndex)
                }

                null -> Unit
            }
        }

        var prevWidgetPageCount by remember { mutableIntStateOf(widgetPageCount) }
        LaunchedEffect(widgetPageCount) {
            val delta = widgetPageCount - prevWidgetPageCount
            prevWidgetPageCount = widgetPageCount
            val requestedWidgetPage = pendingTargetWidgetPage
            pendingTargetWidgetPage = null
            if (requestedWidgetPage != null) {
                if (delta != 0) {
                    val anchored = (pagerState.currentPage + delta).coerceIn(0, totalPages - 1)
                    pagerState.scrollToPage(anchored)
                }
                val targetPagerIndex = (homePageIndex - 1 - requestedWidgetPage)
                    .coerceIn(0, (homePageIndex - 1).coerceAtLeast(0))
                pagerState.animateScrollToPage(
                    page = targetPagerIndex,
                    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                )
            } else if (delta != 0) {
                val shifted = (pagerState.currentPage + delta).coerceIn(0, totalPages - 1)
                pagerState.scrollToPage(shifted)
            }
        }

        LaunchedEffect(totalPages) {
            if (pagerState.currentPage >= totalPages) {
                pagerState.scrollToPage((totalPages - 1).coerceAtLeast(0))
            }
        }

        LaunchedEffect(pagerState.settledPage, homePageIndex, isWidgetDragging) {
            if (isWidgetEditMode && !isWidgetDragging && pagerState.settledPage >= homePageIndex) {
                isWidgetEditMode = false
            }
        }

        LaunchedEffect(pagerState.currentPage) {
            appDrawerRippleWave = null
        }

        LaunchedEffect(requestedLauncherPage, totalPages, homePageIndex, appsStartPageIndex) {
            val rawTarget = requestedLauncherPage?.first ?: return@LaunchedEffect
            val target = when (rawTarget) {
                LAUNCHER_PAGE_WIDGETS -> (homePageIndex - 1).coerceAtLeast(0)
                LAUNCHER_PAGE_HOME -> homePageIndex
                LAUNCHER_PAGE_APPS -> appsStartPageIndex
                else -> rawTarget.coerceIn(0, totalPages - 1)
            }
            isWidgetEditMode = false
            showWidgetPicker = false
            openFolderId = null
            dismissQuickActionMenu()
            appDragController.reset()
            widgetDragController.reset()
            showSpotlightSearch = false
            showBackgroundPicker = false
            showSimulatorDrawer = false
            showControlsDrawer = false
            pagerState.animateScrollToPage(target.coerceIn(0, totalPages - 1))
        }

        LaunchedEffect(voiceNavigation) {
            when (voiceNavigation) {
                is VoiceDashboardNavigation.OpenControls -> {
                    showWidgetPicker = false
                    openFolderId = null
                    dismissQuickActionMenu()
                    showSpotlightSearch = false
                    showSimulatorDrawer = false
                    controlsInitialTab = voiceNavigation.tab
                    showControlsDrawer = true
                }
                is VoiceDashboardNavigation.CloseMenus -> {
                    showWidgetPicker = false
                    isWidgetEditMode = false
                    openFolderId = null
                    dismissQuickActionMenu()
                    showSpotlightSearch = false
                    showLiveMapSearch = false
                    isLiveMapExpanded = false
                    isLiveMapExploring = false
                    prefilledLiveMapSearch = null
                    showBackgroundPicker = false
                    showVolumePopover = false
                    showSimulatorDrawer = false
                    showControlsDrawer = false
                    if (pagerState.currentPage != homePageIndex) {
                        pagerState.animateScrollToPage(homePageIndex)
                    }
                }
                is VoiceDashboardNavigation.OpenLiveMapSearch -> {
                    showWidgetPicker = false
                    isWidgetEditMode = false
                    openFolderId = null
                    dismissQuickActionMenu()
                    showSpotlightSearch = false
                    showBackgroundPicker = false
                    showVolumePopover = false
                    showSimulatorDrawer = false
                    showControlsDrawer = false
                    isLiveMapExpanded = false
                    isLiveMapExploring = false
                    prefilledLiveMapSearch = voiceNavigation
                    showLiveMapSearch = true
                    if (pagerState.currentPage != homePageIndex) {
                        pagerState.animateScrollToPage(homePageIndex)
                    }
                }
                null -> Unit
            }
        }

        BackHandler(
            enabled = activeTourStep != null || showWidgetPicker || isWidgetEditMode || openFolderId != null || quickActionApp != null || showSpotlightSearch || showLiveMapSearch || isLiveMapExpanded || showBackgroundPicker || showSimulatorDrawer || showControlsDrawer || pagerState.currentPage != homePageIndex
        ) {
            when {
                activeTourStep != null -> {
                    val current = activeTourStep!!
                    if (current == AppTourStep.WELCOME) {
                        finishTour()
                    } else {
                        navigateToTourStep(previousTourStep(current))
                    }
                }
                showWidgetPicker -> showWidgetPicker = false
                isWidgetEditMode -> isWidgetEditMode = false
                openFolderId != null -> openFolderId = null
                quickActionApp != null -> {
                    val activeAppCenter = quickActionApp?.iconRectInWorkspace?.center
                    dismissQuickActionMenu()
                    if (activeAppCenter != null) {
                        appDrawerRippleWave = AppDrawerRippleWave(
                            targetAppPageIndex = (pagerState.currentPage - appsStartPageIndex).coerceAtLeast(0),
                            originInWorkspace = activeAppCenter,
                            triggerId = SystemClock.uptimeMillis(),
                            delayMs = 85L
                        )
                    }
                }
                showSpotlightSearch -> showSpotlightSearch = false
                showLiveMapSearch -> {
                    showLiveMapSearch = false
                    prefilledLiveMapSearch = null
                }
                isLiveMapExpanded -> {
                    isLiveMapExpanded = false
                    isLiveMapExploring = false
                }
                showBackgroundPicker -> showBackgroundPicker = false
                showSimulatorDrawer -> showSimulatorDrawer = false
                showControlsDrawer -> showControlsDrawer = false
                pagerState.currentPage != homePageIndex -> {
                    scope.launch { pagerState.animateScrollToPage(homePageIndex) }
                }
            }
        }

        val absolutePage = pagerState.currentPage + pagerState.currentPageOffsetFraction
        val drawerReveal = (absolutePage - homePageIndex).coerceIn(0f, 1f)
        val widgetsReveal = (homePageIndex - absolutePage).coerceIn(0f, 1f)
        val homeReveal = (1f - maxOf(drawerReveal, widgetsReveal)).coerceIn(0f, 1f)
        val screenWidthPx = with(LocalDensity.current) { maxWidth.toPx() }

        // Home hero stage backdrop: Deep Obsidian with Auto-Sync studio spotlight & floor horizon (full-screen behind dock)
        if (homeReveal > 0.001f) {
            HomeShowroomStageBackdrop(
                widgetsPreset = launcherSettings.widgetsBackground,
                appsPreset = launcherSettings.appDrawerBackground,
                contentStartInset = dockInsetStart,
                contentEndInset = dockInsetEnd,
                contentTopInset = dockInsetTop,
                contentBottomInset = dockInsetBottom,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = homeReveal }
            )
        }

        // Left Widgets workspace customizable Canvas background (Widgets 1..M, full-screen behind dock)
        if (widgetsReveal > 0.001f) {
            AppDrawerBackgroundCanvas(
                preset = launcherSettings.widgetsBackground,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = -(1f - widgetsReveal) * screenWidthPx
                        alpha = widgetsReveal
                    }
            )
        }

        val quickMenuBlurDp by animateDpAsState(
            targetValue = if (quickActionApp != null) 20.dp else 0.dp,
            animationSpec = if (isAppDragging) snap() else tween(if (quickActionApp != null) 160 else 120),
            label = "quickMenuBlur"
        )
        val quickBackdropBlurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(radius = quickMenuBlurDp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
        } else {
            Modifier
        }

        // Right App Drawer customizable Canvas background (Apps 1..N, full-screen behind dock)
        if (drawerReveal > 0.001f) {
            AppDrawerBackgroundCanvas(
                preset = launcherSettings.appDrawerBackground,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = (1f - drawerReveal) * screenWidthPx
                        alpha = drawerReveal
                    }
                    .then(quickBackdropBlurModifier)
            )
        }

        // Shifted Workspace Container: keeps all page content clear of Always-Visible Dock while preserving per-page background behind it
        val haptic = LocalHapticFeedback.current
        val density = LocalDensity.current
        val isImeVisible = WindowInsets.ime.getBottom(density) > 0
        val shouldHideDockForInputOrModal = showLiveMapSearch || showSpotlightSearch || isImeVisible
        LaunchedEffect(shouldHideDockForInputOrModal) {
            RioSenseDockOverlayGuard.setSuppressed(shouldHideDockForInputOrModal)
        }
        DisposableEffect(Unit) {
            onDispose { RioSenseDockOverlayGuard.setSuppressed(false) }
        }
        val currentAppsStartPage by rememberUpdatedState(appsStartPageIndex)
        val currentTotalPages by rememberUpdatedState(totalPages)
        val currentAppChunks by rememberUpdatedState(appChunks)
        val currentAppsPerPage by rememberUpdatedState(appsPerPage)
        val currentAppGridCols by rememberUpdatedState(appGridCols)
        val currentAppGridRows by rememberUpdatedState(appGridRows)
        val currentPinnedPackages by rememberUpdatedState(launcherSettings.pinnedPackages)
        val currentDefaultFolderName by rememberUpdatedState(s.defaultFolderName)
        val currentAnyOverlayOpen by rememberUpdatedState(
            isCarDragging || isWidgetDragging || isWidgetEditMode || showWidgetPicker || openFolderId != null || quickActionApp != null ||
                showControlsDrawer || showSimulatorDrawer || showBackgroundPicker || showSpotlightSearch
        )
        val currentHomePageIndex by rememberUpdatedState(homePageIndex)
        val currentPersistedWidgetPages by rememberUpdatedState(persistedWidgetPageCount)
        val currentEffectiveWidgetPages by rememberUpdatedState(widgetPageCount)
        val currentWidgetItems by rememberUpdatedState(widgetWorkspace.items)
        val currentWidgetGridCols by rememberUpdatedState(widgetGridCols)
        val currentWidgetGridRows by rememberUpdatedState(widgetGridRows)
        val currentIsWidgetEditMode by rememberUpdatedState(isWidgetEditMode)
        val currentAnyWidgetOverlayOpen by rememberUpdatedState(
            isCarDragging || isAppDragging || showWidgetPicker || openFolderId != null || quickActionApp != null ||
                showControlsDrawer || showSimulatorDrawer || showBackgroundPicker || showSpotlightSearch
        )
        val currentIsIdLang by rememberUpdatedState(LocalAppLanguage.current == AppLanguage.ID)
        val currentDockInsetTopPx by rememberUpdatedState(with(density) { dockInsetTop.toPx() })
        val currentDockInsetBottomPx by rememberUpdatedState(with(density) { dockInsetBottom.toPx() })
        val currentDockInsetStartPx by rememberUpdatedState(with(density) { dockInsetStart.toPx() })
        val currentDockInsetEndPx by rememberUpdatedState(with(density) { dockInsetEnd.toPx() })
        val currentCanSwipeDockBand by rememberUpdatedState(
            activeTourStep == null && !isCarDragging && !isAppDragging && !isWidgetDragging &&
                !widgetDragController.isResizing && openFolderId == null && quickActionApp == null &&
                !showWidgetPicker && !showControlsDrawer && !showSimulatorDrawer &&
                !showBackgroundPicker && !showSpotlightSearch
        )
        var dockWrapperCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
        var dockPillBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
        val currentDockPillBoundsInRoot by rememberUpdatedState(dockPillBoundsInRoot)
        LaunchedEffect(launcherSettings.dockEnabled, hasOverlayPermission) {
            if (!launcherSettings.dockEnabled || hasOverlayPermission) {
                dockPillBoundsInRoot = null
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { dockWrapperCoords = it }
                .pointerInput(pagerState) {
                    val touchSlop = viewConfiguration.touchSlop
                    val flickThresholdPxPerSec = with(density) { 260.dp.toPx() }
                    val emptyDockHoldMs = minOf(viewConfiguration.longPressTimeoutMillis, 420L)
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (!currentCanSwipeDockBand) return@awaitEachGesture
                        val inDockBand =
                            (currentDockInsetBottomPx > 0f && down.position.y >= size.height - currentDockInsetBottomPx) ||
                            (currentDockInsetTopPx > 0f && down.position.y <= currentDockInsetTopPx) ||
                            (currentDockInsetStartPx > 0f && down.position.x <= currentDockInsetStartPx) ||
                            (currentDockInsetEndPx > 0f && down.position.x >= size.width - currentDockInsetEndPx)
                        if (!inDockBand) return@awaitEachGesture

                        val pointerId = down.id
                        val downPos = down.position
                        val downRoot = dockWrapperCoords?.takeIf { it.isAttached }?.localToRoot(downPos)
                        val onDockPill = downRoot != null && currentDockPillBoundsInRoot?.contains(downRoot) == true
                        val allowEmptyDockBgPicker = !onDockPill && pagerState.currentPage != currentHomePageIndex
                        val waitLimitMs = if (allowEmptyDockBgPicker) emptyDockHoldMs else 280L
                        val downTimeMs = SystemClock.uptimeMillis()
                        var lockedChange: androidx.compose.ui.input.pointer.PointerInputChange? = null
                        var heldForBgPicker = false

                        while (true) {
                            val remaining = waitLimitMs - (SystemClock.uptimeMillis() - downTimeMs)
                            if (remaining <= 0L) {
                                if (allowEmptyDockBgPicker) {
                                    heldForBgPicker = true
                                    break
                                } else {
                                    return@awaitEachGesture
                                }
                            }
                            val event = withTimeoutOrNull(remaining) {
                                awaitPointerEvent(PointerEventPass.Initial)
                            }
                            if (event == null) {
                                if (allowEmptyDockBgPicker) {
                                    heldForBgPicker = true
                                    break
                                } else {
                                    return@awaitEachGesture
                                }
                            }
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: return@awaitEachGesture
                            if (!change.pressed) return@awaitEachGesture
                            val dx = change.position.x - downPos.x
                            val dy = change.position.y - downPos.y
                            if (abs(dy) > touchSlop && abs(dy) >= abs(dx)) {
                                return@awaitEachGesture
                            }
                            if (currentTotalPages > 1 && abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.15f) {
                                lockedChange = change
                                break
                            }
                        }

                        if (heldForBgPicker) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            backgroundPickerTarget = if (pagerState.currentPage < currentHomePageIndex) {
                                BackgroundTarget.WIDGETS
                            } else {
                                BackgroundTarget.APPS
                            }
                            showBackgroundPicker = true
                            return@awaitEachGesture
                        }

                        val firstDragChange = lockedChange ?: return@awaitEachGesture
                        val velocityTracker = VelocityTracker()
                        val startPage = pagerState.currentPage
                        scope.launch { pagerState.scroll(MutatePriority.UserInput) {} }
                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                        velocityTracker.addPosition(firstDragChange.uptimeMillis, firstDragChange.position)
                        firstDragChange.consume()
                        var prevX = firstDragChange.position.x
                        pagerState.dispatchRawDelta(-(prevX - downPos.x))

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val curX = change.position.x
                            pagerState.dispatchRawDelta(-(curX - prevX))
                            prevX = curX
                            if (!change.pressed) break
                        }

                        val velocityX = velocityTracker.calculateVelocity().x
                        val absPage = pagerState.currentPage + pagerState.currentPageOffsetFraction
                        val target = when {
                            velocityX < -flickThresholdPxPerSec ->
                                maxOf(startPage + 1, ceil(absPage).toInt()).coerceIn(0, currentTotalPages - 1)
                            velocityX > flickThresholdPxPerSec ->
                                minOf(startPage - 1, floor(absPage).toInt()).coerceIn(0, currentTotalPages - 1)
                            else ->
                                absPage.roundToInt().coerceIn(0, currentTotalPages - 1)
                        }
                        scope.launch {
                            pagerState.animateScrollToPage(
                                page = target,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = 420f
                                )
                            )
                        }
                    }
                }
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = dockInsetStart,
                    top = dockInsetTop,
                    end = dockInsetEnd,
                    bottom = dockInsetBottom
                )
                .onGloballyPositioned {
                    appDragController.workspaceCoords = it
                    widgetDragController.workspaceCoords = it
                }
                .pointerInput(appGridCols, appGridRows, launcherSettings.appIconSize) {
                    val touchSlop = viewConfiguration.touchSlop
                    val iconHoldMs = minOf(viewConfiguration.longPressTimeoutMillis, 350L)
                    val emptyHoldMs = minOf(viewConfiguration.longPressTimeoutMillis, 420L)
                    val edgeThresholdPx = with(density) { 28.dp.toPx() }
                    val iconPx = with(density) { launcherSettings.appIconSize.iconDp.dp.toPx() }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val startAppsPage = currentAppsStartPage
                        if (pagerState.currentPage < startAppsPage ||
                            currentAnyOverlayOpen ||
                            pagerState.isScrollInProgress
                        ) {
                            return@awaitEachGesture
                        }

                        val gridRect = appDragController.gridRectInWorkspace
                        if (gridRect == null || !gridRect.contains(down.position)) {
                            return@awaitEachGesture
                        }

                        val pointerId = down.id
                        val downPos = down.position
                        var holdLastPos = downPos
                        val originAppPage = (pagerState.currentPage - startAppsPage).coerceAtLeast(0)
                        val originItems = currentAppChunks.getOrElse(originAppPage) { emptyList() }
                        val iconMap = appDragController.pageIconRects[originAppPage]
                        val hitItemIndex = originItems.indexOfFirst { item ->
                            iconMap?.get(item.id)?.contains(downPos) == true
                        }

                        val holdMs = if (hitItemIndex in originItems.indices) iconHoldMs else emptyHoldMs
                        val deadline = SystemClock.uptimeMillis() + holdMs
                        var liftedEarly = false
                        var movedPastSlop = false

                        if (hitItemIndex in originItems.indices) {
                            pressedAppDrawerItemId = originItems[hitItemIndex].id
                        }
                        try {
                            while (true) {
                                val remaining = deadline - SystemClock.uptimeMillis()
                                if (remaining <= 0L) break
                                val event = withTimeoutOrNull(remaining) {
                                    awaitPointerEvent(PointerEventPass.Initial)
                                } ?: break
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                holdLastPos = change.position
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
                        } finally {
                            pressedAppDrawerItemId = null
                        }

                        if (liftedEarly) {
                            if (hitItemIndex in originItems.indices) {
                                when (val tapped = originItems[hitItemIndex]) {
                                    is ResolvedAppDrawerItem.SingleApp -> {
                                        InstalledAppsRepository.launchApp(context, tapped.app.packageName)
                                    }
                                    is ResolvedAppDrawerItem.Folder -> {
                                        openFolderId = tapped.id
                                    }
                                }
                            }
                            return@awaitEachGesture
                        }

                        if (movedPastSlop) {
                            return@awaitEachGesture
                        }

                        // Empty space long-press -> open Background Picker
                        if (hitItemIndex !in originItems.indices) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            backgroundPickerTarget = BackgroundTarget.APPS
                            showBackgroundPicker = true
                            return@awaitEachGesture
                        }

                        // Long-press SingleApp -> show Quick Actions Menu with elastic pull & zero-jump drag handoff
                        val picked = originItems[hitItemIndex]
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val pullAnchor = holdLastPos
                        val iconRect = iconMap?.get(picked.id) ?: Rect(
                            left = pullAnchor.x - iconPx / 2f,
                            top = pullAnchor.y - iconPx / 2f,
                            right = pullAnchor.x + iconPx / 2f,
                            bottom = pullAnchor.y + iconPx / 2f
                        )
                        var dragStartPos = pullAnchor
                        var handoffGrabOffset = iconRect.center - pullAnchor
                        var startedFromQuickMenu = false

                        if (picked is ResolvedAppDrawerItem.SingleApp) {
                            quickActionPullOffset = Offset.Zero
                            quickActionPullProgress = 0f
                            isHoldingQuickAction = true
                            quickActionApp = AppQuickActionState(
                                app = picked.app,
                                iconRectInWorkspace = iconRect,
                                isPinned = currentPinnedPackages.contains(picked.app.packageName),
                                canUninstall = InstalledAppsRepository.canUninstallApp(context, picked.app.packageName)
                            )

                            val dragStartThresholdPx = maxOf(touchSlop, with(density) { 12.dp.toPx() })
                            var transitionToDrag = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    change.consume()
                                    val delta = change.position - pullAnchor
                                    val dist = delta.getDistance()
                                    quickActionPullOffset = delta
                                    quickActionPullProgress = (dist / dragStartThresholdPx).coerceIn(0f, 1f)
                                    if (!change.pressed) {
                                        break
                                    }
                                    if (dist >= dragStartThresholdPx) {
                                        // Icon tracked 1:1 at (iconRect.center + delta), so grab offset from finger (pullAnchor + delta) is (iconRect.center - pullAnchor)
                                        handoffGrabOffset = iconRect.center - pullAnchor
                                        dragStartPos = change.position
                                        transitionToDrag = true
                                        startedFromQuickMenu = true
                                        break
                                    }
                                }
                            } finally {
                                isHoldingQuickAction = false
                            }

                            if (!transitionToDrag) {
                                // Finger lifted without sliding: reset pull elasticity and keep menu open
                                quickActionPullOffset = Offset.Zero
                                quickActionPullProgress = 0f
                                return@awaitEachGesture
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }

                        // Set draggingItem BEFORE clearing quickActionApp so the grid slot never flashes back to alpha 1f
                        appDragController.startDrag(
                            item = picked,
                            originPage = originAppPage,
                            originIdx = hitItemIndex,
                            finger = dragStartPos,
                            initialGrabOffset = handoffGrabOffset,
                            fromQuickMenu = startedFromQuickMenu
                        )
                        if (startedFromQuickMenu) {
                            dismissQuickActionMenu(forDrag = true)
                        }

                        var mergeCandidateId: String? = null
                        var mergeHoverStartMs = 0L
                        var activeEdgeDir = 0
                        var edgeHoverStartMs = 0L
                        var pendingReorderIdx = -1
                        var pendingReorderStartMs = 0L
                        var lastPageSwitchMs = 0L
                        var dropRippleOrigin: Offset? = null

                        try {
                            while (true) {
                                val event = withTimeoutOrNull(45L) {
                                    awaitPointerEvent(PointerEventPass.Initial)
                                }
                                val nowMs = SystemClock.uptimeMillis()

                                if (event != null) {
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    change.consume()
                                    appDragController.fingerInWorkspace = change.position
                                    if (!change.pressed) {
                                        break
                                    }
                                }

                                val finger = appDragController.fingerInWorkspace
                                val iconCenter = finger + handoffGrabOffset
                                val curGridRect = appDragController.gridRectInWorkspace
                                val curCols = currentAppGridCols
                                val curRows = currentAppGridRows
                                val totalAppPagesCount = currentAppChunks.size

                                // 1. Top Pin/Unpin drop zone (SingleApp only) — keep grid stationary
                                val inTopBand = curGridRect != null && finger.y < curGridRect.top
                                val overPinZone = if (picked is ResolvedAppDrawerItem.SingleApp) {
                                    val pinRect = appDragController.pinZoneRectInWorkspace?.inflate(24f)
                                    (pinRect?.contains(finger) == true) ||
                                        (inTopBand && finger.x in (size.width * 0.16f)..(size.width * 0.84f))
                                } else {
                                    false
                                }
                                appDragController.isHoveringPinZone = overPinZone
                                if (overPinZone || inTopBand) {
                                    mergeCandidateId = null
                                    appDragController.mergeTargetSlotId = null
                                    pendingReorderIdx = -1
                                    appDragController.edgeHoverDirection = 0
                                    activeEdgeDir = 0
                                    appDragController.reorderTargetIdx =
                                        if (appDragController.activeAppPageIndex == originAppPage) hitItemIndex else -1
                                    continue
                                }

                                // 2. Continuous Cross-Page Edge Auto-Slide (icon remains held under finger)
                                val activePage = appDragController.activeAppPageIndex
                                val newEdgeDir = when {
                                    totalAppPagesCount > 1 && finger.x < edgeThresholdPx && activePage > 0 -> -1
                                    totalAppPagesCount > 1 && finger.x > size.width - edgeThresholdPx &&
                                        activePage < totalAppPagesCount - 1 -> 1
                                    else -> 0
                                }
                                appDragController.edgeHoverDirection = newEdgeDir
                                if (newEdgeDir != 0) {
                                    if (newEdgeDir != activeEdgeDir) {
                                        activeEdgeDir = newEdgeDir
                                        edgeHoverStartMs = nowMs
                                    } else if (nowMs - edgeHoverStartMs >= 400L && nowMs - lastPageSwitchMs >= 640L) {
                                        val nextPage = (activePage + newEdgeDir).coerceIn(0, totalAppPagesCount - 1)
                                        val nextBaseItems = currentAppChunks.getOrElse(nextPage) { emptyList() }
                                        val entryCol = if (newEdgeDir < 0) curCols - 1 else 0
                                        val entryRow = if (curGridRect != null && curGridRect.height > 1f) {
                                            (((finger.y - curGridRect.top).coerceIn(0f, curGridRect.height - 1f) /
                                                curGridRect.height) * curRows).toInt().coerceIn(0, curRows - 1)
                                        } else {
                                            0
                                        }
                                        val maxIdxOnNext = if (nextPage == originAppPage) {
                                            (nextBaseItems.size - 1).coerceAtLeast(0)
                                        } else {
                                            nextBaseItems.size.coerceAtMost((curCols * curRows - 1).coerceAtLeast(0))
                                        }
                                        val landingIdx = (entryRow * curCols + entryCol).coerceIn(0, maxIdxOnNext)

                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        appDragController.activeAppPageIndex = nextPage
                                        appDragController.reorderTargetIdx = landingIdx
                                        appDragController.mergeTargetSlotId = null
                                        mergeCandidateId = null
                                        pendingReorderIdx = -1
                                        edgeHoverStartMs = nowMs
                                        lastPageSwitchMs = nowMs

                                        val targetPagerIdx = (startAppsPage + nextPage)
                                            .coerceIn(startAppsPage, currentTotalPages - 1)
                                        scope.launch {
                                            pagerState.animateScrollToPage(
                                                page = targetPagerIdx,
                                                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                                            )
                                        }
                                        continue
                                    }
                                } else {
                                    activeEdgeDir = 0
                                }

                                // Pause merge/reorder briefly while new page is sliding in smoothly
                                if (nowMs - lastPageSwitchMs < 320L) {
                                    continue
                                }

                                val curBaseItems = currentAppChunks.getOrElse(activePage) { emptyList() }
                                val activeDisplay = buildAppDrawerPreviewItems(
                                    pageItems = curBaseItems,
                                    appPageIndex = activePage,
                                    maxPerPage = curCols * curRows,
                                    dragController = appDragController
                                )

                                // 3. Merge Hitbox on activePage (works seamlessly across pages)
                                var hoveringCandidate: ResolvedAppDrawerItem? = null
                                if (picked is ResolvedAppDrawerItem.SingleApp && curGridRect != null &&
                                    curGridRect.width > 1f && curGridRect.height > 1f
                                ) {
                                    val gapPx = with(density) { 6.dp.toPx() }
                                    val cellW = ((curGridRect.width - gapPx * (curCols - 1).coerceAtLeast(0)) / curCols)
                                        .coerceAtLeast(1f)
                                    val cellH = ((curGridRect.height - gapPx * (curRows - 1).coerceAtLeast(0)) / curRows)
                                        .coerceAtLeast(1f)
                                    val iconCenterOffsetY = with(density) { 9.dp.toPx() }
                                    val halfW = maxOf(iconPx * 0.60f, cellW * 0.34f)
                                    val halfH = maxOf(iconPx * 0.60f, cellH * 0.34f)

                                    for (idx in activeDisplay.indices) {
                                        val candidate = activeDisplay[idx]
                                        if (candidate.id == picked.id) continue
                                        val col = idx % curCols
                                        val row = idx / curCols
                                        val centerX = curGridRect.left + col * (cellW + gapPx) + cellW / 2f
                                        val centerY = curGridRect.top + row * (cellH + gapPx) + cellH / 2f - iconCenterOffsetY
                                        if (abs(iconCenter.x - centerX) <= halfW && abs(iconCenter.y - centerY) <= halfH) {
                                            hoveringCandidate = candidate
                                            break
                                        }
                                    }
                                }

                                if (hoveringCandidate != null) {
                                    pendingReorderIdx = -1
                                    if (mergeCandidateId != hoveringCandidate.id) {
                                        mergeCandidateId = hoveringCandidate.id
                                        mergeHoverStartMs = nowMs
                                        appDragController.mergeTargetSlotId = null
                                    } else if (nowMs - mergeHoverStartMs >= 90L) {
                                        if (appDragController.mergeTargetSlotId != hoveringCandidate.id) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            appDragController.mergeTargetSlotId = hoveringCandidate.id
                                        }
                                    }
                                } else {
                                    mergeCandidateId = null
                                    appDragController.mergeTargetSlotId = null

                                    // 4. Far-Side Reorder on activePage with brief dwell
                                    if (curGridRect != null && curGridRect.width > 1f && curGridRect.height > 1f &&
                                        activeDisplay.isNotEmpty()
                                    ) {
                                        val relX = (iconCenter.x - curGridRect.left).coerceIn(0f, curGridRect.width - 1f)
                                        val relY = (iconCenter.y - curGridRect.top).coerceIn(0f, curGridRect.height - 1f)
                                        val hoverCol = ((relX / curGridRect.width) * curCols).toInt().coerceIn(0, curCols - 1)
                                        val hoverRow = ((relY / curGridRect.height) * curRows).toInt().coerceIn(0, curRows - 1)
                                        val maxSlotIdx = (activeDisplay.size - 1).coerceAtLeast(0)
                                        val rawIdx = (hoverRow * curCols + hoverCol).coerceIn(0, maxSlotIdx)
                                        val currentReorderIdx = appDragController.reorderTargetIdx

                                        if (rawIdx != currentReorderIdx) {
                                            val shouldReorder = if (picked is ResolvedAppDrawerItem.Folder || currentReorderIdx < 0) {
                                                true
                                            } else {
                                                val cellW = curGridRect.width / curCols
                                                val cellH = curGridRect.height / curRows
                                                val cellCenterX = curGridRect.left + (hoverCol + 0.5f) * cellW
                                                val cellCenterY = curGridRect.top + (hoverRow + 0.5f) * cellH
                                                val curRow = currentReorderIdx / curCols

                                                if (rawIdx > currentReorderIdx) {
                                                    if (hoverRow == curRow) {
                                                        rawIdx > currentReorderIdx + 1 || iconCenter.x > cellCenterX + iconPx * 0.36f
                                                    } else {
                                                        hoverRow > curRow + 1 ||
                                                            iconCenter.y > cellCenterY + iconPx * 0.36f ||
                                                            abs(iconCenter.x - cellCenterX) > iconPx * 0.58f
                                                    }
                                                } else {
                                                    if (hoverRow == curRow) {
                                                        rawIdx < currentReorderIdx - 1 || iconCenter.x < cellCenterX - iconPx * 0.36f
                                                    } else {
                                                        hoverRow < curRow - 1 ||
                                                            iconCenter.y < cellCenterY - iconPx * 0.36f ||
                                                            abs(iconCenter.x - cellCenterX) > iconPx * 0.58f
                                                    }
                                                }
                                            }

                                            if (shouldReorder) {
                                                if (pendingReorderIdx != rawIdx) {
                                                    pendingReorderIdx = rawIdx
                                                    pendingReorderStartMs = nowMs
                                                } else if (nowMs - pendingReorderStartMs >= 120L) {
                                                    appDragController.reorderTargetIdx = rawIdx
                                                    pendingReorderIdx = -1
                                                }
                                            } else {
                                                pendingReorderIdx = -1
                                            }
                                        } else {
                                            pendingReorderIdx = -1
                                        }
                                    }
                                }
                            }

                            val finalPinHover = appDragController.isHoveringPinZone
                            val finalMergeTarget = appDragController.mergeTargetSlotId
                            val finalPage = appDragController.activeAppPageIndex
                            val finalLocalIdx = appDragController.reorderTargetIdx
                            when {
                                finalPinHover && picked is ResolvedAppDrawerItem.SingleApp -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val pinnedNow = repository.togglePinnedDockApp(picked.app.packageName)
                                    pinFeedback = if (pinnedNow) {
                                        s.pinnedToDockFeedback(picked.app.label)
                                    } else {
                                        s.unpinnedFromDockFeedback(picked.app.label)
                                    }
                                }
                                finalMergeTarget != null && picked is ResolvedAppDrawerItem.SingleApp -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    repository.mergeAppIntoSlot(
                                        picked.app.packageName,
                                        finalMergeTarget,
                                        currentDefaultFolderName
                                    )
                                }
                                (finalPage != originAppPage || finalLocalIdx != hitItemIndex) && finalLocalIdx >= 0 -> {
                                    val landedAppPage = repository.moveAppDrawerSlotToPage(
                                        slotId = picked.id,
                                        targetPageIndex = finalPage,
                                        targetLocalIndex = finalLocalIdx,
                                        maxPerPage = currentAppsPerPage
                                    )
                                    if (landedAppPage != finalPage) {
                                        val targetPagerIdx = (startAppsPage + landedAppPage)
                                            .coerceAtLeast(startAppsPage)
                                        scope.launch { pagerState.scrollToPage(targetPagerIdx) }
                                    }
                                }
                            }
                            if (!finalPinHover) {
                                dropRippleOrigin = appDragController.fingerInWorkspace + handoffGrabOffset
                            }
                        } finally {
                            appDragController.reset()
                            dropRippleOrigin?.let { origin ->
                                appDrawerRippleWave = AppDrawerRippleWave(
                                    targetAppPageIndex = (pagerState.currentPage - appsStartPageIndex).coerceAtLeast(0),
                                    originInWorkspace = origin,
                                    triggerId = SystemClock.uptimeMillis(),
                                    delayMs = 0L
                                )
                            }
                        }
                    }
                }
                .pointerInput(widgetGridCols, widgetGridRows) {
                    val touchSlop = viewConfiguration.touchSlop
                    val widgetHoldMs = minOf(viewConfiguration.longPressTimeoutMillis, 380L)
                    val emptyHoldMs = minOf(viewConfiguration.longPressTimeoutMillis, 440L)
                    val edgeThresholdPx = with(density) { 28.dp.toPx() }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val homeIdx = currentHomePageIndex
                        if (pagerState.currentPage >= homeIdx ||
                            currentAnyWidgetOverlayOpen ||
                            pagerState.isScrollInProgress
                        ) {
                            return@awaitEachGesture
                        }

                        val canvasRect = widgetDragController.canvasRectInWorkspace
                        val inCanvas = canvasRect != null && canvasRect.contains(down.position)
                        val isEdit = currentIsWidgetEditMode
                        if (!inCanvas && !isEdit) {
                            return@awaitEachGesture
                        }

                        val originWidgetPage = (homeIdx - 1 - pagerState.currentPage).coerceAtLeast(0)
                        val pointerId = down.id
                        val downPos = down.position
                        if (isEdit && inCanvas) {
                            val controlRects = widgetDragController.pageControlRects[originWidgetPage]
                            if (controlRects?.values?.any { it.contains(downPos) } == true) {
                                return@awaitEachGesture
                            }
                        }

                        val originItems = if (inCanvas) {
                            currentWidgetItems.filter { it.pageIndex == originWidgetPage }
                        } else {
                            emptyList()
                        }
                        val widgetRects = if (inCanvas) widgetDragController.pageWidgetRects[originWidgetPage] else null
                        val hitWidget = if (inCanvas) {
                            originItems.firstOrNull { item ->
                                widgetRects?.get(item.id)?.contains(downPos) == true
                            }
                        } else {
                            null
                        }

                        var startDragFinger = downPos
                        if (isEdit) {
                            if (!inCanvas || hitWidget == null) {
                                var tappedEmpty = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Final)
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!change.pressed) {
                                        tappedEmpty = !change.isConsumed &&
                                            (change.position - downPos).getDistance() <= touchSlop
                                        break
                                    }
                                    if ((change.position - downPos).getDistance() > touchSlop) break
                                }
                                if (tappedEmpty) {
                                    widgetDragController.selectedItemId = null
                                    isWidgetEditMode = false
                                }
                                return@awaitEachGesture
                            } else {
                                val editHoldMs = minOf(viewConfiguration.longPressTimeoutMillis, 160L)
                                val deadline = SystemClock.uptimeMillis() + editHoldMs
                                var liftedTap = false
                                var movedPastSlop = false
                                while (true) {
                                    val remaining = deadline - SystemClock.uptimeMillis()
                                    if (remaining <= 0L) break
                                    val event = withTimeoutOrNull(remaining) {
                                        awaitPointerEvent(PointerEventPass.Initial)
                                    } ?: break
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    startDragFinger = change.position
                                    if (!change.pressed) {
                                        liftedTap = true
                                        change.consume()
                                        break
                                    }
                                    if ((change.position - downPos).getDistance() > touchSlop) {
                                        movedPastSlop = true
                                        break
                                    }
                                }
                                if (liftedTap) {
                                    widgetDragController.selectedItemId = hitWidget.id
                                    return@awaitEachGesture
                                }
                                if (movedPastSlop) {
                                    return@awaitEachGesture
                                }
                                widgetDragController.selectedItemId = hitWidget.id
                            }
                        } else {
                            val holdMs = if (hitWidget != null) widgetHoldMs else emptyHoldMs
                            val deadline = SystemClock.uptimeMillis() + holdMs
                            var liftedEarly = false
                            var movedPastSlop = false

                            while (true) {
                                val remaining = deadline - SystemClock.uptimeMillis()
                                if (remaining <= 0L) break
                                val event = withTimeoutOrNull(remaining) {
                                    awaitPointerEvent(PointerEventPass.Initial)
                                } ?: break
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!change.pressed) {
                                    liftedEarly = true
                                    break
                                }
                                if ((change.position - downPos).getDistance() > touchSlop) {
                                    movedPastSlop = true
                                    break
                                }
                            }

                            if (liftedEarly || movedPastSlop) {
                                return@awaitEachGesture
                            }

                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (hitWidget == null) {
                                backgroundPickerTarget = BackgroundTarget.WIDGETS
                                showBackgroundPicker = true
                                return@awaitEachGesture
                            }
                            isWidgetEditMode = true
                            widgetDragController.selectedItemId = hitWidget.id
                        }

                        // Continuous cross-page drag starts with lifted widget under the finger
                        val picked = hitWidget
                        val activeCanvasRect = canvasRect ?: return@awaitEachGesture
                        val stepX = widgetDragController.stepX.coerceAtLeast(24f)
                        val stepY = widgetDragController.stepY.coerceAtLeast(24f)
                        val cellW = widgetDragController.cellW.coerceAtLeast(24f)
                        val cellH = widgetDragController.cellH.coerceAtLeast(24f)
                        val gapPx = widgetDragController.gapPx

                        val cardWidthPx = picked.colSpan * cellW + (picked.colSpan - 1) * gapPx
                        val cardHeightPx = picked.rowSpan * cellH + (picked.rowSpan - 1) * gapPx
                        val cardLeftInWs = activeCanvasRect.left + picked.col * stepX
                        val cardTopInWs = activeCanvasRect.top + picked.row * stepY
                        val grabOffset = Offset(
                            x = (startDragFinger.x - cardLeftInWs).coerceIn(0f, cardWidthPx),
                            y = (startDragFinger.y - cardTopInWs).coerceIn(0f, cardHeightPx)
                        )

                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        widgetDragController.startDrag(
                            item = picked,
                            originPage = originWidgetPage,
                            finger = startDragFinger,
                            grabOffset = grabOffset,
                            widthPx = cardWidthPx,
                            heightPx = cardHeightPx,
                            initialPreviewItems = originItems
                        )

                        var activeEdgeDir = 0
                        var edgeHoverStartMs = 0L
                        var lastPageSwitchMs = 0L
                        var refOriginFinger = startDragFinger

                        fun computePageReflow(
                            targetPage: Int,
                            curCols: Int,
                            curRows: Int,
                            fingerPos: Offset,
                            curCanvasRect: androidx.compose.ui.geometry.Rect
                        ): Pair<GridCellRect, List<PlacedWidgetItem>>? {
                            val safeW = picked.colSpan.coerceIn(1, curCols)
                            val safeH = picked.rowSpan.coerceIn(1, curRows)
                            val cardLeftInCanvas = (fingerPos.x - grabOffset.x) - curCanvasRect.left
                            val cardTopInCanvas = (fingerPos.y - grabOffset.y) - curCanvasRect.top
                            val rawColFloat = cardLeftInCanvas / stepX
                            val rawRowFloat = cardTopInCanvas / stepY
                            val deltaX = fingerPos.x - refOriginFinger.x
                            val deltaY = fingerPos.y - refOriginFinger.y

                            val desiredCol = (if (deltaX >= 0f) {
                                floor(rawColFloat + 0.62f).toInt()
                            } else {
                                ceil(rawColFloat - 0.62f).toInt()
                            }).coerceIn(0, (curCols - safeW).coerceAtLeast(0))
                            val desiredRow = (if (deltaY >= 0f) {
                                floor(rawRowFloat + 0.62f).toInt()
                            } else {
                                ceil(rawRowFloat - 0.62f).toInt()
                            }).coerceIn(0, (curRows - safeH).coerceAtLeast(0))

                            val pageBase = if (targetPage == originWidgetPage) {
                                originItems
                            } else {
                                val others = currentWidgetItems.filter {
                                    it.pageIndex == targetPage && it.id != picked.id
                                }
                                others + picked.copy(
                                    pageIndex = targetPage,
                                    col = desiredCol,
                                    row = desiredRow,
                                    colSpan = safeW,
                                    rowSpan = safeH
                                )
                            }

                            val resolved = resolveWidgetReflowWithNudge(
                                pageItems = pageBase,
                                movingId = picked.id,
                                desiredCol = desiredCol,
                                desiredRow = desiredRow,
                                targetColSpan = safeW,
                                targetRowSpan = safeH,
                                dragDirX = deltaX,
                                dragDirY = deltaY,
                                gridCols = curCols,
                                gridRows = curRows
                            ) ?: return null

                            val (snappedPos, updatedLayout) = resolved
                            return GridCellRect(
                                col = snappedPos.col,
                                row = snappedPos.row,
                                colSpan = safeW,
                                rowSpan = safeH
                            ) to updatedLayout
                        }

                        try {
                            while (true) {
                                val event = withTimeoutOrNull(45L) {
                                    awaitPointerEvent(PointerEventPass.Initial)
                                }
                                val nowMs = SystemClock.uptimeMillis()

                                if (event != null) {
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    change.consume()
                                    widgetDragController.fingerInWorkspace = change.position
                                    if (!change.pressed) {
                                        break
                                    }
                                }

                                val finger = widgetDragController.fingerInWorkspace
                                val curCanvasRect = widgetDragController.canvasRectInWorkspace ?: activeCanvasRect
                                val curCols = currentWidgetGridCols
                                val curRows = currentWidgetGridRows
                                val activePage = widgetDragController.activeWidgetPageIndex
                                val curEffectivePages = currentEffectiveWidgetPages
                                val curPersistedPages = currentPersistedWidgetPages

                                val cardLeftWs = finger.x - grabOffset.x
                                val cardRightWs = cardLeftWs + cardWidthPx
                                val canGoLeft = (activePage + 1 < curEffectivePages) || (
                                    !widgetDragController.hasDraftPage &&
                                        curPersistedPages < MAX_WIDGET_PAGES &&
                                        activePage == curPersistedPages - 1 &&
                                        (activePage != originWidgetPage || originItems.size > 1)
                                    )
                                val canGoRight = activePage > 0

                                // 1. Continuous Cross-Page Edge Auto-Slide (widget stays lifted under finger)
                                val newEdgeDir = when {
                                    canGoLeft && (finger.x < edgeThresholdPx ||
                                        cardLeftWs < -edgeThresholdPx * 0.5f) -> -1
                                    canGoRight && (finger.x > size.width - edgeThresholdPx ||
                                        cardRightWs > size.width + edgeThresholdPx * 0.5f) -> 1
                                    else -> 0
                                }

                                if (newEdgeDir != 0) {
                                    if (newEdgeDir != activeEdgeDir) {
                                        activeEdgeDir = newEdgeDir
                                        edgeHoverStartMs = nowMs
                                    } else if (nowMs - edgeHoverStartMs >= 400L && nowMs - lastPageSwitchMs >= 640L) {
                                        val nextWidgetPage = if (newEdgeDir < 0) activePage + 1 else activePage - 1
                                        val creatingDraft = newEdgeDir < 0 &&
                                            nextWidgetPage >= curEffectivePages &&
                                            !widgetDragController.hasDraftPage &&
                                            curEffectivePages < MAX_WIDGET_PAGES

                                        if (creatingDraft || nextWidgetPage in 0 until curEffectivePages) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            widgetDragController.activeWidgetPageIndex = nextWidgetPage
                                            widgetDragController.activePagePreviewItems = null
                                            widgetDragController.previewRect = null
                                            refOriginFinger = finger
                                            edgeHoverStartMs = nowMs
                                            lastPageSwitchMs = nowMs

                                            if (creatingDraft) {
                                                pendingTargetWidgetPage = nextWidgetPage
                                                widgetDragController.hasDraftPage = true
                                            } else {
                                                val targetPagerIdx = (currentHomePageIndex - 1 - nextWidgetPage)
                                                    .coerceIn(0, (currentHomePageIndex - 1).coerceAtLeast(0))
                                                scope.launch {
                                                    pagerState.animateScrollToPage(
                                                        page = targetPagerIdx,
                                                        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                                                    )
                                                }
                                            }
                                            continue
                                        }
                                    }
                                } else {
                                    activeEdgeDir = 0
                                }

                                // Pause live reflow briefly while incoming widget page slides in smoothly
                                if (nowMs - lastPageSwitchMs < 320L) {
                                    continue
                                }

                                // 2. Live Neighbor Reflow Preview on active widget page
                                val preview = computePageReflow(activePage, curCols, curRows, finger, curCanvasRect)
                                if (preview != null) {
                                    widgetDragController.previewRect = preview.first
                                    widgetDragController.activePagePreviewItems = preview.second
                                } else {
                                    widgetDragController.previewRect = null
                                    widgetDragController.activePagePreviewItems = null
                                }
                            }

                            val finalPage = widgetDragController.activeWidgetPageIndex
                            val finalFinger = widgetDragController.fingerInWorkspace
                            val finalCanvasRect = widgetDragController.canvasRectInWorkspace ?: activeCanvasRect
                            var finalRect = widgetDragController.previewRect
                            var finalLayout = widgetDragController.activePagePreviewItems

                            if (finalLayout == null || finalRect == null) {
                                val fallback = computePageReflow(
                                    finalPage,
                                    currentWidgetGridCols,
                                    currentWidgetGridRows,
                                    finalFinger,
                                    finalCanvasRect
                                )
                                if (fallback != null) {
                                    finalRect = fallback.first
                                    finalLayout = fallback.second
                                }
                            }

                            if (finalLayout != null && finalRect != null) {
                                val changedPage = finalPage != originWidgetPage
                                val changedLayout = changedPage || finalLayout != originItems
                                if (changedLayout) {
                                    val landedPage = repository.commitWidgetDragLayout(
                                        widgetId = picked.id,
                                        targetPageIndex = finalPage,
                                        targetPageItems = finalLayout
                                    )
                                    if (landedPage != finalPage) {
                                        pendingTargetWidgetPage = landedPage
                                    }
                                }
                            } else {
                                pinFeedback = if (currentIsIdLang) {
                                    "Halaman widget tujuan penuh"
                                } else {
                                    "Target widget page is full"
                                }
                                if (finalPage != originWidgetPage) {
                                    val returnPagerIdx = (currentHomePageIndex - 1 - originWidgetPage)
                                        .coerceIn(0, (currentHomePageIndex - 1).coerceAtLeast(0))
                                    scope.launch {
                                        pagerState.animateScrollToPage(
                                            page = returnPagerIdx,
                                            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                                        )
                                    }
                                }
                            }
                        } finally {
                            widgetDragController.reset()
                        }
                    }
                }
        ) {
            // Single consolidated blur layer for the entire workspace content behind Quick Actions Menu
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(quickBackdropBlurModifier)
            ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = activeTourStep == null && !isCarDragging && !isAppDragging && !isWidgetDragging && !widgetDragController.isResizing && openFolderId == null && quickActionApp == null && !showWidgetPicker && !showControlsDrawer && !showSimulatorDrawer && !showBackgroundPicker && !showSpotlightSearch && !showLiveMapSearch && !isLiveMapExpanded,
                modifier = Modifier.fillMaxSize()
            ) { page ->
            when {
                page < homePageIndex -> {
                    val widgetPageIdx = (homePageIndex - 1 - page).coerceIn(0, widgetPageCount - 1)
                    val pageItems = remember(widgetWorkspace.items, widgetPageIdx) {
                        widgetWorkspace.items.filter { it.pageIndex == widgetPageIdx }
                    }
                    CustomizableWidgetGridPage(
                        pageIndex = widgetPageIdx,
                        items = pageItems,
                        gridCols = widgetGridCols,
                        gridRows = widgetGridRows,
                        telemetry = telemetry,
                        maintenance = maintenance,
                        isPageVisible = pagerState.currentPage == page,
                        isEditMode = isWidgetEditMode,
                        hasLocationPermission = hasLocationPermission,
                        onRequestLocationPermission = onRequestLocationPermission,
                        appWidgetController = appWidgetController,
                        dragController = widgetDragController,
                        onOpenWidgetPicker = { showWidgetPicker = true },
                        onCommitPageLayout = { updatedItems ->
                            repository.replaceWidgetPageItems(widgetPageIdx, updatedItems)
                        },
                        onRemoveItem = { id ->
                            val hadMultiplePages = widgetPageCount > 1
                            val remainingOnThisPage = pageItems.count { it.id != id }
                            val removed = repository.removeWidgetItem(id)
                            if (removed != null && removed.appWidgetId > 0) {
                                appWidgetController.deleteWidgetId(removed.appWidgetId)
                            }
                            if (hadMultiplePages && remainingOnThisPage == 0) {
                                pendingTargetWidgetPage = widgetPageIdx.coerceAtMost((widgetPageCount - 2).coerceAtLeast(0))
                            }
                        },
                        onOpenControlsTab = { tab ->
                            showSimulatorDrawer = false
                            controlsInitialTab = tab
                            showControlsDrawer = true
                        },
                        onSyncOdometer = {
                            showSimulatorDrawer = false
                            controlsInitialTab = ControlsTab.SERVICE
                            autoEditOdometerTrigger = System.currentTimeMillis()
                            showControlsDrawer = true
                        }
                    )
                }

                page == homePageIndex -> {
                    val liveMapExpandProgress by animateFloatAsState(
                        targetValue = if (isLiveMapExpanded && telemetry.homeStageBackdropMode == HomeStageBackdropMode.LIVE_MAP) 1f else 0f,
                        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                        label = "liveMapExpandProgress"
                    )
                    val hudSweepAlpha = (1f - liveMapExpandProgress * 1.45f).coerceIn(0f, 1f)
                    val showHomeChrome = telemetry.homeStageBackdropMode != HomeStageBackdropMode.LIVE_MAP || hudSweepAlpha > 0.01f

                    Box(modifier = Modifier.fillMaxSize()) {
                        if (telemetry.homeStageBackdropMode == HomeStageBackdropMode.LIVE_MAP) {
                            LiveRoadMapBackdrop(
                                latitude = telemetry.liveLatitude,
                                longitude = telemetry.liveLongitude,
                                bearingDeg = telemetry.liveBearingDeg,
                                hasBearing = telemetry.hasLiveBearing,
                                speedKmh = telemetry.displaySpeedKmh,
                                isSimulatorMode = telemetry.simulatorMode,
                                isPageVisible = pagerState.currentPage == homePageIndex && !showLiveMapSearch,
                                isIdLang = LocalAppLanguage.current == AppLanguage.ID,
                                enabledPoiCategories = telemetry.liveMapPoiCategories,
                                isExpanded = isLiveMapExpanded,
                                expandProgress = liveMapExpandProgress,
                                isUserExploring = isLiveMapExploring,
                                onUserExploringChange = { isLiveMapExploring = it },
                                zoomCommand = liveMapZoomCommand,
                                recenterTrigger = liveMapRecenterTrigger,
                                onRequestCollapse = {
                                    isLiveMapExpanded = false
                                    isLiveMapExploring = false
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            if (!isLiveMapExpanded) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(Unit) {
                                            detectTapGestures(
                                                onDoubleTap = { isLiveMapExpanded = true }
                                            )
                                        }
                                )
                            }
                        } else {
                            RoadMotionBackdrop(
                                direction = homeRoadDirection,
                                speedKmh = telemetry.displaySpeedKmh,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 18.dp, vertical = 12.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                // 1. BORDERLESS OEM TOP BAR (sweeps upward when Live Map is expanded)
                                val isTripRecordingActive = telemetry.tripRecordingEnabled && hasPreciseLocationPermission
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (topBarMeasuredHeightPx > 0) {
                                                Modifier.height(with(density) { topBarMeasuredHeightPx.toDp() })
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    if (showHomeChrome) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onSizeChanged { if (it.height > 0) topBarMeasuredHeightPx = it.height }
                                                .graphicsLayer {
                                                    alpha = hudSweepAlpha
                                                    translationY = -liveMapExpandProgress * 56.dp.toPx()
                                                }
                                        ) {
                                            TopObsidianBar(
                                                telemetry = telemetry,
                                                isTripRecordingActive = isTripRecordingActive,
                                                showSimulatorEntry = SHOW_SIMULATOR_TOOLS,
                                                hasServiceReminder = dueServiceItems.isNotEmpty() || AppUpdateManager.hasUpdate(appUpdateState),
                                                isVoiceListening = voiceUiState.isListening,
                                                activeTripKm = if (isTripRecordingActive) activeTrip?.distanceKm else null,
                                                onSelectPaint = { repository.setPaintColor(it) },
                                                onToggleVoiceListening = onToggleVoiceListening,
                                                onToggleTripRecording = {
                                                    if (!hasPreciseLocationPermission) {
                                                        pendingEnableTripAfterLocation = true
                                                        onRequestPreciseLocationPermission()
                                                    } else {
                                                        repository.setTripRecordingEnabled(!telemetry.tripRecordingEnabled)
                                                    }
                                                },
                                                onToggleMute = {
                                                    showSimulatorDrawer = false
                                                    showControlsDrawer = false
                                                    val opening = !showVolumePopover
                                                    showVolumePopover = opening
                                                    if (opening) {
                                                        volumePopoverTouchMs = SystemClock.elapsedRealtime()
                                                    }
                                                },
                                                onOpenSimulator = {
                                                    showVolumePopover = false
                                                    showControlsDrawer = false
                                                    showSimulatorDrawer = !showSimulatorDrawer
                                                },
                                                onOpenControls = {
                                                    showVolumePopover = false
                                                    showSimulatorDrawer = false
                                                    controlsInitialTab = null
                                                    showControlsDrawer = !showControlsDrawer
                                                },
                                                onScreenOff = { ScreenBlackoutController.turnOff() },
                                                onMinimize = { repository.setMinimized(true) }
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // 2. SEAMLESS 3-COLUMN STAGE (Zero borders on Speed, Car Stage, and Engine Telemetry)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(modifier = Modifier.weight(0.25f).fillMaxHeight()) {
                                        if (showHomeChrome) {
                                            LeftSpeedAndSecurityPanel(
                                                telemetry = telemetry,
                                                onToggleLock = { repository.toggleCentralLock() },
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer {
                                                        alpha = hudSweepAlpha
                                                        translationX = -liveMapExpandProgress * 120.dp.toPx()
                                                        val s = 1f - 0.05f * liveMapExpandProgress
                                                        scaleX = s
                                                        scaleY = s
                                                    }
                                            )
                                        }
                                    }

                                    KiaRioInteractiveStage(
                                        telemetry = telemetry,
                                        onToggleDoor = { doorCode ->
                                            if (telemetry.simulatorMode) repository.toggleDoor(doorCode)
                                        },
                                        onDragStateChanged = { isCarDragging = it },
                                        onRoadMotionDirectionChange = { homeRoadDirection = it },
                                        hideLiveMapCar = isLiveMapExpanded && isLiveMapExploring,
                                        liveMapHudAlpha = hudSweepAlpha,
                                        modifier = Modifier
                                            .weight(0.50f)
                                            .fillMaxHeight()
                                    )

                                    Box(modifier = Modifier.weight(0.25f).fillMaxHeight()) {
                                        if (showHomeChrome) {
                                            RightEngineTelemetryPanel(
                                                telemetry = telemetry,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer {
                                                        alpha = hudSweepAlpha
                                                        translationX = liveMapExpandProgress * 120.dp.toPx()
                                                        val s = 1f - 0.05f * liveMapExpandProgress
                                                        scaleX = s
                                                        scaleY = s
                                                    }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (telemetry.homeStageBackdropMode == HomeStageBackdropMode.LIVE_MAP) {
                            LiveMapNavigationHudOverlay(
                                navState = liveMapNavState,
                                isIdLang = LocalAppLanguage.current == AppLanguage.ID,
                                navIsIdLang = navVoiceIsId,
                                isSimulatorMode = telemetry.simulatorMode,
                                isSimPlaying = simMapDrive.isPlaying,
                                hasLocationPermission = hasLocationPermission,
                                onRequestLocationPermission = onRequestPreciseLocationPermission,
                                speedKmh = telemetry.displaySpeedKmh,
                                isExpanded = isLiveMapExpanded,
                                isUserExploring = isLiveMapExploring,
                                onToggleExpandMap = {
                                    val next = !isLiveMapExpanded
                                    isLiveMapExpanded = next
                                    if (!next) isLiveMapExploring = false
                                },
                                onZoomIn = { liveMapZoomCommand = SystemClock.uptimeMillis() to 1.0 },
                                onZoomOut = { liveMapZoomCommand = SystemClock.uptimeMillis() to -1.0 },
                                onRecenter = {
                                    isLiveMapExploring = false
                                    liveMapRecenterTrigger = SystemClock.uptimeMillis()
                                },
                                onOpenSearch = {
                                    prefilledLiveMapSearch = null
                                    showLiveMapSearch = true
                                },
                                onStopNavigation = { LiveMapNavigationEngine.stopNavigation() },
                                onToggleSimDrive = {
                                    if (simMapDrive.activePresetId == SimulatedMapDriveController.CUSTOM_ROUTE_ID) {
                                        val nextPlaying = !simMapDrive.isPlaying
                                        SimulatedMapDriveController.setPlaying(nextPlaying)
                                        if (nextPlaying && telemetry.speedKmh <= 0) {
                                            repository.setSpeedAndRpm(45, 1950)
                                        }
                                    } else if (liveMapNavState.routePoints.size >= 2) {
                                        SimulatedMapDriveController.startCustomRoute(
                                            title = liveMapNavState.destinationName,
                                            points = liveMapNavState.routePoints.map { SimRoutePoint(it.lat, it.lng) },
                                            defaultSpeedKmh = 45,
                                            autoPlay = true
                                        )
                                        if (telemetry.speedKmh <= 0) {
                                            repository.setSpeedAndRpm(45, 1950)
                                        }
                                    }
                                },
                                onOpenExternalMaps = {
                                    val dLat = liveMapNavState.destinationLat
                                    val dLng = liveMapNavState.destinationLng
                                    if (dLat != null && dLng != null) {
                                        val gmmUri = Uri.parse("google.navigation:q=$dLat,$dLng")
                                        val mapsIntent = Intent(Intent.ACTION_VIEW, gmmUri).apply {
                                            setPackage("com.google.android.apps.maps")
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        val started = runCatching {
                                            context.startActivity(mapsIntent)
                                            true
                                        }.getOrDefault(false)
                                        if (!started) {
                                            val fallback = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$dLat,$dLng?q=$dLat,$dLng")).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            runCatching { context.startActivity(fallback) }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                else -> {
                    val appPageIdx = (page - appsStartPageIndex).coerceIn(0, appChunks.lastIndex)
                    LauncherAppDrawerPage(
                        pageItems = appChunks[appPageIdx],
                        appPageIndex = appPageIdx,
                        isCurrentPage = pagerState.currentPage == page,
                        columns = appGridCols,
                        rows = appGridRows,
                        iconSize = launcherSettings.appIconSize,
                        pinnedPackages = launcherSettings.pinnedPackages,
                        dragController = appDragController,
                        quickActionPackageName = quickActionApp?.app?.packageName,
                        pressedItemId = pressedAppDrawerItemId,
                        rippleWave = if (pagerState.currentPage == page && appDrawerRippleWave?.targetAppPageIndex == appPageIdx) {
                            appDrawerRippleWave
                        } else {
                            null
                        }
                    )
                }
            }
        }

        // Stationary Widgets page header (slides cleanly from Home -> Widgets, stays fixed across widget pages)
        if (absolutePage < homePageIndex - 0.001f) {
            val currentWidgetPageIdx = (homePageIndex - 1 - pagerState.currentPage)
                .coerceIn(0, (widgetPageCount - 1).coerceAtLeast(0))
            LauncherWidgetsHeader(
                widgetPageIndex = currentWidgetPageIdx,
                totalWidgetPages = widgetPageCount,
                gridCols = widgetGridCols,
                gridRows = widgetGridRows,
                isEditMode = isWidgetEditMode,
                showVoiceMic = telemetry.voiceButtonStyle == VoiceButtonStyle.TOP_BAR,
                isVoiceListening = voiceUiState.isListening,
                onToggleVoiceListening = onToggleVoiceListening,
                onToggleEditMode = { isWidgetEditMode = it },
                onOpenWidgetPicker = { showWidgetPicker = true },
                onScreenOff = { ScreenBlackoutController.turnOff() },
                onBackToHome = {
                    isWidgetEditMode = false
                    scope.launch { pagerState.animateScrollToPage(homePageIndex) }
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationX = -(1f - widgetsReveal) * screenWidthPx
                        alpha = widgetsReveal
                    }
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            )
        }

        // Stationary App Drawer header (hidden while Quick Actions Menu or icon drag is active so top icons never flash before Drop-to-Pin)
        val hideAppHeader = isAppDragging || quickActionApp != null
        val headerDragAlpha by animateFloatAsState(
            targetValue = if (hideAppHeader) 0f else 1f,
            animationSpec = if (isAppDragging) snap() else tween(if (hideAppHeader) 110 else 160),
            label = "appHeaderDragAlpha"
        )
        if (absolutePage > homePageIndex + 0.001f && !isAppDragging && headerDragAlpha > 0.01f) {
            val currentAppPageIdx = (pagerState.currentPage - appsStartPageIndex).coerceIn(0, appChunks.lastIndex)
            LauncherAppDrawerHeader(
                totalAppCount = installedApps.size,
                appPageIndex = currentAppPageIdx,
                totalAppPages = appChunks.size,
                showVoiceMic = telemetry.voiceButtonStyle == VoiceButtonStyle.TOP_BAR,
                isVoiceListening = voiceUiState.isListening,
                onToggleVoiceListening = onToggleVoiceListening,
                onOpenSearch = { showSpotlightSearch = true },
                onAutoOrganize = { showAutoOrganizeConfirm = true },
                onOpenSettings = {
                    showSimulatorDrawer = false
                    controlsInitialTab = ControlsTab.SETTINGS
                    showControlsDrawer = true
                },
                onScreenOff = { ScreenBlackoutController.turnOff() },
                onBackToHome = {
                    scope.launch { pagerState.animateScrollToPage(homePageIndex) }
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationX = (1f - drawerReveal) * screenWidthPx
                        alpha = drawerReveal * headerDragAlpha
                    }
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            )
        }

        // Dynamic bottom page indicator inside shifted workspace (Widgets · Home · Apps 1..N)
            val isBottomAlwaysDock = reserveDockSpace && launcherSettings.dockPosition == DockPosition.BOTTOM
            LiquidMagneticPageIndicator(
                totalPages = totalPages,
                currentPagePosition = absolutePage,
                onSelectPage = { pageIndex ->
                    scope.launch { pagerState.animateScrollToPage(pageIndex) }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (isBottomAlwaysDock) 0.dp else 6.dp)
                    .then(if (isBottomAlwaysDock) Modifier.offset(y = 3.dp) else Modifier)
            )

            // In-app fallback AssistiveTouch Floating Mic across all pages when Overlay permission is not granted yet
            if (telemetry.voiceButtonStyle == VoiceButtonStyle.FLOATING && !hasOverlayPermission) {
                FloatingGlassMicButton(
                    isListening = voiceUiState.isListening,
                    onClick = onToggleVoiceListening
                )
            }
            } // end single blurred workspace content layer

            // Floating drag overlay above HorizontalPager for continuous cross-page App Drawer dragging
            AppDrawerDragOverlay(
                dragController = appDragController,
                iconSize = launcherSettings.appIconSize,
                pinnedPackages = launcherSettings.pinnedPackages
            )

            // Floating drag overlay above HorizontalPager for continuous cross-page Widget dragging
            WidgetDragOverlay(
                dragController = widgetDragController,
                telemetry = telemetry,
                maintenance = maintenance,
                appWidgetController = appWidgetController
            )
        }

        // In-app Obsidian Dock fallback positioned in reserved edge space when global overlay permission is not granted yet
        if (launcherSettings.dockEnabled && !hasOverlayPermission && !showBackgroundPicker && !shouldHideDockForInputOrModal) {
            Box(modifier = Modifier.fillMaxSize().then(quickBackdropBlurModifier)) {
                InAppObsidianDock(
                    settings = launcherSettings,
                    onGoHome = {
                        scope.launch { pagerState.animateScrollToPage(homePageIndex) }
                    },
                    onOpenApps = {
                        scope.launch { pagerState.animateScrollToPage(appsStartPageIndex) }
                    },
                    onLaunchApp = { pkg -> InstalledAppsRepository.launchApp(context, pkg) },
                    onUnpinApp = { pkg ->
                        val removed = repository.unpinDockApp(pkg)
                        if (removed) {
                            val label = installedApps.firstOrNull { it.packageName == pkg }?.label ?: pkg
                            pinFeedback = s.unpinnedFromDockFeedback(label)
                        }
                    },
                    onReorderPinnedApp = { pkg, targetIdx ->
                        repository.reorderPinnedDockApp(pkg, targetIdx)
                    },
                    onDockPillBoundsChanged = { dockPillBoundsInRoot = it }
                )
            }
        }
        }

        // Long-press Quick Actions Menu overlay (crisp focused app icon + menu above heavily blurred workspace)
        AppQuickActionOverlay(
            state = quickActionApp,
            iconSize = launcherSettings.appIconSize,
            dockInsetStart = dockInsetStart,
            dockInsetTop = dockInsetTop,
            dockInsetEnd = dockInsetEnd,
            dockInsetBottom = dockInsetBottom,
            pullOffsetProvider = { quickActionPullOffset },
            pullProgressProvider = { quickActionPullProgress },
            isHeld = isHoldingQuickAction,
            isDragging = isAppDragging,
            onTogglePinToDock = { app ->
                val activeAppCenter = quickActionApp?.iconRectInWorkspace?.center
                dismissQuickActionMenu()
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val pinnedNow = repository.togglePinnedDockApp(app.packageName)
                pinFeedback = if (pinnedNow) {
                    s.pinnedToDockFeedback(app.label)
                } else {
                    s.unpinnedFromDockFeedback(app.label)
                }
                if (activeAppCenter != null) {
                    appDrawerRippleWave = AppDrawerRippleWave(
                        targetAppPageIndex = (pagerState.currentPage - appsStartPageIndex).coerceAtLeast(0),
                        originInWorkspace = activeAppCenter,
                        triggerId = SystemClock.uptimeMillis(),
                        delayMs = 85L
                    )
                }
            },
            onAppInfo = { app ->
                dismissQuickActionMenu()
                InstalledAppsRepository.openAppInfo(context, app.packageName)
            },
            onUninstall = { app ->
                dismissQuickActionMenu()
                InstalledAppsRepository.uninstallApp(context, app.packageName)
            },
            onDismiss = {
                val activeAppCenter = quickActionApp?.iconRectInWorkspace?.center
                dismissQuickActionMenu()
                if (activeAppCenter != null) {
                    appDrawerRippleWave = AppDrawerRippleWave(
                        targetAppPageIndex = (pagerState.currentPage - appsStartPageIndex).coerceAtLeast(0),
                        originInWorkspace = activeAppCenter,
                        triggerId = SystemClock.uptimeMillis(),
                        delayMs = 85L
                    )
                }
            }
        )

        // Modal picker to add RioSense built-in or third-party Android app widgets
        val isIdLang = LocalAppLanguage.current == AppLanguage.ID
        val activeWidgetPageIdx = if (pagerState.currentPage < homePageIndex) {
            (homePageIndex - 1 - pagerState.currentPage).coerceIn(0, widgetPageCount - 1)
        } else {
            0
        }
        fun placeNewWidget(
            colSpan: Int,
            rowSpan: Int,
            buildItem: (targetPage: Int, col: Int, row: Int, w: Int, h: Int) -> PlacedWidgetItem
        ): Boolean {
            val safeW = colSpan.coerceIn(1, widgetGridCols)
            val safeH = rowSpan.coerceIn(1, widgetGridRows)
            val slotOnCurrent = findFirstFreeSlot(
                items = widgetWorkspace.items,
                pageIndex = activeWidgetPageIdx,
                colSpan = safeW,
                rowSpan = safeH,
                gridCols = widgetGridCols,
                gridRows = widgetGridRows
            )
            if (slotOnCurrent != null) {
                repository.addWidgetItem(
                    buildItem(activeWidgetPageIdx, slotOnCurrent.first, slotOnCurrent.second, safeW, safeH)
                )
                return true
            }
            for (p in 0 until widgetPageCount) {
                if (p == activeWidgetPageIdx) continue
                val freeOnOther = findFirstFreeSlot(
                    items = widgetWorkspace.items,
                    pageIndex = p,
                    colSpan = safeW,
                    rowSpan = safeH,
                    gridCols = widgetGridCols,
                    gridRows = widgetGridRows
                )
                if (freeOnOther != null) {
                    repository.addWidgetItem(
                        buildItem(p, freeOnOther.first, freeOnOther.second, safeW, safeH)
                    )
                    val targetPagerIndex = (homePageIndex - 1 - p).coerceIn(0, (homePageIndex - 1).coerceAtLeast(0))
                    scope.launch { pagerState.animateScrollToPage(targetPagerIndex) }
                    return true
                }
            }
            if (widgetPageCount < MAX_WIDGET_PAGES) {
                val newPage = repository.addWidgetPage()
                repository.addWidgetItem(buildItem(newPage, 0, 0, safeW, safeH))
                pendingTargetWidgetPage = newPage
                return true
            }
            pinFeedback = if (isIdLang) {
                "Grid widget penuh — hapus widget atau geser ukuran dulu"
            } else {
                "Widget grid is full — remove or resize a widget first"
            }
            return false
        }

        WidgetPickerOverlay(
            visible = showWidgetPicker,
            gridCols = widgetGridCols,
            appWidgetController = appWidgetController,
            onAddBuiltInWidget = { type ->
                val defaultW = if (type == BuiltInWidgetType.WEATHER || type == BuiltInWidgetType.VEHICLE) {
                    (widgetGridCols - 2).coerceAtLeast(2)
                } else {
                    type.defaultColSpan
                }
                val added = placeNewWidget(defaultW, type.defaultRowSpan) { pageIdx, col, row, w, h ->
                    PlacedWidgetItem(
                        id = "builtin_${type.name.lowercase()}_${System.currentTimeMillis()}",
                        pageIndex = pageIdx,
                        kind = WidgetItemKind.BUILT_IN,
                        builtInType = type,
                        col = col,
                        row = row,
                        colSpan = w,
                        rowSpan = h
                    )
                }
                showWidgetPicker = false
                if (added) isWidgetEditMode = true
            },
            onSelectAppWidget = { avail ->
                showWidgetPicker = false
                appWidgetController.requestAddAppWidget(
                    providerInfo = avail.providerInfo,
                    defaultSpan = avail.defaultColSpan to avail.defaultRowSpan
                ) { widgetId, info, span ->
                    val added = placeNewWidget(span.first, span.second) { pageIdx, col, row, w, h ->
                        PlacedWidgetItem(
                            id = "appwidget_${widgetId}_${System.currentTimeMillis()}",
                            pageIndex = pageIdx,
                            kind = WidgetItemKind.APP_WIDGET,
                            appWidgetId = widgetId,
                            providerComponent = info.provider.flattenToShortString(),
                            col = col,
                            row = row,
                            colSpan = w,
                            rowSpan = h
                        )
                    }
                    if (!added) {
                        appWidgetController.deleteWidgetId(widgetId)
                    } else {
                        isWidgetEditMode = true
                    }
                }
            },
            onDismiss = { showWidgetPicker = false }
        )

        // Slide-up live Background Preset Picker for Widgets, Apps, or Both
        AppDrawerBackgroundPickerOverlay(
            visible = showBackgroundPicker,
            selectedTarget = backgroundPickerTarget,
            widgetsBackground = launcherSettings.widgetsBackground,
            appDrawerBackground = launcherSettings.appDrawerBackground,
            onSelectTarget = { target ->
                backgroundPickerTarget = target
                when (target) {
                    BackgroundTarget.WIDGETS -> {
                        if (pagerState.currentPage >= homePageIndex) {
                            scope.launch { pagerState.animateScrollToPage((homePageIndex - 1).coerceAtLeast(0)) }
                        }
                    }
                    BackgroundTarget.APPS -> {
                        if (pagerState.currentPage < appsStartPageIndex) {
                            scope.launch { pagerState.animateScrollToPage(appsStartPageIndex) }
                        }
                    }
                    BackgroundTarget.BOTH -> {
                        if (pagerState.currentPage == homePageIndex) {
                            scope.launch { pagerState.animateScrollToPage(appsStartPageIndex) }
                        }
                    }
                }
            },
            onSelectBackground = { target, bg ->
                when (target) {
                    BackgroundTarget.WIDGETS -> repository.setWidgetsBackground(bg)
                    BackgroundTarget.APPS -> repository.setAppDrawerBackground(bg)
                    BackgroundTarget.BOTH -> repository.setSharedBackground(bg)
                }
            },
            onDismiss = { showBackgroundPicker = false }
        )

        // App Folder Modal Overlay (open group, rename, launch apps, remove app from group)
        AppFolderModalOverlay(
            folder = activeOpenFolder,
            iconSize = launcherSettings.appIconSize,
            pinnedPackages = launcherSettings.pinnedPackages,
            onLaunchApp = { app ->
                openFolderId = null
                InstalledAppsRepository.launchApp(context, app.packageName)
            },
            onRenameFolder = { id, newName ->
                repository.renameAppFolder(id, newName)
            },
            onRemoveAppFromFolder = { id, app ->
                repository.removeAppFromFolder(id, app.packageName, appsPerPage)
                pinFeedback = s.removedFromFolderFeedback(app.label)
            },
            onDismiss = { openFolderId = null }
        )

        // macOS Spotlight-style centered search overlay
        AppSpotlightSearchOverlay(
            visible = showSpotlightSearch,
            allApps = installedApps,
            pinnedPackages = launcherSettings.pinnedPackages,
            onLaunchApp = { app ->
                showSpotlightSearch = false
                InstalledAppsRepository.launchApp(context, app.packageName)
            },
            onTogglePinApp = { app ->
                val pinnedNow = repository.togglePinnedDockApp(app.packageName)
                pinFeedback = if (pinnedNow) {
                    s.pinnedToDockFeedback(app.label)
                } else {
                    s.unpinnedFromDockFeedback(app.label)
                }
            },
            onDismiss = { showSpotlightSearch = false }
        )

        val searchOriginLat = when {
            telemetry.simulatorMode && simMapDrive.lat != null -> simMapDrive.lat!!
            telemetry.liveLatitude != null -> telemetry.liveLatitude
            telemetry.simulatorMode -> -7.7928
            else -> -6.193125
        }
        val searchOriginLng = when {
            telemetry.simulatorMode && simMapDrive.lng != null -> simMapDrive.lng!!
            telemetry.liveLongitude != null -> telemetry.liveLongitude
            telemetry.simulatorMode -> 110.3658
            else -> 106.823214
        }
        LiveMapSearchOverlay(
            visible = showLiveMapSearch,
            originLat = searchOriginLat,
            originLng = searchOriginLng,
            isIdLang = isIdLang,
            isRouting = liveMapNavState.isLoading,
            routeError = liveMapNavState.errorMessage,
            prefilledQuery = prefilledLiveMapSearch?.query,
            prefilledResults = prefilledLiveMapSearch?.places.orEmpty(),
            prefilledAvoidTolls = prefilledLiveMapSearch?.avoidTolls ?: false,
            prefilledToken = prefilledLiveMapSearch?.token ?: 0L,
            onStartFromPreview = { preview ->
                val result = LiveMapNavigationEngine.activatePreview(preview)
                if (result.active && result.routePoints.size >= 2) {
                    if (telemetry.simulatorMode) {
                        SimulatedMapDriveController.startCustomRoute(
                            title = result.destinationName,
                            points = result.routePoints.map { SimRoutePoint(it.lat, it.lng) },
                            defaultSpeedKmh = 45,
                            autoPlay = true
                        )
                        if (telemetry.speedKmh <= 0) {
                            repository.setSpeedAndRpm(45, 1950)
                        }
                    }
                    showLiveMapSearch = false
                    prefilledLiveMapSearch = null
                }
            },
            onStartFromPlaceFallback = { place, avoidTolls ->
                scope.launch {
                    val result = LiveMapNavigationEngine.startNavigationToPlace(
                        originLat = searchOriginLat,
                        originLng = searchOriginLng,
                        place = place,
                        avoidTolls = avoidTolls,
                        isId = isIdLang
                    )
                    if (result.active && result.routePoints.size >= 2) {
                        if (telemetry.simulatorMode) {
                            SimulatedMapDriveController.startCustomRoute(
                                title = result.destinationName,
                                points = result.routePoints.map { SimRoutePoint(it.lat, it.lng) },
                                defaultSpeedKmh = 45,
                                autoPlay = true
                            )
                            if (telemetry.speedKmh <= 0) {
                                repository.setSpeedAndRpm(45, 1950)
                            }
                        }
                        showLiveMapSearch = false
                        prefilledLiveMapSearch = null
                    }
                }
            },
            onDismiss = {
                showLiveMapSearch = false
                prefilledLiveMapSearch = null
            }
        )

        // Consistent single-line Obsidian floating notification card
        pinFeedback?.let { message ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 46.dp + dockInsetBottom)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xEB11141B))
                    .border(0.8.dp, ObsidianColors.ObsidianSubBorder, RoundedCornerShape(14.dp))
                    .clickable { pinFeedback = null }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = message,
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 3c. DYNAMIC ISLAND (top-center; alerts > navigation > music; same component as the global overlay).
        // Vehicle alerts and service reminders are shown here on every page (no bottom toast anymore).
        DynamicIsland(
            enabled = activeTourStep == null && !isScreenOff,
            onOpenServiceReminders = {
                showSimulatorDrawer = false
                controlsInitialTab = ControlsTab.SERVICE
                showControlsDrawer = true
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp + dockInsetTop)
        )

        if (showVolumePopover) {
            val isIdVol = LocalAppLanguage.current == AppLanguage.ID
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showVolumePopover = false }
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 46.dp + dockInsetTop, end = 14.dp + dockInsetEnd)
                        .width(280.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ObsidianColors.ObsidianPanel)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { volumePopoverTouchMs = SystemClock.elapsedRealtime() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isIdVol) "Volume Media" else "Media Volume",
                        color = ObsidianColors.MutedSilver,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    ObsidianVolumeSlider(
                        onInteract = { volumePopoverTouchMs = SystemClock.elapsedRealtime() },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(ObsidianColors.ObsidianHairline)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isIdVol) "Suara Alarm" else "Alarm Chime",
                            color = ObsidianColors.PureSilver,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        ObsidianToggle(
                            checked = !telemetry.audioAlarmMuted,
                            onCheckedChange = {
                                volumePopoverTouchMs = SystemClock.elapsedRealtime()
                                repository.toggleAudioMute()
                            }
                        )
                    }
                    if (!hasMediaAccess) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(ObsidianColors.ObsidianHairline)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isIdVol) "Akses Media & Island" else "Media & Island Access",
                                color = ObsidianColors.PureSilver,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            ObsidianTextAction(
                                text = if (isIdVol) "Izinkan" else "Allow",
                                color = permissionActionColor(false),
                                onClick = {
                                    showVolumePopover = false
                                    showMediaPermissionGuide = true
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showMediaPermissionGuide) {
            PermissionGuideDialog(
                guide = SystemPermissionGuide.MEDIA_ACCESS,
                isIdLang = LocalAppLanguage.current == AppLanguage.ID,
                onConfirm = {
                    showMediaPermissionGuide = false
                    MediaSessionBridge.openNotificationListenerSettings(context)
                },
                onDismiss = { showMediaPermissionGuide = false }
            )
        }

        // 3d. SMART AUTO-ORGANIZE: confirmation + undo toast
        if (showAutoOrganizeConfirm) {
            val isIdOrg = LocalAppLanguage.current == AppLanguage.ID
            AlertDialog(
                onDismissRequest = { showAutoOrganizeConfirm = false },
                containerColor = ObsidianColors.ObsidianPanel,
                title = {
                    Text(
                        text = if (isIdOrg) "Rapikan aplikasi otomatis?" else "Auto-organize apps?",
                        color = ObsidianColors.PureSilver,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Text(
                        text = if (isIdOrg) {
                            "Aplikasi yang belum dikelompokkan akan disusun ke grup (minimal 5 aplikasi per grup). " +
                                "Folder buatanmu tidak diubah dan aplikasi utama tetap di luar. Bisa dibatalkan setelahnya."
                        } else {
                            "Ungrouped apps will be sorted into groups (at least 5 apps per group). " +
                                "Your own folders are kept and main apps stay outside. You can undo afterwards."
                        },
                        color = ObsidianColors.MutedSilver,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                },
                dismissButton = {
                    ObsidianTextAction(
                        text = if (isIdOrg) "Batal" else "Cancel",
                        color = ObsidianColors.MutedSilver,
                        onClick = { showAutoOrganizeConfirm = false }
                    )
                },
                confirmButton = {
                    ObsidianTextAction(
                        text = if (isIdOrg) "Rapikan" else "Organize",
                        onClick = {
                            showAutoOrganizeConfirm = false
                            scope.launch {
                                val changed = withContext(Dispatchers.IO) {
                                    repository.autoOrganizeAppDrawer(context, installedApps, appsPerPage, isIdOrg)
                                }
                                if (changed) autoOrganizeUndoToken = System.currentTimeMillis()
                                else autoOrganizeNothingToken = System.currentTimeMillis()
                            }
                        }
                    )
                }
            )
        }
        LaunchedEffect(autoOrganizeUndoToken) {
            if (autoOrganizeUndoToken > 0L) {
                delay(7_000L)
                autoOrganizeUndoToken = 0L
            }
        }
        LaunchedEffect(autoOrganizeNothingToken) {
            if (autoOrganizeNothingToken > 0L) {
                delay(3_000L)
                autoOrganizeNothingToken = 0L
            }
        }
        if (autoOrganizeUndoToken > 0L || autoOrganizeNothingToken > 0L) {
            val isIdOrg = LocalAppLanguage.current == AppLanguage.ID
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 46.dp + dockInsetBottom)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xEB11141B))
                    .padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = when {
                        autoOrganizeNothingToken > 0L -> if (isIdOrg) "Tidak ada yang perlu dirapikan" else "Nothing to organize"
                        isIdOrg -> "Aplikasi dirapikan"
                        else -> "Apps organized"
                    },
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
                if (autoOrganizeUndoToken > 0L) {
                    ObsidianTextAction(
                        text = if (isIdOrg) "Batalkan" else "Undo",
                        onClick = {
                            repository.undoAutoOrganize()
                            autoOrganizeUndoToken = 0L
                        }
                    )
                }
            }
        }

        // 4. SIMULATOR SHEET (Opened from top-left "Simulator" badge; easily hidden via SHOW_SIMULATOR_TOOLS)
        if (SHOW_SIMULATOR_TOOLS && showSimulatorDrawer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable { showSimulatorDrawer = false }
                    .padding(
                        start = dockInsetStart,
                        top = dockInsetTop,
                        end = dockInsetEnd,
                        bottom = dockInsetBottom
                    ),
                contentAlignment = Alignment.CenterStart
            ) {
                val simTripCount = tripHistory.count {
                    it.id.startsWith("sim_trip_") || it.id.startsWith("demo_trip_")
                }
                val simServiceCount = maintenance.items.sumOf { item ->
                    item.history.count { it.id.startsWith("sim_srv_") }
                }
                val simLogCount = activityLogs.count { it.source == "Simulator" } +
                    errorLogs.count { it.source == "Simulator" }
                val hasSimOdometer = repository.isSimOdometerInjected()

                SimulatorAndSettingsSheet(
                    telemetry = telemetry,
                    onSetSimulatorMode = { enabled -> repository.setSimulatorMode(enabled) },
                    onActivateLiveMapMode = {
                        repository.setHomeStageBackdropMode(HomeStageBackdropMode.LIVE_MAP)
                    },
                    simTripCount = simTripCount,
                    simServiceCount = simServiceCount,
                    simLogCount = simLogCount,
                    hasSimOdometer = hasSimOdometer,
                    onSeedSimulatedTrips = { repository.seedSimulatedTrips() },
                    onSeedSimulatedServiceRecords = { repository.seedSimulatedServiceRecords() },
                    onClearAllSimulatorData = { repository.clearAllSimulatorData() },
                    onSpeedRpmChange = { sp, rpm -> repository.setSpeedAndRpm(sp, rpm) },
                    onCoolantChange = { temp -> repository.setCoolantTemp(temp) },
                    onToggleDoor = { code -> repository.toggleDoor(code) },
                    onToggleLock = { repository.toggleCentralLock() },
                    onToggleLight = { code -> repository.toggleLight(code) },
                    onToggleTpmsSignal = { available -> repository.setTpmsSignalAvailable(available) },
                    onTirePressureChange = { code, psi -> repository.setTirePressure(code, psi) },
                    onTireTempChange = { code, temp -> repository.setTireTemp(code, temp) },
                    onPaintColorSelect = { color -> repository.setPaintColor(color) },
                    onBatteryVoltageChange = { volts -> repository.setBatteryVoltage(volts) },
                    onApplyNormalPreset = { repository.applyNormalPreset() },
                    onApplyAlertPreset = { repository.applyAlertShowcasePreset() },
                    onSimulateEngineStart = { repository.simulateEngineStart() },
                    onSimulateEngineOff = { repository.simulateEngineOff() },
                    onSimulateObdOdometer = { repository.simulateObdOdometerSignal() },
                    onInjectDtc = { code -> repository.injectSimulatedDtc(code) },
                    onClose = { showSimulatorDrawer = false },
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                )
            }
        }

        // 5. CONTROLS MENU SHEET (OBD-II Diagnostics: Error Log, Activity Log, Service & Settings)
        if (showControlsDrawer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable {
                        showControlsDrawer = false
                        autoEditOdometerTrigger = 0L
                    }
                    .padding(
                        start = dockInsetStart,
                        top = dockInsetTop,
                        end = dockInsetEnd,
                        bottom = dockInsetBottom
                    ),
                contentAlignment = Alignment.CenterEnd
            ) {
                key(if (activeTourStep != null) controlsInitialTab else null) {
                ControlsMenuSheet(
                    telemetry = telemetry,
                    maintenance = maintenance,
                    currentLanguage = LocalAppLanguage.current,
                    onLanguageChange = { lang -> repository.setAppLanguage(lang) },
                    onWelcomeSoundModeChange = { mode ->
                        repository.setWelcomeSoundMode(mode)
                    },
                    onEngineOffVoiceReminderChange = { enabled ->
                        repository.setEngineOffVoiceReminderEnabled(enabled)
                    },
                    onVoiceButtonStyleChange = { style ->
                        repository.setVoiceButtonStyle(style)
                    },
                    onTripRecordingEnabledChange = { enabled ->
                        if (enabled && !hasPreciseLocationPermission) {
                            pendingEnableTripAfterLocation = true
                            onRequestPreciseLocationPermission()
                        } else {
                            pendingEnableTripAfterLocation = false
                            repository.setTripRecordingEnabled(enabled)
                        }
                    },
                    onTopBarBrandLogoChange = { logo ->
                        repository.setTopBarBrandLogo(logo)
                    },
                    onHomeStageBackdropModeChange = { mode ->
                        repository.setHomeStageBackdropMode(mode)
                        if (mode == HomeStageBackdropMode.LIVE_MAP && !hasLocationPermission) {
                            onRequestPreciseLocationPermission()
                        }
                    },
                    onToggleLiveMapPoiCategory = { category ->
                        repository.toggleLiveMapPoiCategory(category)
                    },
                    onRoadEffectEnabledChange = { enabled ->
                        repository.setRoadEffectEnabled(enabled)
                    },
                    launcherSettings = launcherSettings,
                    hasOverlayPermission = hasOverlayPermission,
                    hasLocationPermission = hasPreciseLocationPermission,
                    hasMicPermission = hasMicPermission,
                    onDockEnabledChange = { enabled ->
                        repository.setDockEnabled(enabled)
                    },
                    onDockDisplayModeChange = { mode -> repository.setDockDisplayMode(mode) },
                    onDockPositionChange = { pos -> repository.setDockPosition(pos) },
                    onDockSizeChange = { size -> repository.setDockSize(size) },
                    onAppIconSizeChange = { size -> repository.setAppIconSize(size) },
                    onOpenBackgroundPicker = {
                        showControlsDrawer = false
                        showSimulatorDrawer = false
                        when {
                            pagerState.currentPage < homePageIndex -> {
                                backgroundPickerTarget = BackgroundTarget.WIDGETS
                            }
                            pagerState.currentPage >= appsStartPageIndex -> {
                                backgroundPickerTarget = BackgroundTarget.APPS
                            }
                            else -> {
                                backgroundPickerTarget = BackgroundTarget.APPS
                                scope.launch { pagerState.animateScrollToPage(appsStartPageIndex) }
                            }
                        }
                        showBackgroundPicker = true
                    },
                    onRequestOverlayPermission = onRequestOverlayPermission,
                    onRequestLocationPermission = onRequestPreciseLocationPermission,
                    onRequestMicPermission = onRequestMicPermission,
                    onOpenHomeLauncherSettings = onOpenHomeLauncherSettings,
                    initialTab = controlsInitialTab,
                    autoEditOdometerTrigger = autoEditOdometerTrigger,
                    tripHistory = tripHistory,
                    activeTrip = activeTrip,
                    onDeleteTrip = { tripId -> repository.deleteTrip(tripId) },
                    onClearTripHistory = { repository.clearTripHistory() },
                    errorLogs = errorLogs,
                    activityLogs = activityLogs,
                    isActivityPaused = isActivityPaused,
                    onToggleActivityPause = { repository.toggleActivityLogPaused() },
                    onClearErrorLogs = { repository.clearErrorLogs() },
                    onClearActivityLogs = { repository.clearActivityLogs() },
                    onUpdateOdometer = { km ->
                        repository.updateOdometerKm(km)
                        if (km > 0 && !telemetry.obdConnected && !hasPreciseLocationPermission) {
                            onRequestPreciseLocationPermission()
                        }
                    },
                    onUseObdOdometer = { repository.resolveOdometerConflictUseObd() },
                    onKeepGpsOdometer = { repository.resolveOdometerConflictKeepGps() },
                    onRemindDaysChange = { days -> repository.setMaintenanceRemindDays(days) },
                    onRemindKmChange = { km -> repository.setMaintenanceRemindKm(km) },
                    onLogServiceRecord = { id, dateMs, odoKm, costIdr, note ->
                        repository.logMaintenanceServiceRecord(id, dateMs, odoKm, costIdr, note)
                    },
                    onDeleteHistoryRecord = { id, recId ->
                        repository.deleteMaintenanceHistoryRecord(id, recId)
                    },
                    onUpdateServiceSchedule = { id, months, km ->
                        repository.updateMaintenanceItemSchedule(id, months, km)
                    },
                    onAddCustomServiceItem = { name, months, km, dateMs, odoKm, costIdr, note ->
                        repository.addCustomMaintenanceItem(name, months, km, dateMs, odoKm, costIdr, note)
                    },
                    onDeleteCustomServiceItem = { id -> repository.deleteCustomMaintenanceItem(id) },
                    onResetMaintenanceToStandard = { repository.resetMaintenanceToStandard() },
                    onSpeedLockThresholdChange = { kmh -> repository.setSpeedLockThreshold(kmh) },
                    onTpmsLowPsiChange = { psi -> repository.setTpmsLowThreshold(psi) },
                    onTpmsHighPsiChange = { psi -> repository.setTpmsHighThreshold(psi) },
                    onTpmsHighTempChange = { tempC -> repository.setTpmsHighTempThreshold(tempC) },
                    onCoolantOverheatChange = { tempC -> repository.setCoolantOverheatThreshold(tempC) },
                    onBatteryLowChange = { volts -> repository.setBatteryLowThreshold(volts) },
                    onBatteryHighChange = { volts -> repository.setBatteryHighThreshold(volts) },
                    onResetSettingsToStandard = { repository.resetAlertSettingsToStandard() },
                    onReplayAppTour = {
                        autoEditOdometerTrigger = 0L
                        navigateToTourStep(AppTourStep.WELCOME)
                    },
                    onClose = {
                        showControlsDrawer = false
                        autoEditOdometerTrigger = 0L
                    },
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                )
                }
            }
        }

        // 6. OBD-II vs GPS ODOMETER ACCURACY PICKER MODAL (Shown when both sources differ)
        maintenance.pendingObdOdometerKm?.let { obdOdoKm ->
            val modalShape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(
                        start = dockInsetStart,
                        top = dockInsetTop,
                        end = dockInsetEnd,
                        bottom = dockInsetBottom
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.56f)
                        .clip(modalShape)
                        .background(Color(0xF711141C))
                        .border(1.dp, ObsidianColors.ObsidianSubBorder, modalShape)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = s.odoConflictTitle,
                        color = ObsidianColors.PureSilver,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = s.odoConflictSubtitle,
                        color = ObsidianColors.MutedSilver,
                        fontSize = 11.5.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF152820))
                                .border(1.dp, ObsidianColors.EmeraldNominal.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .clickable { repository.resolveOdometerConflictUseObd() }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = s.odoUseObdBtn,
                                color = ObsidianColors.EmeraldNominal,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${String.format("%,d", obdOdoKm)} km",
                                color = ObsidianColors.PureSilver,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianColors.CobaltSurface)
                                .border(1.dp, ObsidianColors.CobaltAccent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .clickable { repository.resolveOdometerConflictKeepGps() }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = s.odoKeepGpsBtn,
                                color = ObsidianColors.CobaltAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${String.format("%,d", maintenance.currentOdometerKm)} km",
                                color = ObsidianColors.PureSilver,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        // 7. FIRST-INSTALL APP TOUR: Welcome (language) -> info steps -> setup steps (launcher, overlay, media, ODO, GPS)
        activeTourStep?.let { step ->
            val stepNumber = tourPlan.indexOf(step) + 1
            val totalSteps = tourPlan.size
            if (step == AppTourStep.ODO_SETUP) {
                OdometerSetupCard(
                    isId = LocalAppLanguage.current == AppLanguage.ID,
                    stepNumber = stepNumber,
                    totalSteps = totalSteps,
                    onSave = { km ->
                        repository.updateOdometerKm(km)
                        goToNextTourStep(step)
                    },
                    onDismiss = { goToNextTourStep(step) },
                    onBack = { navigateToTourStep(previousTourStep(step)) }
                )
            } else {
                AppTourOverlay(
                    activeStep = step,
                    registry = tourRegistry,
                    currentLanguage = LocalAppLanguage.current,
                    onLanguageChange = { lang -> repository.setAppLanguage(lang) },
                    stepNumber = stepNumber,
                    totalSteps = totalSteps,
                    setupGranted = isTourSetupDone(step),
                    onSetupAction = {
                        when (step) {
                            AppTourStep.LAUNCHER_SETUP -> onOpenHomeLauncherSettings()
                            AppTourStep.OVERLAY_SETUP -> onRequestOverlayPermission()
                            AppTourStep.MEDIA_SETUP -> MediaSessionBridge.openNotificationListenerSettings(context)
                            AppTourStep.LOCATION_SETUP -> onRequestLocationPermission()
                            else -> Unit
                        }
                    },
                    onNext = { goToNextTourStep(step) },
                    onBack = { navigateToTourStep(previousTourStep(step)) },
                    // "Skip" only skips the info walkthrough; the still-needed setup steps are still offered
                    onSkip = {
                        val firstSetup = tourPlan.firstOrNull {
                            it.ordinal >= AppTourStep.LAUNCHER_SETUP.ordinal && !isTourSetupDone(it)
                        }
                        if (firstSetup != null && step.ordinal < firstSetup.ordinal) {
                            navigateToTourStep(firstSetup)
                        } else {
                            finishTour()
                        }
                    },
                    onFinish = { finishTour() }
                )
            }
        }
        }

        // In-app Night Blackout curtain fallback when Overlay permission has not been granted yet
        if (isScreenOff && !hasOverlayPermission) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { ScreenBlackoutController.turnOn() }
            )
        }
    }
}

@Composable
private fun TopObsidianBar(
    telemetry: VehicleTelemetry,
    isTripRecordingActive: Boolean,
    activeTripKm: Float?,
    showSimulatorEntry: Boolean,
    hasServiceReminder: Boolean,
    isVoiceListening: Boolean,
    onSelectPaint: (KiaRioPaintColor) -> Unit,
    onToggleVoiceListening: () -> Unit,
    onToggleTripRecording: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenSimulator: () -> Unit,
    onOpenControls: () -> Unit,
    onScreenOff: () -> Unit,
    onMinimize: () -> Unit
) {
    val s = appStrings()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Brand & Clickable Simulator Entry (or OBD Status when Simulator is hidden/off)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (telemetry.topBarBrandLogo) {
                TopBarBrandLogo.RIOSENSE -> Image(
                    painter = painterResource(id = R.drawable.riosense_wordmark),
                    contentDescription = "RioSense",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(20.dp)
                )

                TopBarBrandLogo.KIA_CLASSIC -> Image(
                    painter = painterResource(id = R.drawable.ic_kia_classic),
                    contentDescription = "Kia",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(25.dp)
                )

                TopBarBrandLogo.KIA_MODERN -> Image(
                    painter = painterResource(id = R.drawable.ic_kia_modern),
                    contentDescription = "Kia",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(18.dp)
                )
            }

            if (!telemetry.simulatorMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (telemetry.obdConnected) Color(0xFF38A169) else Color(0xFF646C7E))
                    )
                    Text(
                        text = if (telemetry.obdConnected) s.obdConnected else s.obdStandby,
                        color = ObsidianColors.DimSilver,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
            }

            if (showSimulatorEntry) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (telemetry.simulatorMode) Color(0xFF15181F) else Color(0xFF12141A))
                        .clickable { onOpenSimulator() }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(
                                if (telemetry.simulatorMode) ObsidianColors.CobaltAccent else Color(0xFF555D6E)
                            )
                    )
                    Text(
                        text = if (telemetry.simulatorMode) "${s.simulator} · ON" else "Sim · OFF",
                        color = if (telemetry.simulatorMode) ObsidianColors.PureSilver else ObsidianColors.DimSilver,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Paint Swatches (Clean circles without noisy labels)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KiaRioPaintColor.entries.forEach { paint ->
                val isSelected = telemetry.paintColor == paint
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 20.dp else 15.dp)
                        .clip(CircleShape)
                        .background(paint.primaryHex)
                        .then(
                            if (isSelected) {
                                Modifier.border(1.5.dp, Color.White, CircleShape)
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onSelectPaint(paint) }
                )
            }
        }

        // Borderless Top-Right OEM Icon Bar (Mic, GPS Route, Chime Speaker, Controls Sliders, Minimize PiP)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Voice Command Microphone Icon (shown in Top Bar by default; hidden when Floating style is active)
            if (telemetry.voiceButtonStyle == VoiceButtonStyle.TOP_BAR) {
                TopBarVoiceMicButton(
                    isListening = isVoiceListening,
                    onClick = onToggleVoiceListening,
                    modifier = Modifier.tourTarget(AppTourTarget.HOME_VOICE_AREA)
                )
            }

            // Borderless Trip Tracking Shortcut (winding route icon + live km when ON; slashed icon when OFF)
            Row(
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onToggleTripRecording() }
                    .padding(horizontal = 6.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                TripRouteVectorIcon(
                    tint = if (isTripRecordingActive) ObsidianColors.EmeraldNominal else ObsidianColors.DimSilver,
                    slashed = !isTripRecordingActive,
                    modifier = Modifier.size(19.dp)
                )
                if (isTripRecordingActive) {
                    val km = activeTripKm ?: 0f
                    Text(
                        text = if (km < 10f) {
                            String.format(java.util.Locale.US, "%.2f km", km)
                        } else {
                            String.format(java.util.Locale.US, "%.1f km", km)
                        },
                        color = if (km > 0f) ObsidianColors.PureSilver else ObsidianColors.MutedSilver,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // 1A. Borderless Chime / Muted Speaker Icon (Speaker + waves when ON; diagonal slash when Muted)
            Box(
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onToggleMute() }
                    .padding(horizontal = 7.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                SpeakerChimeVectorIcon(
                    muted = telemetry.audioAlarmMuted,
                    modifier = Modifier.size(19.dp)
                )
            }

            // 2A. Borderless Controls Sliders Icon (+ small Amber dot at top-right if service is due)
            Box(
                modifier = Modifier
                    .tourTarget(AppTourTarget.CONTROLS_BTN)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onOpenControls() }
                    .padding(horizontal = 7.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                ControlsSlidersVectorIcon(
                    tint = ObsidianColors.PureSilver,
                    modifier = Modifier.size(19.dp)
                )
                if (hasServiceReminder) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 2.dp, y = (-2).dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(ObsidianColors.AmberCaution)
                    )
                }
            }

            // 3A. Borderless Screen Off / Night Blackout Icon
            TopBarScreenOffButton(onClick = onScreenOff)

            // 4A. Borderless Minimize / Floating Pill PiP Icon
            Box(
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onMinimize() }
                    .padding(horizontal = 7.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                MinimizePipVectorIcon(
                    tint = ObsidianColors.MutedSilver,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

/**
 * AssistiveTouch-inspired draggable frosted-glass rounded square microphone button.
 * Snaps smoothly to the nearest horizontal screen edge on release so it never obscures
 * the central 360-degree Kia Rio viewport.
 */
@Composable
private fun FloatingGlassMicButton(
    isListening: Boolean,
    onClick: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val buttonSizeDp = 52.dp
        val edgeMarginDp = 12.dp
        val buttonSizePx = with(density) { buttonSizeDp.toPx() }
        val edgeMarginPx = with(density) { edgeMarginDp.toPx() }
        val maxXPx = (with(density) { maxWidth.toPx() } - buttonSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val maxYPx = (with(density) { maxHeight.toPx() } - buttonSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)

        var isDragging by remember { mutableStateOf(false) }
        var targetX by remember { mutableFloatStateOf(-1f) }
        var targetY by remember { mutableFloatStateOf(-1f) }

        // Default position: right edge, slightly below vertical center (ergonomic thumb reach)
        val resolvedX = if (targetX < 0f) maxXPx else targetX.coerceIn(edgeMarginPx, maxXPx)
        val resolvedY = if (targetY < 0f) (maxYPx * 0.58f).coerceIn(edgeMarginPx, maxYPx) else targetY.coerceIn(edgeMarginPx, maxYPx)

        val animatedX by animateFloatAsState(
            targetValue = resolvedX,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "floatingMicSnapX"
        )

        val displayX = if (isDragging) resolvedX else animatedX
        val shape = RoundedCornerShape(15.dp)

        val glassBgBrush = if (isListening) {
            Brush.verticalGradient(
                colors = listOf(ObsidianColors.CobaltGlassTop, ObsidianColors.CobaltGlassBottom)
            )
        } else if (isDragging) {
            Brush.verticalGradient(
                colors = listOf(Color(0xD42C3648), Color(0xC2181F2B))
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(Color(0xB8252D3D), Color(0xA6141923))
            )
        }

        val glassRimBrush = if (isListening) {
            Brush.verticalGradient(
                colors = listOf(
                    ObsidianColors.CobaltAccent.copy(alpha = 0.88f),
                    ObsidianColors.CobaltAccent.copy(alpha = 0.45f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.14f))
            )
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(displayX.roundToInt(), resolvedY.roundToInt()) }
                .size(buttonSizeDp)
                .tourTarget(AppTourTarget.HOME_VOICE_AREA)
                .clip(shape)
                .background(glassBgBrush)
                .border(width = 1.dp, brush = glassRimBrush, shape = shape)
                .pointerInput(maxXPx, maxYPx) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            if (targetX < 0f) targetX = maxXPx
                            if (targetY < 0f) targetY = (maxYPx * 0.58f).coerceIn(edgeMarginPx, maxYPx)
                        },
                        onDragEnd = {
                            isDragging = false
                            // Snap smoothly to nearest horizontal edge like iPhone AssistiveTouch
                            val midX = (edgeMarginPx + maxXPx) * 0.5f
                            targetX = if (targetX < midX) edgeMarginPx else maxXPx
                        },
                        onDragCancel = {
                            isDragging = false
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            targetX = (targetX + dragAmount.x).coerceIn(edgeMarginPx, maxXPx)
                            targetY = (targetY + dragAmount.y).coerceIn(edgeMarginPx, maxYPx)
                        }
                    )
                }
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            // Subtle frosted inner glass square (AssistiveTouch depth cue)
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isListening) 0.18f else 0.15f),
                                Color.White.copy(alpha = 0.05f)
                            )
                        )
                    )
                    .border(
                        width = 0.7.dp,
                        color = if (isListening) {
                            ObsidianColors.CobaltAccent.copy(alpha = 0.55f)
                        } else {
                            Color.White.copy(alpha = 0.18f)
                        },
                        shape = RoundedCornerShape(11.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                MicrophoneVectorIcon(
                    tint = if (isListening) {
                        ObsidianColors.CobaltAccent
                    } else {
                        ObsidianColors.PureSilver.copy(alpha = 0.94f)
                    },
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

/**
 * Shared borderless top-bar voice microphone icon button used on Home, Widgets, and App Drawer headers.
 */
@Composable
internal fun TopBarVoiceMicButton(
    isListening: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (isListening) {
                    Modifier
                        .background(ObsidianColors.CobaltSurface)
                        .border(0.9.dp, ObsidianColors.CobaltAccent.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 7.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        MicrophoneVectorIcon(
            tint = if (isListening) ObsidianColors.CobaltAccent else ObsidianColors.MutedSilver,
            modifier = Modifier.size(19.dp)
        )
    }
}

/**
 * Pixel-centered vector microphone icon drawn on Canvas.
 */
@Composable
internal fun MicrophoneVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.4.dp.toPx()

        // Capsule head
        val capW = w * 0.38f
        val capH = h * 0.50f
        val capLeft = (w - capW) * 0.5f
        drawRoundRect(
            color = tint,
            topLeft = Offset(capLeft, h * 0.08f),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(capW * 0.5f, capW * 0.5f),
            style = Stroke(width = stroke)
        )

        // U-shaped receiver arc
        val arcW = w * 0.68f
        val arcH = h * 0.44f
        drawArc(
            color = tint,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset((w - arcW) * 0.5f, h * 0.28f),
            size = Size(arcW, arcH),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )

        // Stand stem + base
        drawLine(
            color = tint,
            start = Offset(w * 0.5f, h * 0.72f),
            end = Offset(w * 0.5f, h * 0.90f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.30f, h * 0.90f),
            end = Offset(w * 0.70f, h * 0.90f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/**
 * 1A: Minimalist Speaker / Chime vector icon.
 * Draws a speaker cone + curved sound wave when unmuted, or a dimmed speaker
 * crossed by a diagonal slash when muted.
 */
@Composable
private fun SpeakerChimeVectorIcon(
    muted: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.35.dp.toPx()
        val baseColor = if (muted) ObsidianColors.DimSilver else ObsidianColors.MutedSilver

        // Speaker cone polygon
        val conePath = Path().apply {
            moveTo(w * 0.12f, h * 0.37f)
            lineTo(w * 0.30f, h * 0.37f)
            lineTo(w * 0.54f, h * 0.17f)
            lineTo(w * 0.54f, h * 0.83f)
            lineTo(w * 0.30f, h * 0.63f)
            lineTo(w * 0.12f, h * 0.63f)
            close()
        }
        drawPath(
            path = conePath,
            color = baseColor,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        if (!muted) {
            // Sound wave arcs on the right
            drawArc(
                color = baseColor,
                startAngle = -45f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(w * 0.44f, h * 0.28f),
                size = Size(w * 0.30f, h * 0.44f),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = baseColor,
                startAngle = -50f,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = Offset(w * 0.48f, h * 0.16f),
                size = Size(w * 0.44f, h * 0.68f),
                style = Stroke(width = stroke * 0.9f, cap = StrokeCap.Round)
            )
        } else {
            // Crisp diagonal slash when muted
            drawLine(
                color = ObsidianColors.DeepObsidian,
                start = Offset(w * 0.14f, h * 0.14f),
                end = Offset(w * 0.86f, h * 0.86f),
                strokeWidth = stroke * 2.2f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = ObsidianColors.MutedSilver,
                start = Offset(w * 0.14f, h * 0.14f),
                end = Offset(w * 0.86f, h * 0.86f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * 2A: Minimalist 2-track horizontal sliders vector icon representing Controls.
 */
@Composable
private fun ControlsSlidersVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.35.dp.toPx()
        val knobR = 2.0.dp.toPx()

        // Top slider track + knob at ~66%
        val topY = h * 0.30f
        val topKnobX = w * 0.66f
        drawLine(tint, Offset(w * 0.10f, topY), Offset(w * 0.90f, topY), stroke, StrokeCap.Round)
        drawCircle(ObsidianColors.DeepObsidian, radius = knobR + 0.8.dp.toPx(), center = Offset(topKnobX, topY))
        drawCircle(tint, radius = knobR, center = Offset(topKnobX, topY), style = Stroke(width = stroke))

        // Bottom slider track + knob at ~34%
        val botY = h * 0.70f
        val botKnobX = w * 0.34f
        drawLine(tint, Offset(w * 0.10f, botY), Offset(w * 0.90f, botY), stroke, StrokeCap.Round)
        drawCircle(ObsidianColors.DeepObsidian, radius = knobR + 0.8.dp.toPx(), center = Offset(botKnobX, botY))
        drawCircle(tint, radius = knobR, center = Offset(botKnobX, botY), style = Stroke(width = stroke))
    }
}

/**
 * 3A: Minimalist Picture-in-Picture / Floating Pill vector icon representing Minimize.
 * Draws an outer screen frame, a compact pill/box in the bottom-right corner, and a diagonal arrow pointing into it.
 */
@Composable
private fun MinimizePipVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.3.dp.toPx()

        // Outer display frame
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.08f, h * 0.14f),
            size = Size(w * 0.84f, h * 0.72f),
            cornerRadius = CornerRadius(2.4.dp.toPx(), 2.4.dp.toPx()),
            style = Stroke(width = stroke)
        )

        // Inner floating pill in bottom-right corner
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.50f, h * 0.52f),
            size = Size(w * 0.32f, h * 0.24f),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
        )

        // Small diagonal arrow pointing from top-left toward the floating pill
        val aStart = Offset(w * 0.24f, h * 0.30f)
        val aEnd = Offset(w * 0.44f, h * 0.48f)
        drawLine(tint, aStart, aEnd, strokeWidth = stroke * 0.95f, cap = StrokeCap.Round)
        drawLine(tint, Offset(aEnd.x - w * 0.13f, aEnd.y), aEnd, strokeWidth = stroke * 0.95f, cap = StrokeCap.Round)
        drawLine(tint, Offset(aEnd.x, aEnd.y - h * 0.13f), aEnd, strokeWidth = stroke * 0.95f, cap = StrokeCap.Round)
    }
}
