package id.bangsadigital.riosense.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.core.content.ContextCompat
import id.bangsadigital.riosense.MainActivity
import id.bangsadigital.riosense.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.bangsadigital.riosense.data.RioSensePreferences
import id.bangsadigital.riosense.model.DockDisplayMode
import id.bangsadigital.riosense.model.DockPosition
import id.bangsadigital.riosense.model.DockSize
import id.bangsadigital.riosense.model.LAUNCHER_PAGE_APPS
import id.bangsadigital.riosense.model.LAUNCHER_PAGE_HOME
import id.bangsadigital.riosense.model.LauncherSettings
import id.bangsadigital.riosense.model.VehicleTelemetry
import id.bangsadigital.riosense.model.VoiceButtonStyle
import id.bangsadigital.riosense.ui.components.IslandSignals
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import id.bangsadigital.riosense.ui.theme.computeHeadUnitUiScale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lightweight native WindowManager overlay service providing a macOS-inspired Obsidian Dock
 * across all Head Unit apps (Google Maps, Spotify, YouTube, Radio, etc.).
 *
 * Uses pure Android Views (~4-6 MB RAM) rather than a secondary Compose runtime so 6 GB / 8 GB
 * Android Head Units remain completely smooth during background navigation.
 */
class GlobalDockOverlayService : Service() {

    companion object {
        const val ACTION_SYNC_SETTINGS = "id.bangsadigital.riosense.action.SYNC_GLOBAL_DOCK"
        const val EXTRA_DOCK_ENABLED = "dock_enabled"
        const val EXTRA_DOCK_MODE = "dock_mode"
        const val EXTRA_DOCK_POSITION = "dock_position"
        const val EXTRA_DOCK_SIZE = "dock_size"
        const val EXTRA_PINNED_PACKAGES = "pinned_packages"

        private const val CHANNEL_ID = "riosense_global_dock"
        private const val NOTIF_ID = 4041
        private const val AUTO_HIDE_DELAY_MS = 4500L

        fun sync(context: Context, settings: LauncherSettings) {
            val appCtx = context.applicationContext
            // Service also hosts the global Music Island, so it runs whenever overlays are allowed;
            // the dock windows themselves are only built when the dock is enabled.
            if (!Settings.canDrawOverlays(appCtx)) {
                runCatching { appCtx.stopService(Intent(appCtx, GlobalDockOverlayService::class.java)) }
                return
            }
            val intent = Intent(appCtx, GlobalDockOverlayService::class.java).apply {
                action = ACTION_SYNC_SETTINGS
                putExtra(EXTRA_DOCK_ENABLED, settings.dockEnabled)
                putExtra(EXTRA_DOCK_MODE, settings.dockDisplayMode.name)
                putExtra(EXTRA_DOCK_POSITION, settings.dockPosition.name)
                putExtra(EXTRA_DOCK_SIZE, settings.dockSize.name)
                putStringArrayListExtra(EXTRA_PINNED_PACKAGES, ArrayList(settings.pinnedPackages))
            }
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }
        }
    }

    private lateinit var windowManager: WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var dynamicIsland: DynamicIslandOverlay? = null
    private var floatingMicOverlay: FloatingMicOverlay? = null
    private var screenBlackoutOverlay: ScreenBlackoutOverlay? = null

    private var currentSettings = LauncherSettings()
    private var permanentDockView: View? = null
    private var transientDockView: View? = null
    private var collapsedHandleView: View? = null
    private var activeDragGhostView: ImageView? = null
    private val edgeStripViews = mutableMapOf<DockPosition, View>()

    private val autoHideRunnable = Runnable {
        hideTransientDock()
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForegroundNotification()
        dynamicIsland = DynamicIslandOverlay(this, windowManager)
        floatingMicOverlay = FloatingMicOverlay(this, windowManager)
        screenBlackoutOverlay = ScreenBlackoutOverlay(this, windowManager)
        if (IslandSignals.voiceButtonStyle.value == VoiceButtonStyle.TOP_BAR) {
            runCatching {
                val persistedStyle = RioSensePreferences(this)
                    .loadPersistedTelemetryOverrides(VehicleTelemetry())
                    .voiceButtonStyle
                IslandSignals.voiceButtonStyle.value = persistedStyle
            }
        }
        floatingMicJob = serviceScope.launch {
            launch {
                IslandSignals.voiceButtonStyle.collect {
                    syncFloatingMicOverlay()
                }
            }
            launch {
                IslandSignals.voice.collect { state ->
                    floatingMicOverlay?.setListening(state.isListening)
                }
            }
        }
        projectionGuardJob = serviceScope.launch {
            ExternalProjectionGuard.suppressOverlays.collect { suppressed ->
                if (suppressed) {
                    ScreenBlackoutController.turnOn()
                    screenBlackoutOverlay?.detach()
                    clearAllOverlays()
                    dynamicIsland?.detach()
                    floatingMicOverlay?.detach()
                } else if (!ScreenBlackoutController.isScreenOff.value) {
                    rebuildOverlays()
                    dynamicIsland?.attach(islandTopOffsetPx())
                    syncFloatingMicOverlay()
                }
            }
        }
        foregroundGuardJob = serviceScope.launch {
            while (isActive) {
                val fg = if (!RioSenseVisibility.isVisible.value &&
                    ForegroundAppTracker.hasUsageAccess(this@GlobalDockOverlayService)
                ) {
                    withContext(Dispatchers.IO) {
                        ForegroundAppTracker.currentForegroundPackage(this@GlobalDockOverlayService)
                    }
                } else {
                    null
                }
                if (fg != null) {
                    ExternalProjectionGuard.syncFromForeground(fg)
                }
                delay(if (RioSenseVisibility.isVisible.value) 1_200L else 900L)
            }
        }
        blackoutJob = serviceScope.launch {
            ScreenBlackoutController.isScreenOff.collect { off ->
                if (off) {
                    clearAllOverlays()
                    dynamicIsland?.detach()
                    floatingMicOverlay?.detach()
                    screenBlackoutOverlay?.attach()
                } else {
                    screenBlackoutOverlay?.detach()
                    if (!ExternalProjectionGuard.suppressOverlays.value) {
                        rebuildOverlays()
                        dynamicIsland?.attach(islandTopOffsetPx())
                        syncFloatingMicOverlay()
                    }
                }
            }
        }
        visibilityJob = serviceScope.launch {
            combine(
                RioSenseVisibility.isVisible,
                RioSenseDockOverlayGuard.isSuppressed
            ) { vis, sup -> vis to sup }
                .drop(1)
                .collect {
                    if (builtForSettings != null &&
                        currentSettings.dockEnabled &&
                        !ExternalProjectionGuard.suppressOverlays.value &&
                        !ScreenBlackoutController.isScreenOff.value
                    ) {
                        rebuildOverlays()
                        dynamicIsland?.attach(islandTopOffsetPx())
                    }
                }
        }
        // Redraw the dock icons when the user switches icon style or icon pack
        IconStyler.init(this)
        iconStyleJob = serviceScope.launch {
            combine(IconStyler.style, IconStyler.iconPack) { style, pack -> style to pack }
                .drop(1)
                .collect {
                    if (builtForSettings != null) rebuildOverlays()
                }
        }
    }

    private val serviceScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)
    private var iconStyleJob: kotlinx.coroutines.Job? = null
    private var floatingMicJob: kotlinx.coroutines.Job? = null
    private var projectionGuardJob: kotlinx.coroutines.Job? = null
    private var foregroundGuardJob: kotlinx.coroutines.Job? = null
    private var blackoutJob: kotlinx.coroutines.Job? = null
    private var visibilityJob: kotlinx.coroutines.Job? = null

    private fun syncFloatingMicOverlay() {
        val shouldShow = !ExternalProjectionGuard.suppressOverlays.value &&
            !ScreenBlackoutController.isScreenOff.value &&
            IslandSignals.voiceButtonStyle.value == VoiceButtonStyle.FLOATING &&
            Settings.canDrawOverlays(this)
        if (shouldShow) {
            floatingMicOverlay?.attach()
        } else {
            floatingMicOverlay?.detach()
        }
    }

    private fun scaledDensity(): Float = resources.displayMetrics.density * computeHeadUnitUiScale(this)

    /** Keeps the island clear of a top dock (full clearance when expanded, compact clearance when collapsed). */
    private fun islandTopOffsetPx(): Int {
        val density = scaledDensity()
        val dockOnTop = currentSettings.dockEnabled &&
            currentSettings.dockDisplayMode == DockDisplayMode.ALWAYS_VISIBLE &&
            currentSettings.dockPosition == DockPosition.TOP
        val offsetDp = when {
            !dockOnTop -> 8
            RioSenseVisibility.isVisible.value || transientDockView != null -> 92
            else -> 22
        }
        return (offsetDp * density).roundToInt()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val safeIntent = intent
        if (safeIntent != null && (safeIntent.action == ACTION_SYNC_SETTINGS || safeIntent.extras != null)) {
            val enabled = safeIntent.getBooleanExtra(EXTRA_DOCK_ENABLED, true)
            val modeName = safeIntent.getStringExtra(EXTRA_DOCK_MODE)
            val posName = safeIntent.getStringExtra(EXTRA_DOCK_POSITION)
            val sizeName = safeIntent.getStringExtra(EXTRA_DOCK_SIZE)
            val pinned = safeIntent.getStringArrayListExtra(EXTRA_PINNED_PACKAGES)

            val parsedMode = runCatching {
                DockDisplayMode.valueOf(modeName ?: currentSettings.dockDisplayMode.name)
            }.getOrDefault(currentSettings.dockDisplayMode)

            val parsedPos = runCatching {
                DockPosition.valueOf(posName ?: currentSettings.dockPosition.name)
            }.getOrDefault(currentSettings.dockPosition)

            val parsedSize = runCatching {
                DockSize.valueOf(sizeName ?: currentSettings.dockSize.name)
            }.getOrDefault(currentSettings.dockSize)

            val newSettings = LauncherSettings(
                dockEnabled = enabled,
                dockDisplayMode = parsedMode,
                dockPosition = parsedPos,
                dockSize = parsedSize,
                pinnedPackages = (pinned ?: currentSettings.pinnedPackages).take(LauncherSettings.MAX_PINNED_APPS)
            )
            // RioSense syncs on every resume (e.g. after tapping the dock's Home / All Apps). Rebuilding the
            // windows each time made the dock flicker, so only rebuild when something actually changed.
            val rioVisible = RioSenseVisibility.isVisible.value
            val dockHidden = isDockTemporarilyHidden()
            val unchanged = newSettings == builtForSettings &&
                (newSettings.dockDisplayMode != DockDisplayMode.ALWAYS_VISIBLE || builtForRioSenseVisible == rioVisible) &&
                builtForDockHidden == dockHidden &&
                hasLiveDockWindows()
            currentSettings = newSettings
            if (!unchanged) rebuildOverlays()
        }

        if (ExternalProjectionGuard.suppressOverlays.value || ScreenBlackoutController.isScreenOff.value) {
            clearAllOverlays()
            dynamicIsland?.detach()
            floatingMicOverlay?.detach()
            if (ScreenBlackoutController.isScreenOff.value && !ExternalProjectionGuard.suppressOverlays.value) {
                screenBlackoutOverlay?.attach()
            }
            return START_STICKY
        }

        dynamicIsland?.attach(islandTopOffsetPx())
        syncFloatingMicOverlay()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        floatingMicOverlay?.repositionForDisplay()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(autoHideRunnable)
        clearAllOverlays()
        dynamicIsland?.detach()
        dynamicIsland = null
        floatingMicJob?.cancel()
        floatingMicJob = null
        projectionGuardJob?.cancel()
        projectionGuardJob = null
        foregroundGuardJob?.cancel()
        foregroundGuardJob = null
        blackoutJob?.cancel()
        blackoutJob = null
        visibilityJob?.cancel()
        visibilityJob = null
        screenBlackoutOverlay?.detach()
        screenBlackoutOverlay = null
        floatingMicOverlay?.detach()
        floatingMicOverlay = null
        iconStyleJob?.cancel()
        super.onDestroy()
    }

    private fun startForegroundNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "RioSense Global Dock",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            nm.createNotificationChannel(channel)
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_LAUNCHER_PAGE, LAUNCHER_PAGE_HOME)
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("RioSense Global Dock")
            .setContentText("Quick access bar active")
            .setSmallIcon(R.drawable.ic_kia_modern)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            }.onFailure {
                runCatching { startForeground(NOTIF_ID, notification) }
            }
        } else {
            runCatching { startForeground(NOTIF_ID, notification) }
        }
    }

    private fun detachCollapsedEdgeHandle() {
        collapsedHandleView?.let { v ->
            runCatching { windowManager.removeViewImmediate(v) }
        }
        collapsedHandleView = null
    }

    private fun clearAllOverlays() {
        activeDragGhostView?.let { g ->
            runCatching { windowManager.removeViewImmediate(g) }
        }
        activeDragGhostView = null

        permanentDockView?.let { v ->
            runCatching { windowManager.removeViewImmediate(v) }
        }
        permanentDockView = null

        transientDockView?.let { v ->
            runCatching { windowManager.removeViewImmediate(v) }
        }
        transientDockView = null

        detachCollapsedEdgeHandle()

        edgeStripViews.values.forEach { v ->
            runCatching { windowManager.removeViewImmediate(v) }
        }
        edgeStripViews.clear()
    }

    /** Settings the current dock windows were built for (null = not built yet). */
    private var builtForSettings: LauncherSettings? = null
    private var builtForRioSenseVisible: Boolean? = null
    private var builtForDockHidden: Boolean? = null

    private fun isDockTemporarilyHidden(): Boolean =
        RioSenseVisibility.isVisible.value && RioSenseDockOverlayGuard.isSuppressed.value

    /** True when the dock windows for [currentSettings] are on screen (or none are needed). */
    private fun hasLiveDockWindows(): Boolean = when {
        !currentSettings.dockEnabled -> true
        isDockTemporarilyHidden() ->
            permanentDockView == null && collapsedHandleView == null && transientDockView == null && edgeStripViews.isEmpty()
        currentSettings.dockDisplayMode == DockDisplayMode.ALWAYS_VISIBLE -> {
            if (RioSenseVisibility.isVisible.value) {
                permanentDockView != null
            } else {
                collapsedHandleView != null || transientDockView != null
            }
        }
        else -> edgeStripViews.isNotEmpty()
    }

    private fun rebuildOverlays() {
        mainHandler.removeCallbacks(autoHideRunnable)
        clearAllOverlays()
        builtForSettings = currentSettings
        builtForRioSenseVisible = RioSenseVisibility.isVisible.value
        builtForDockHidden = isDockTemporarilyHidden()

        if (ExternalProjectionGuard.suppressOverlays.value ||
            ScreenBlackoutController.isScreenOff.value ||
            !currentSettings.dockEnabled ||
            !Settings.canDrawOverlays(this) ||
            isDockTemporarilyHidden()
        ) return

        when (currentSettings.dockDisplayMode) {
            DockDisplayMode.ALWAYS_VISIBLE -> {
                if (RioSenseVisibility.isVisible.value) {
                    val view = buildDockPillView(currentSettings.dockPosition, autoHideOnAction = false)
                    val params = createDockLayoutParams(currentSettings.dockPosition, watchOutsideTouch = false)
                    runCatching {
                        windowManager.addView(view, params)
                        permanentDockView = view
                    }
                } else {
                    attachCollapsedEdgeHandle(currentSettings.dockPosition)
                }
            }
            DockDisplayMode.AUTO_HIDE_SWIPE -> {
                DockPosition.entries.forEach { edge ->
                    attachEdgeSwipeTrigger(edge)
                }
            }
        }
    }

    private fun attachCollapsedEdgeHandle(edge: DockPosition) {
        detachCollapsedEdgeHandle()
        val isHorizontal = edge == DockPosition.BOTTOM || edge == DockPosition.TOP
        val density = scaledDensity()

        val container = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }

        val capsule = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 6f * density
                setColor(0xCC0E1016.toInt())
                setStroke(dp(1), 0x444A5160)
            }
        }
        val capsuleLp = FrameLayout.LayoutParams(
            dp(if (isHorizontal) 54 else 11),
            dp(if (isHorizontal) 11 else 54)
        ).apply {
            gravity = when (edge) {
                DockPosition.BOTTOM -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                DockPosition.TOP -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
                DockPosition.LEFT -> Gravity.START or Gravity.CENTER_VERTICAL
                DockPosition.RIGHT -> Gravity.END or Gravity.CENTER_VERTICAL
            }
            when (edge) {
                DockPosition.BOTTOM -> bottomMargin = dp(3)
                DockPosition.TOP -> topMargin = dp(3)
                DockPosition.LEFT -> marginStart = dp(3)
                DockPosition.RIGHT -> marginEnd = dp(3)
            }
        }

        val gripBar = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 1.5f * density
                setColor(0xCCB8C0CC.toInt())
            }
        }
        val gripLp = FrameLayout.LayoutParams(
            dp(if (isHorizontal) 28 else 3),
            dp(if (isHorizontal) 3 else 28),
            Gravity.CENTER
        )
        capsule.addView(gripBar, gripLp)
        container.addView(capsule, capsuleLp)

        var downX = 0f
        var downY = 0f
        var triggered = false
        val swipeThresholdPx = dp(16).toFloat()

        fun expandFromHandle() {
            triggered = true
            capsule.alpha = 1f
            container.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            showTransientDock(edge)
        }

        container.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    triggered = false
                    capsule.alpha = 0.7f
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!triggered) {
                        val dx = event.rawX - downX
                        val dy = event.rawY - downY
                        val swipedIn = when (edge) {
                            DockPosition.BOTTOM -> dy <= -swipeThresholdPx
                            DockPosition.TOP -> dy >= swipeThresholdPx
                            DockPosition.LEFT -> dx >= swipeThresholdPx
                            DockPosition.RIGHT -> dx <= -swipeThresholdPx
                        }
                        if (swipedIn) {
                            expandFromHandle()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    capsule.alpha = 1f
                    if (!triggered) {
                        val totalMove = abs(event.rawX - downX) + abs(event.rawY - downY)
                        if (totalMove < dp(16)) {
                            expandFromHandle()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    capsule.alpha = 1f
                    false
                }
                else -> false
            }
        }

        val params = WindowManager.LayoutParams(
            dp(if (isHorizontal) 76 else 22),
            dp(if (isHorizontal) 22 else 76),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = when (edge) {
                DockPosition.BOTTOM -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                DockPosition.TOP -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
                DockPosition.LEFT -> Gravity.START or Gravity.CENTER_VERTICAL
                DockPosition.RIGHT -> Gravity.END or Gravity.CENTER_VERTICAL
            }
        }

        runCatching {
            windowManager.addView(container, params)
            collapsedHandleView = container
            container.alpha = 0f
            container.animate()
                .alpha(1f)
                .setDuration(140L)
                .start()
        }
    }

    private fun attachEdgeSwipeTrigger(edge: DockPosition) {
        val stripContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }

        var downX = 0f
        var downY = 0f
        var triggered = false
        val swipeThresholdPx = dp(18).toFloat()

        stripContainer.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    triggered = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!triggered) {
                        val dx = event.rawX - downX
                        val dy = event.rawY - downY
                        val swipedIn = when (edge) {
                            DockPosition.BOTTOM -> dy <= -swipeThresholdPx
                            DockPosition.TOP -> dy >= swipeThresholdPx
                            DockPosition.LEFT -> dx >= swipeThresholdPx
                            DockPosition.RIGHT -> dx <= -swipeThresholdPx
                        }
                        if (swipedIn) {
                            triggered = true
                            showTransientDock(edge)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!triggered) {
                        val totalMove = abs(event.rawX - downX) + abs(event.rawY - downY)
                        if (totalMove < dp(12)) {
                            showTransientDock(edge)
                        }
                    }
                    true
                }
                else -> false
            }
        }

        val params = WindowManager.LayoutParams(
            when (edge) {
                DockPosition.BOTTOM -> dp(180)
                DockPosition.TOP -> dp(140)
                DockPosition.LEFT, DockPosition.RIGHT -> dp(16)
            },
            when (edge) {
                DockPosition.BOTTOM -> dp(16)
                DockPosition.TOP -> dp(14)
                DockPosition.LEFT, DockPosition.RIGHT -> dp(140)
            },
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = when (edge) {
                DockPosition.BOTTOM -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                DockPosition.TOP -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
                DockPosition.LEFT -> Gravity.START or Gravity.CENTER_VERTICAL
                DockPosition.RIGHT -> Gravity.END or Gravity.CENTER_VERTICAL
            }
        }

        runCatching {
            windowManager.addView(stripContainer, params)
            edgeStripViews[edge] = stripContainer
        }
    }

    private fun showTransientDock(edge: DockPosition) {
        mainHandler.removeCallbacks(autoHideRunnable)
        detachCollapsedEdgeHandle()
        transientDockView?.let { old ->
            runCatching { windowManager.removeViewImmediate(old) }
        }
        transientDockView = null

        val dockView = buildDockPillView(edge, autoHideOnAction = true).apply {
            alpha = 0f
            val slideDist = dp(24).toFloat()
            when (edge) {
                DockPosition.BOTTOM -> translationY = slideDist
                DockPosition.TOP -> translationY = -slideDist
                DockPosition.LEFT -> translationX = -slideDist
                DockPosition.RIGHT -> translationX = slideDist
            }
        }

        val params = createDockLayoutParams(edge, watchOutsideTouch = true)
        dockView.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                hideTransientDock()
                true
            } else {
                armAutoHideTimer()
                false
            }
        }

        runCatching {
            windowManager.addView(dockView, params)
            transientDockView = dockView
            if (edge == DockPosition.TOP) {
                dynamicIsland?.attach(islandTopOffsetPx())
            }
            dockView.animate()
                .alpha(1f)
                .translationX(0f)
                .translationY(0f)
                .setDuration(180L)
                .setInterpolator(DecelerateInterpolator())
                .start()
            armAutoHideTimer()
        }
    }

    private fun hideTransientDock() {
        mainHandler.removeCallbacks(autoHideRunnable)
        transientDockView?.let { v ->
            runCatching { windowManager.removeViewImmediate(v) }
        }
        transientDockView = null
        val shouldRestoreHandle = currentSettings.dockEnabled &&
            currentSettings.dockDisplayMode == DockDisplayMode.ALWAYS_VISIBLE &&
            !RioSenseVisibility.isVisible.value &&
            !ExternalProjectionGuard.suppressOverlays.value &&
            !ScreenBlackoutController.isScreenOff.value &&
            Settings.canDrawOverlays(this)
        if (shouldRestoreHandle && collapsedHandleView == null) {
            attachCollapsedEdgeHandle(currentSettings.dockPosition)
        }
        if (currentSettings.dockPosition == DockPosition.TOP) {
            dynamicIsland?.attach(islandTopOffsetPx())
        }
    }

    private fun armAutoHideTimer() {
        mainHandler.removeCallbacks(autoHideRunnable)
        mainHandler.postDelayed(autoHideRunnable, AUTO_HIDE_DELAY_MS)
    }

    private fun createDockLayoutParams(
        position: DockPosition,
        watchOutsideTouch: Boolean
    ): WindowManager.LayoutParams {
        val marginPx = dp(6)
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        if (watchOutsideTouch) {
            flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        }

        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = when (position) {
                DockPosition.BOTTOM -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                DockPosition.TOP -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
                DockPosition.LEFT -> Gravity.START or Gravity.CENTER_VERTICAL
                DockPosition.RIGHT -> Gravity.END or Gravity.CENTER_VERTICAL
            }
            when (position) {
                DockPosition.BOTTOM, DockPosition.TOP -> y = marginPx
                DockPosition.LEFT, DockPosition.RIGHT -> x = marginPx
            }
        }
    }

    private fun buildDockPillView(position: DockPosition, autoHideOnAction: Boolean): View {
        val isHorizontal = position == DockPosition.BOTTOM || position == DockPosition.TOP
        val density = scaledDensity()
        val dockSize = currentSettings.dockSize

        val containerBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dockSize.pillCornerDp * density
            setColor(0xEB0E1016.toInt())
            setStroke(dp(1), 0x444A5160)
        }

        val outerRow = LinearLayout(this).apply {
            orientation = if (isHorizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = containerBg
            elevation = 10f * density
            setPadding(
                dp(if (isHorizontal) dockSize.pillMainPadDp else dockSize.pillCrossPadDp),
                dp(if (isHorizontal) dockSize.pillCrossPadDp else dockSize.pillMainPadDp),
                dp(if (isHorizontal) dockSize.pillMainPadDp else dockSize.pillCrossPadDp),
                dp(if (isHorizontal) dockSize.pillCrossPadDp else dockSize.pillMainPadDp)
            )
        }

        val homePadDp = ((dockSize.tileDp - dockSize.homeGlyphDp) / 2).coerceAtLeast(5)
        val drawerPadDp = ((dockSize.tileDp - dockSize.drawerGlyphDp) / 2).coerceAtLeast(5)

        // 1. Fixed RioSense Home Button (always visible)
        outerRow.addView(
            createDockIconButton(
                bitmap = createHomeVectorBitmap(dp(dockSize.homeGlyphDp + 4)),
                contentPaddingPx = dp(homePadDp),
                dockSize = dockSize,
                isHorizontal = isHorizontal,
                isLast = false
            ) {
                openRioSensePage(LAUNCHER_PAGE_HOME)
                if (autoHideOnAction) hideTransientDock()
            }
        )

        // 2. Fixed App Drawer Button (always visible; filter out uninstalled packages)
        val pinned = currentSettings.pinnedPackages
            .filter { pkg -> InstalledAppsRepository.isAppInstalled(this, pkg) }
            .take(LauncherSettings.MAX_PINNED_APPS)
        outerRow.addView(
            createDockIconButton(
                bitmap = createDrawerGridBitmap(dp(dockSize.drawerGlyphDp + 4)),
                contentPaddingPx = dp(drawerPadDp),
                dockSize = dockSize,
                isHorizontal = isHorizontal,
                isLast = false
            ) {
                openRioSensePage(LAUNCHER_PAGE_APPS)
                if (autoHideOnAction) hideTransientDock()
            }
        )

        // 3. Fixed Recent Apps Switcher Button (triggers native Android Recents via AccessibilityService)
        outerRow.addView(
            createDockIconButton(
                bitmap = createRecentsVectorBitmap(dp(dockSize.drawerGlyphDp + 4)),
                contentPaddingPx = dp(drawerPadDp),
                dockSize = dockSize,
                isHorizontal = isHorizontal,
                isLast = true
            ) {
                if (!RioSenseSystemActionService.openRecents()) {
                    val isId = IslandSignals.language.value == AppLanguage.ID
                    Toast.makeText(
                        this,
                        if (isId) {
                            "Aktifkan RioSense System Actions di Aksesibilitas untuk Recent Apps"
                        } else {
                            "Enable RioSense System Actions in Accessibility for Recent Apps"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                    RioSenseSystemActionService.openAccessibilitySettings(this)
                }
                if (autoHideOnAction) hideTransientDock()
            }
        )

        if (pinned.isNotEmpty()) {
            // Fixed Subtle Obsidian Hairline Separator
            val divider = View(this).apply {
                setBackgroundColor(0x44858D9D)
            }
            val divLenPx = dp(dockSize.dividerLengthDp)
            val divSpacePx = dp(dockSize.itemSpacingDp)
            val divParams = if (isHorizontal) {
                LinearLayout.LayoutParams(dp(1), divLenPx).apply {
                    marginStart = divSpacePx
                    marginEnd = divSpacePx
                }
            } else {
                LinearLayout.LayoutParams(divLenPx, dp(1)).apply {
                    topMargin = divSpacePx
                    bottomMargin = divSpacePx
                }
            }
            outerRow.addView(divider, divParams)

            // 3. Independently Scrollable Pinned Apps Container ONLY (drag outside dock to unpin)
            val pinnedStrip = LinearLayout(this).apply {
                orientation = if (isHorizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
            }
            pinned.forEachIndexed { idx, pkg ->
                // Never load / restyle icons on the main thread (it is shared with RioSense's UI: doing it here
                // froze dragging-to-pin long enough for an ANR). Use the cached icon or a placeholder, then
                // fill the real icon in from a background thread.
                val cachedBmp = InstalledAppsRepository.peekAppIconBitmap(this, pkg, 128)
                val bmp = cachedBmp ?: createFallbackAppBitmap(dp(dockSize.homeGlyphDp + 4))
                val iconView = createDockIconButton(
                    bitmap = bmp,
                    contentPaddingPx = dp(dockSize.iconInnerPadDp),
                    dockSize = dockSize,
                    isHorizontal = isHorizontal,
                    isLast = idx == pinned.lastIndex
                ) {
                    InstalledAppsRepository.launchApp(this, pkg)
                    if (autoHideOnAction) hideTransientDock()
                }
                attachDockIconDrag(
                    iconView = iconView,
                    dockContainer = outerRow,
                    pinnedStrip = pinnedStrip,
                    dockSize = dockSize,
                    isHorizontal = isHorizontal,
                    originIdx = idx,
                    bitmap = bmp,
                    packageName = pkg,
                    visiblePinned = pinned,
                    autoHideOnAction = autoHideOnAction
                )
                pinnedStrip.addView(iconView)
                if (cachedBmp == null) {
                    serviceScope.launch {
                        val loaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            InstalledAppsRepository.getAppIconBitmap(this@GlobalDockOverlayService, pkg, 128)
                        }
                        if (loaded != null && iconView.isAttachedToWindow) iconView.setImageBitmap(loaded)
                    }
                }
            }

            if (isHorizontal) {
                val maxW = if (dockSize == DockSize.LARGE) 520 else 440
                val maxPinnedWidthPx = minOf(dp(maxW), (resources.displayMetrics.widthPixels * 0.64f).roundToInt())
                val scroller = MaxSizeHorizontalScrollView(this, maxPinnedWidthPx).apply {
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = View.OVER_SCROLL_NEVER
                    addView(
                        pinnedStrip,
                        ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    )
                }
                outerRow.addView(
                    scroller,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                )
            } else {
                val maxH = if (dockSize == DockSize.LARGE) 360 else 300
                val maxPinnedHeightPx = minOf(dp(maxH), (resources.displayMetrics.heightPixels * 0.62f).roundToInt())
                val scroller = MaxSizeScrollView(this, maxPinnedHeightPx).apply {
                    isVerticalScrollBarEnabled = false
                    overScrollMode = View.OVER_SCROLL_NEVER
                    addView(
                        pinnedStrip,
                        ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    )
                }
                outerRow.addView(
                    scroller,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                )
            }
        }

        return outerRow
    }

    private fun attachDockIconDrag(
        iconView: ImageView,
        dockContainer: LinearLayout,
        pinnedStrip: LinearLayout,
        dockSize: DockSize,
        isHorizontal: Boolean,
        originIdx: Int,
        bitmap: Bitmap,
        packageName: String,
        visiblePinned: List<String>,
        autoHideOnAction: Boolean
    ) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        val detachPadPx = dp(14)
        val ghostSizePx = dp(dockSize.tileDp + 4)
        val liftPx = dp(12)

        var downRawX = 0f
        var downRawY = 0f
        var lastRawX = 0f
        var lastRawY = 0f
        var isDragging = false
        var handedToScroll = false
        var ghostParams: WindowManager.LayoutParams? = null
        var initialAxisCenters = FloatArray(0)
        var currentVisualIdx = originIdx
        val dockScreenRect = Rect()

        fun refreshStripMargins() {
            val count = pinnedStrip.childCount
            val spacingPx = dp(dockSize.itemSpacingDp)
            for (i in 0 until count) {
                val child = pinnedStrip.getChildAt(i)
                val lp = child.layoutParams as? LinearLayout.LayoutParams ?: continue
                val trailing = if (i < count - 1) spacingPx else 0
                if (isHorizontal) {
                    if (lp.marginEnd != trailing) {
                        lp.marginEnd = trailing
                        child.layoutParams = lp
                    }
                } else {
                    if (lp.bottomMargin != trailing) {
                        lp.bottomMargin = trailing
                        child.layoutParams = lp
                    }
                }
            }
        }

        fun removeGhost() {
            activeDragGhostView?.let { g ->
                runCatching { windowManager.removeViewImmediate(g) }
            }
            activeDragGhostView = null
            ghostParams = null
            iconView.alpha = 1f
            dockContainer.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
        }

        fun isOutsideDock(rawX: Float, rawY: Float): Boolean {
            val loc = IntArray(2)
            dockContainer.getLocationOnScreen(loc)
            dockScreenRect.set(
                loc[0] - detachPadPx,
                loc[1] - detachPadPx,
                loc[0] + dockContainer.width + detachPadPx,
                loc[1] + dockContainer.height + detachPadPx
            )
            return !dockScreenRect.contains(rawX.roundToInt(), rawY.roundToInt())
        }

        val longPressRunnable = Runnable {
            isDragging = true
            iconView.isPressed = false
            iconView.parent?.requestDisallowInterceptTouchEvent(true)
            iconView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            iconView.alpha = 0.16f

            // Snapshot initial centers along dock axis for stable reorder hit-testing
            val childCount = pinnedStrip.childCount
            initialAxisCenters = FloatArray(childCount)
            val childLoc = IntArray(2)
            for (i in 0 until childCount) {
                val child = pinnedStrip.getChildAt(i)
                child.getLocationOnScreen(childLoc)
                initialAxisCenters[i] = if (isHorizontal) {
                    childLoc[0] + child.width / 2f
                } else {
                    childLoc[1] + child.height / 2f
                }
            }
            currentVisualIdx = pinnedStrip.indexOfChild(iconView).takeIf { it >= 0 } ?: originIdx

            val ghostBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dockSize.tileCornerDp * scaledDensity()
                setColor(0xD9161B26.toInt())
            }
            val ghost = ImageView(this).apply {
                setImageDrawable(iconView.drawable?.constantState?.newDrawable() ?: android.graphics.drawable.BitmapDrawable(resources, bitmap))
                scaleType = ImageView.ScaleType.FIT_CENTER
                background = ghostBg
                setPadding(dp(4), dp(4), dp(4), dp(4))
                elevation = 14f * scaledDensity()
                scaleX = 1.16f
                scaleY = 1.16f
            }
            val lp = WindowManager.LayoutParams(
                ghostSizePx,
                ghostSizePx,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (lastRawX - ghostSizePx / 2f).roundToInt()
                y = (lastRawY - ghostSizePx / 2f - liftPx).roundToInt()
            }
            runCatching {
                windowManager.addView(ghost, lp)
                activeDragGhostView = ghost
                ghostParams = lp
            }
        }

        iconView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    lastRawX = downRawX
                    lastRawY = downRawY
                    isDragging = false
                    handedToScroll = false
                    iconView.isPressed = true
                    mainHandler.removeCallbacks(longPressRunnable)
                    mainHandler.postDelayed(longPressRunnable, 320L)
                    if (autoHideOnAction) armAutoHideTimer()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    if (!isDragging) {
                        if (abs(lastRawX - downRawX) > touchSlop || abs(lastRawY - downRawY) > touchSlop) {
                            handedToScroll = true
                            iconView.isPressed = false
                            mainHandler.removeCallbacks(longPressRunnable)
                        }
                        false
                    } else {
                        if (autoHideOnAction) armAutoHideTimer()
                        val lp = ghostParams
                        val ghost = activeDragGhostView
                        if (lp != null && ghost != null) {
                            lp.x = (lastRawX - ghostSizePx / 2f).roundToInt()
                            lp.y = (lastRawY - ghostSizePx / 2f - liftPx).roundToInt()
                            runCatching { windowManager.updateViewLayout(ghost, lp) }
                            val outside = isOutsideDock(lastRawX, lastRawY)
                            ghost.scaleX = if (outside) 0.88f else 1.16f
                            ghost.scaleY = if (outside) 0.88f else 1.16f
                            ghost.alpha = if (outside) 0.78f else 1f
                            val dockScale = if (outside) 0.96f else 1f
                            dockContainer.scaleX = dockScale
                            dockContainer.scaleY = dockScale

                            if (!outside && initialAxisCenters.isNotEmpty()) {
                                val axisPos = if (isHorizontal) lastRawX else lastRawY
                                var targetIdx = 0
                                for (i in initialAxisCenters.indices) {
                                    if (i != originIdx && initialAxisCenters[i] < axisPos) {
                                        targetIdx++
                                    }
                                }
                                val clampedTarget = targetIdx.coerceIn(0, (pinnedStrip.childCount - 1).coerceAtLeast(0))
                                if (clampedTarget != currentVisualIdx) {
                                    pinnedStrip.removeView(iconView)
                                    pinnedStrip.addView(iconView, clampedTarget)
                                    refreshStripMargins()
                                    currentVisualIdx = clampedTarget
                                    iconView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                            }
                        }
                        true
                    }
                }
                MotionEvent.ACTION_UP -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    iconView.isPressed = false
                    if (isDragging) {
                        val droppedOutside = isOutsideDock(event.rawX, event.rawY)
                        val finalIdx = currentVisualIdx
                        removeGhost()
                        isDragging = false
                        if (droppedOutside) {
                            iconView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            val updatedPinned = currentSettings.pinnedPackages.filterNot { it == packageName }
                            currentSettings = currentSettings.copy(pinnedPackages = updatedPinned)
                            RioSensePreferences(this).savePinnedPackagesOnly(updatedPinned)
                            if (autoHideOnAction) {
                                hideTransientDock()
                            } else {
                                rebuildOverlays()
                            }
                        } else if (finalIdx != originIdx && finalIdx in visiblePinned.indices) {
                            val targetPkgAtSlot = visiblePinned[finalIdx]
                            val mutableAll = currentSettings.pinnedPackages.toMutableList()
                            val fromAll = mutableAll.indexOf(packageName)
                            val toAll = mutableAll.indexOf(targetPkgAtSlot)
                            if (fromAll >= 0 && toAll >= 0 && fromAll != toAll) {
                                mutableAll.removeAt(fromAll)
                                mutableAll.add(toAll.coerceIn(0, mutableAll.size), packageName)
                                currentSettings = currentSettings.copy(pinnedPackages = mutableAll)
                                RioSensePreferences(this).savePinnedPackagesOnly(mutableAll)
                            }
                            if (!autoHideOnAction) {
                                rebuildOverlays()
                            }
                        }
                        true
                    } else {
                        if (!handedToScroll) {
                            iconView.performClick()
                        }
                        true
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    iconView.isPressed = false
                    handedToScroll = true
                    if (isDragging) {
                        removeGhost()
                        isDragging = false
                    }
                    false
                }
                else -> false
            }
        }
    }

    private class MaxSizeHorizontalScrollView(
        context: Context,
        private val maxWidthPx: Int
    ) : HorizontalScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val clampedSpec = MeasureSpec.makeMeasureSpec(maxWidthPx, MeasureSpec.AT_MOST)
            super.onMeasure(clampedSpec, heightMeasureSpec)
        }
    }

    private class MaxSizeScrollView(
        context: Context,
        private val maxHeightPx: Int
    ) : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val clampedSpec = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST)
            super.onMeasure(widthMeasureSpec, clampedSpec)
        }
    }

    private fun createDockIconButton(
        bitmap: Bitmap,
        contentPaddingPx: Int,
        dockSize: DockSize,
        isHorizontal: Boolean,
        isLast: Boolean,
        onClick: () -> Unit
    ): ImageView {
        val density = scaledDensity()
        val tileSizePx = dp(dockSize.tileDp)
        val spacingPx = dp(dockSize.itemSpacingDp)
        val shape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dockSize.tileCornerDp * density
            setColor(0x162C313B)
        }
        val ripple = RippleDrawable(ColorStateList.valueOf(0x38ECEFF4), shape, shape)
        return ImageView(this).apply {
            setImageBitmap(bitmap)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = ripple
            setPadding(contentPaddingPx, contentPaddingPx, contentPaddingPx, contentPaddingPx)
            layoutParams = LinearLayout.LayoutParams(tileSizePx, tileSizePx).apply {
                if (!isLast) {
                    if (isHorizontal) marginEnd = spacingPx else bottomMargin = spacingPx
                }
            }
            setOnClickListener { onClick() }
        }
    }

    private fun openRioSensePage(page: Int) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_LAUNCHER_PAGE, page)
        }
        runCatching { startActivity(intent) }
    }

    private fun createHomeVectorBitmap(sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFECEFF4.toInt()
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.085f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val w = sizePx.toFloat()
        val h = sizePx.toFloat()
        val path = Path().apply {
            moveTo(w * 0.16f, h * 0.48f)
            lineTo(w * 0.50f, h * 0.18f)
            lineTo(w * 0.84f, h * 0.48f)
            moveTo(w * 0.25f, h * 0.44f)
            lineTo(w * 0.25f, h * 0.82f)
            lineTo(w * 0.75f, h * 0.82f)
            lineTo(w * 0.75f, h * 0.44f)
        }
        canvas.drawPath(path, paint)
        return bmp
    }

    private fun createDrawerGridBitmap(sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFB8C0CC.toInt()
            style = Paint.Style.FILL
        }
        val cell = sizePx * 0.18f
        val r = sizePx * 0.05f
        val coords = floatArrayOf(0.20f, 0.50f, 0.80f)
        for (ry in coords) {
            for (rx in coords) {
                val cx = sizePx * rx
                val cy = sizePx * ry
                val rect = RectF(cx - cell * 0.5f, cy - cell * 0.5f, cx + cell * 0.5f, cy + cell * 0.5f)
                canvas.drawRoundRect(rect, r, r, paint)
            }
        }
        return bmp
    }

    private fun createRecentsVectorBitmap(sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val w = sizePx.toFloat()
        val h = sizePx.toFloat()
        val stroke = w * 0.085f
        val frontPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFB8C0CC.toInt()
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val backPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99B8C0CC.toInt()
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawRoundRect(
            RectF(w * 0.16f, h * 0.30f, w * 0.68f, h * 0.82f),
            w * 0.11f,
            h * 0.11f,
            frontPaint
        )
        val backCard = Path().apply {
            moveTo(w * 0.34f, h * 0.18f)
            lineTo(w * 0.72f, h * 0.18f)
            quadTo(w * 0.84f, h * 0.18f, w * 0.84f, h * 0.30f)
            lineTo(w * 0.84f, h * 0.66f)
        }
        canvas.drawPath(backCard, backPaint)
        return bmp
    }

    private fun createFallbackAppBitmap(sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF63B3ED.toInt()
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.09f
        }
        val m = sizePx * 0.2f
        canvas.drawRoundRect(RectF(m, m, sizePx - m, sizePx - m), m * 0.6f, m * 0.6f, paint)
        return bmp
    }

    private fun dp(value: Int): Int = (value * scaledDensity()).roundToInt()
}
