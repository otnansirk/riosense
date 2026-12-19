package id.bangsadigital.riosense

import android.Manifest
import android.app.PictureInPictureParams
import id.bangsadigital.riosense.voice.VoiceDebugLog
import id.bangsadigital.riosense.data.OfflinePoiDatabase
import id.bangsadigital.riosense.voice.WakeEvent
import id.bangsadigital.riosense.voice.WakeWordSignals
import id.bangsadigital.riosense.voice.WakeWordVerifier
import id.bangsadigital.riosense.voice.WakeWordService
import id.bangsadigital.riosense.audio.VoiceLanguageMode
import id.bangsadigital.riosense.audio.VoiceReplyPolicy
import id.bangsadigital.riosense.audio.VoiceReplyEngine
import id.bangsadigital.riosense.ui.components.BrandSplashOverlay
import id.bangsadigital.riosense.ui.components.PermissionGuideDialog
import id.bangsadigital.riosense.ui.components.SplashPolicy
import id.bangsadigital.riosense.ui.components.SystemPermissionGuide
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.res.Configuration
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.media.AudioAttributes
import android.media.SoundPool
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.UserManager
import android.provider.Settings
import android.util.Rational
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import id.bangsadigital.riosense.audio.HeadUnitVolumeController
import id.bangsadigital.riosense.audio.VoiceReminderEngine
import id.bangsadigital.riosense.data.AppUpdateManager
import id.bangsadigital.riosense.data.LiveMapNavigationEngine
import id.bangsadigital.riosense.data.NavSearchPlace
import id.bangsadigital.riosense.data.RioSenseCacheManager
import id.bangsadigital.riosense.data.TripGpsTracker
import id.bangsadigital.riosense.data.TripTrackingService
import id.bangsadigital.riosense.data.VehicleRepository
import id.bangsadigital.riosense.model.HomeStageBackdropMode
import id.bangsadigital.riosense.launcher.ExternalProjectionGuard
import id.bangsadigital.riosense.launcher.GlobalDockOverlayService
import id.bangsadigital.riosense.launcher.InstalledAppsRepository
import id.bangsadigital.riosense.launcher.RioSenseVisibility
import id.bangsadigital.riosense.launcher.ScreenBlackoutController
import id.bangsadigital.riosense.ui.components.IslandSignals
import id.bangsadigital.riosense.data.DeviceStatusWatcher
import id.bangsadigital.riosense.data.BackgroundAppTrimmer
import id.bangsadigital.riosense.launcher.MediaSessionBridge
import id.bangsadigital.riosense.launcher.RioSenseAppWidgetController
import id.bangsadigital.riosense.launcher.WeatherRepository
import id.bangsadigital.riosense.ui.RioSenseDashboardScreen
import id.bangsadigital.riosense.ui.components.ControlsTab
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import id.bangsadigital.riosense.ui.i18n.LocalAppLanguage
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import id.bangsadigital.riosense.ui.theme.RioSenseObsidianTheme
import id.bangsadigital.riosense.ui.theme.rememberHeadUnitScaledDensity
import id.bangsadigital.riosense.usb.UsbHardwareManager
import id.bangsadigital.riosense.usb.UsbHardwarePolicy
import id.bangsadigital.riosense.voice.SemanticNluEngine
import id.bangsadigital.riosense.voice.VoiceActionExecutor
import id.bangsadigital.riosense.voice.VoiceCommand
import id.bangsadigital.riosense.voice.VoiceCommandController
import id.bangsadigital.riosense.voice.VoiceCommandParser
import id.bangsadigital.riosense.voice.VoiceFeedbackCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface VoiceDashboardNavigation {
    data class OpenControls(val tab: ControlsTab?, val token: Long) : VoiceDashboardNavigation
    data class CloseMenus(val token: Long) : VoiceDashboardNavigation
    data class OpenLiveMapSearch(
        val query: String,
        val places: List<NavSearchPlace>,
        val avoidTolls: Boolean,
        val token: Long
    ) : VoiceDashboardNavigation
}

class MainActivity : ComponentActivity() {

    private lateinit var vehicleRepository: VehicleRepository
    private lateinit var voiceReminderEngine: VoiceReminderEngine
    private lateinit var voiceReplyEngine: VoiceReplyEngine
    private lateinit var voiceActionExecutor: VoiceActionExecutor
    private lateinit var voiceCommandController: VoiceCommandController
    private lateinit var semanticNluEngine: SemanticNluEngine
    private lateinit var tripGpsTracker: TripGpsTracker
    private lateinit var appWidgetController: RioSenseAppWidgetController
    private lateinit var usbHardwareManager: UsbHardwareManager

    private var isUserUnlockedState by mutableStateOf(false)
    private var dashboardInitialized = false
    private var initialSavedStateWasNull = true
    private var pendingLaunchIntent: Intent? = null
    private var unlockReceiverRegistered = false
    private var screenStateReceiverRegistered = false

    private var voiceNavState by mutableStateOf<VoiceDashboardNavigation?>(null)
    private var requestedLauncherPage by mutableStateOf<Pair<Int, Long>?>(null)
    private var hasOverlayPermission by mutableStateOf(false)
    private var hasLocationPermission by mutableStateOf(false)
    private var hasFineLocationPermission by mutableStateOf(false)
    private var hasMicPermission by mutableStateOf(false)
    private var activePermissionGuide by mutableStateOf<SystemPermissionGuide?>(null)
    private var locationPromptLaunchedAtMs = 0L
    private var locationPromptHadRationale = false
    private var locationPromptAllowGuide = false
    private var locationPromptRequirePrecise = false
    private var micPromptLaunchedAtMs = 0L
    private var micPromptHadRationale = false
    private var isInPip by mutableStateOf(false)
    /** Bumped to play the logo splash (cold start not right after boot, or waking from sleep). */
    private var splashToken by mutableLongStateOf(0L)
    private var screenOffAtMs = 0L
    private var lastAwakeAtMs = 0L
    private var pendingAccOnGreetingJob: Job? = null

    private val userUnlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_UNLOCKED && isDeviceUserUnlocked()) {
                unregisterUserUnlockReceiver()
                initializeFullDashboard()
            }
        }
    }

    private fun isDeviceUserUnlocked(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return true
        return getSystemService(UserManager::class.java)?.isUserUnlocked != false
    }

    private fun unregisterUserUnlockReceiver() {
        if (unlockReceiverRegistered) {
            runCatching { unregisterReceiver(userUnlockReceiver) }
            unlockReceiverRegistered = false
        }
    }

    private fun scheduleAccOnGreeting(delayMs: Long) {
        pendingAccOnGreetingJob?.cancel()
        pendingAccOnGreetingJob = lifecycleScope.launch {
            delay(delayMs)
            if (::vehicleRepository.isInitialized) {
                vehicleRepository.notifyHeadUnitAccOn()
            }
        }
    }

    private val screenStateReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when {
                action == Intent.ACTION_SCREEN_OFF -> {
                    val nowElapsed = android.os.SystemClock.elapsedRealtime()
                    pendingAccOnGreetingJob?.cancel()
                    if (screenOffAtMs == 0L) screenOffAtMs = nowElapsed
                    if (::vehicleRepository.isInitialized &&
                        (nowElapsed - lastAwakeAtMs) >= MIN_AWAKE_BEFORE_SCREEN_OFF_MS
                    ) {
                        vehicleRepository.notifyHeadUnitAccOff()
                    }
                }
                action == Intent.ACTION_SCREEN_ON -> {
                    val nowElapsed = android.os.SystemClock.elapsedRealtime()
                    val sleptMs = if (screenOffAtMs > 0L) nowElapsed - screenOffAtMs else 0L
                    val slept = sleptMs >= SplashPolicy.MIN_SLEEP_MS
                    // HU woke from sleep (no reboot -> no HU boot logo): show ours, only if RioSense is on screen
                    if (slept && SplashPolicy.enabled.value && RioSenseVisibility.isVisible.value) {
                        splashToken = System.currentTimeMillis()
                    }
                    if (sleptMs >= MIN_ACC_SLEEP_MS) {
                        scheduleAccOnGreeting(1_800L)
                    }
                    lastAwakeAtMs = nowElapsed
                    screenOffAtMs = 0L
                }
                action == Intent.ACTION_SHUTDOWN || action in HU_ACC_OFF_ACTIONS -> {
                    pendingAccOnGreetingJob?.cancel()
                    if (screenOffAtMs == 0L) {
                        screenOffAtMs = android.os.SystemClock.elapsedRealtime()
                    }
                    if (::vehicleRepository.isInitialized) {
                        vehicleRepository.notifyHeadUnitAccOff()
                    }
                }
                action in HU_ACC_ON_ACTIONS -> {
                    val nowElapsed = android.os.SystemClock.elapsedRealtime()
                    val sleptMs = if (screenOffAtMs > 0L) nowElapsed - screenOffAtMs else -1L
                    if (sleptMs < 0L || sleptMs >= MIN_ACC_SLEEP_MS) {
                        scheduleAccOnGreeting(1_800L)
                    }
                    lastAwakeAtMs = nowElapsed
                    screenOffAtMs = 0L
                }
            }
        }
    }

    companion object {
        const val EXTRA_LAUNCHER_PAGE = "extra_launcher_page"
        const val EXTRA_START_VOICE = "extra_start_voice"
        /** Card headings that are category labels only and never worth saying aloud. */
        private val SILENT_CARD_TITLES = setOf(
            "Media", "RioSense",
            "Navigasi Live Map", "Live Map Navigation", "Pilih Tujuan", "Choose Destination"
        )
        private const val MIN_ACC_SLEEP_MS = 15_000L
        private const val MIN_AWAKE_BEFORE_SCREEN_OFF_MS = 5_000L
        private val HU_ACC_ON_ACTIONS = setOf(
            "com.xyauto.broadcast.ACC_ON",
            "com.ts.main.ACC_ON",
            "com.autochips.acc.on",
            "com.fyt.acc.on",
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )
        private val HU_ACC_OFF_ACTIONS = setOf(
            "com.xyauto.broadcast.ACC_OFF",
            "com.ts.main.ACC_OFF",
            "com.autochips.acc.off",
            "com.fyt.acc.off",
            "android.intent.action.ACTION_SHUTDOWN"
        )
    }

    private fun checkLocationPermission(): Boolean {
        val hasFine = checkFineLocationPermission()
        val hasCoarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return hasFine || hasCoarse
    }

    private fun checkFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val fineGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            checkFineLocationPermission()
        val granted = fineGranted ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            checkLocationPermission()
        hasFineLocationPermission = fineGranted
        hasLocationPermission = granted
        if (granted) {
            lifecycleScope.launch {
                WeatherRepository.refreshIfStale(applicationContext, force = true)
            }
        }
        val satisfied = if (locationPromptRequirePrecise) fineGranted else granted
        if (!satisfied && locationPromptAllowGuide) {
            val rationaleAfter =
                ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_FINE_LOCATION) ||
                ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_COARSE_LOCATION)
            val elapsedMs = SystemClock.elapsedRealtime() - locationPromptLaunchedAtMs
            if (!locationPromptHadRationale && !rationaleAfter && elapsedMs < 350L) {
                activePermissionGuide = SystemPermissionGuide.LOCATION_BLOCKED
            }
        }
    }

    private fun openAppDetailsSettings() {
        runCatching {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun requestLocationPermission(
        allowSettingsFallback: Boolean = true,
        requirePrecise: Boolean = false
    ) {
        val fineNow = checkFineLocationPermission()
        val anyNow = checkLocationPermission()
        hasFineLocationPermission = fineNow
        hasLocationPermission = anyNow
        val satisfied = if (requirePrecise) fineNow else anyNow
        if (satisfied) {
            lifecycleScope.launch {
                WeatherRepository.refreshIfStale(applicationContext, force = true)
            }
            return
        }
        locationPromptLaunchedAtMs = SystemClock.elapsedRealtime()
        locationPromptHadRationale =
            ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_FINE_LOCATION) ||
            ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        locationPromptAllowGuide = allowSettingsFallback
        locationPromptRequirePrecise = requirePrecise
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    private fun checkMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private val settingsMicPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val micNow = granted || checkMicPermission()
        hasMicPermission = micNow
        if (micNow && WakeWordSignals.enabled.value) {
            WakeWordService.start(applicationContext)
        }
        if (!micNow) {
            val rationaleAfter = ActivityCompat.shouldShowRequestPermissionRationale(
                this,
                Manifest.permission.RECORD_AUDIO
            )
            val elapsedMs = SystemClock.elapsedRealtime() - micPromptLaunchedAtMs
            if (!micPromptHadRationale && !rationaleAfter && elapsedMs < 350L) {
                activePermissionGuide = SystemPermissionGuide.MIC_BLOCKED
            }
        }
    }

    private fun requestMicPermissionFromSettings() {
        val micNow = checkMicPermission()
        hasMicPermission = micNow
        if (micNow) return
        micPromptLaunchedAtMs = SystemClock.elapsedRealtime()
        micPromptHadRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this,
            Manifest.permission.RECORD_AUDIO
        )
        settingsMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted || checkMicPermission()
        if (!dashboardInitialized) return@registerForActivityResult
        val lang = resolvedVoiceLanguage()
        if (granted) {
            beginVoiceListening()
        } else {
            voiceCommandController.showFeedback(
                VoiceFeedbackCard(
                    title = if (lang == AppLanguage.ID) "Izin Mikrofon Ditolak" else "Microphone Permission Denied",
                    subtitle = if (lang == AppLanguage.ID) {
                        "Aktifkan izin mikrofon agar Voice Command bisa digunakan."
                    } else {
                        "Enable microphone permission to use Voice Commands."
                    },
                    isError = true
                )
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyImmersiveSystemBars()
        // Keep the Head Unit screen awake while the ignition/app is active
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        lastAwakeAtMs = android.os.SystemClock.elapsedRealtime()
        initialSavedStateWasNull = savedInstanceState == null
        pendingLaunchIntent = intent

        if (isDeviceUserUnlocked()) {
            initializeFullDashboard(notifyLifecycle = false)
        } else {
            ContextCompat.registerReceiver(
                this,
                userUnlockReceiver,
                IntentFilter(Intent.ACTION_USER_UNLOCKED),
                ContextCompat.RECEIVER_EXPORTED
            )
            unlockReceiverRegistered = true
            if (isDeviceUserUnlocked()) {
                unregisterUserUnlockReceiver()
                initializeFullDashboard(notifyLifecycle = false)
            }
        }

        setContent {
            if (!isUserUnlockedState) {
                // During Direct Boot (pre-unlock), render a plain Obsidian surface with zero CE storage access
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianColors.DeepObsidian)
                )
            } else {
                DashboardContent()
            }
        }
    }

    private fun initializeFullDashboard(notifyLifecycle: Boolean = true) {
        if (dashboardInitialized) return
        dashboardInitialized = true

        SplashPolicy.init(applicationContext)
        // Cold start: skip right after a full HU boot (the HU's own boot logo was just shown -> no double logo)
        if (initialSavedStateWasNull && SplashPolicy.enabled.value &&
            android.os.SystemClock.elapsedRealtime() > SplashPolicy.JUST_BOOTED_MS
        ) {
            splashToken = System.currentTimeMillis()
        }
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            android.content.IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SHUTDOWN)
                HU_ACC_ON_ACTIONS.forEach { addAction(it) }
                HU_ACC_OFF_ACTIONS.forEach { addAction(it) }
            },
            ContextCompat.RECEIVER_EXPORTED
        )
        screenStateReceiverRegistered = true

        // Initialize repository with persistent local storage (SharedPreferences)
        vehicleRepository = VehicleRepository(applicationContext)
        if (initialSavedStateWasNull) {
            // Wait ~3.5s so HU audio amplifier unmutes & USB OBD-II can connect first if plugged in
            scheduleAccOnGreeting(3_500L)
        }
        TripTrackingService.onTaskRemovedCallback = {
            vehicleRepository.finalizeActiveTripOnExit()
        }
        // Feed the Dynamic Island & wake Screen Blackout automatically on critical alerts
        lifecycleScope.launch {
            vehicleRepository.telemetry.collect {
                IslandSignals.telemetry.value = it
                if (it.hasAnyCriticalAlert && ScreenBlackoutController.isScreenOff.value) {
                    ScreenBlackoutController.turnOn()
                }
            }
        }
        lifecycleScope.launch {
            ScreenBlackoutController.isScreenOff.collect { off ->
                val lp = window.attributes
                lp.screenBrightness = if (off) 0.01f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = lp
            }
        }
        lifecycleScope.launch { vehicleRepository.appLanguage.collect { IslandSignals.language.value = it } }
        lifecycleScope.launch { vehicleRepository.maintenance.collect { IslandSignals.maintenance.value = it } }
        DeviceStatusWatcher(vehicleRepository, applicationContext).start(lifecycleScope)
        // Auto RAM optimizer: light check every 2 min (also while the user is in Maps / Spotify)
        BackgroundAppTrimmer.init(applicationContext)
        lifecycleScope.launch(Dispatchers.IO) {
            delay(60_000L)
            while (true) {
                if (BackgroundAppTrimmer.isUnderPressure(applicationContext)) {
                    BackgroundAppTrimmer.trimIfNeeded(applicationContext)
                }
                delay(120_000L)
            }
        }
        // Minimize (top bar "_" or voice) goes straight to Picture-in-Picture. A critical alert clears the
        // minimized flag (auto-wake in the repository), which brings RioSense back to full screen.
        lifecycleScope.launch {
            var wasMinimized = false
            vehicleRepository.telemetry.collect { t ->
                if (t.isMinimized && !wasMinimized) {
                    enterFloatingPipWindow()
                } else if (!t.isMinimized && wasMinimized && isInPip) {
                    runCatching {
                        startActivity(
                            Intent(this@MainActivity, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                wasMinimized = t.isMinimized
            }
        }
        voiceReminderEngine = VoiceReminderEngine(applicationContext)
        // Listen directly in lifecycleScope so Engine-ON greeting & Engine-OFF reminder fire with <5ms latency
        // even while RioSense is in the background or screen is turning off.
        lifecycleScope.launch {
            vehicleRepository.engineOffEventTick.collect { tick ->
                val t = vehicleRepository.telemetry.value
                if (tick > 0L && t.engineOffVoiceReminderEnabled && !t.audioAlarmMuted) {
                    voiceReminderEngine.speakEngineOffReminder(t.doors, resolvedVoiceLanguage())
                }
            }
        }
        lifecycleScope.launch {
            vehicleRepository.engineStartEventTick.collect { tick ->
                val t = vehicleRepository.telemetry.value
                if (tick > 0L && !t.audioAlarmMuted) {
                    voiceReminderEngine.playWelcomeGreeting(t.welcomeSoundMode, resolvedVoiceLanguage())
                }
            }
        }
        voiceReplyEngine = VoiceReplyEngine(applicationContext)
        VoiceReplyPolicy.init(applicationContext)
        WakeWordSignals.init(applicationContext)
        OfflinePoiDatabase.init(applicationContext)
        id.bangsadigital.riosense.receiver.StartupAutomation.init(applicationContext)
        voiceActionExecutor = VoiceActionExecutor(applicationContext, vehicleRepository)
        // 0 MB startup RAM: ONNX voice NLU lazy-loads on first microphone tap and auto-unloads when idle/backgrounded
        semanticNluEngine = SemanticNluEngine(applicationContext)
        voiceCommandController = VoiceCommandController(applicationContext) { transcript, usedOfflineStt ->
            handleVoiceTranscript(transcript, usedOfflineStt)
        }
        // Voice command is shown in the Dynamic Island (in-app and global overlay)
        lifecycleScope.launch { voiceCommandController.uiState.collect { IslandSignals.voice.value = it } }
        lifecycleScope.launch {
            var wasSpeaking = false
            voiceReplyEngine.isSpeaking.collect { speaking ->
                IslandSignals.voiceSpeaking.value = speaking
                if (wasSpeaking && !speaking && voiceCommandController.uiState.value.feedbackCard != null) {
                    voiceCommandController.scheduleDismissFeedback(delayMs = 1_200L)
                }
                wasSpeaking = speaking
            }
        }
        // "Halo Rio": run a one-shot command spoken in the same breath, or start listening for one
        lifecycleScope.launch {
            WakeWordSignals.events.collect { event ->
                when (event) {
                    WakeEvent.OneShotListening -> {
                        voiceReplyEngine.stop()
                        voiceCommandController.showExternalListening()
                        return@collect
                    }
                    is WakeEvent.Command -> {
                        voiceCommandController.submitExternalTranscript(event.text)
                        return@collect
                    }
                    WakeEvent.Detected -> {
                        // A one-shot capture may have shown the listening UI before finding no command.
                        if (voiceCommandController.uiState.value.isListening) {
                            voiceCommandController.cancelExternalListening()
                        }
                    }
                }
                if (!voiceCommandController.uiState.value.isListening) handleMicToggle()
                // Safety net: if listening never started (e.g. no permission), give the mic back to the wake word
                launch {
                    delay(4_000L)
                    if (!voiceCommandController.uiState.value.isListening && !voiceReplyEngine.isSpeaking.value) {
                        WakeWordSignals.pausedByRioSense = false
                    }
                }
            }
        }
        // Keep the wake word off the mic while RioSense listens or speaks, then resume cleanly afterwards
        lifecycleScope.launch {
            var wasBusy = false
            var resumeWakeJob: Job? = null
            combine(voiceCommandController.uiState, voiceReplyEngine.isSpeaking) { ui, speaking ->
                ui.isListening || speaking
            }.collect { busy ->
                if (busy) {
                    resumeWakeJob?.cancel()
                    resumeWakeJob = null
                    WakeWordSignals.pausedByRioSense = true
                } else if (wasBusy) {
                    resumeWakeJob?.cancel()
                    resumeWakeJob = launch {
                        delay(600L)
                        if (!voiceCommandController.uiState.value.isListening && !voiceReplyEngine.isSpeaking.value) {
                            WakeWordSignals.pausedByRioSense = false
                        }
                    }
                }
                wasBusy = busy
            }
        }
        // Wake word toggle: ask for the mic permission when needed, start / stop the listener
        lifecycleScope.launch {
            WakeWordSignals.enabled.collect { on ->
                if (!on) return@collect
                val hasMic = ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                if (hasMic) WakeWordService.start(applicationContext)
                else wakeWordMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        lifecycleScope.launch {
            WakeWordSignals.permissionNeeded.collect {
                val hasMic = ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                if (!hasMic) wakeWordMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        // Speak upcoming Live Map turn-by-turn cues hands-free when idle from voice listening
        lifecycleScope.launch {
            LiveMapNavigationEngine.voiceCues.collect { cue ->
                val state = vehicleRepository.telemetry.value
                if (VoiceReplyPolicy.enabled.value &&
                    !state.audioAlarmMuted &&
                    !voiceCommandController.uiState.value.isListening
                ) {
                    val lang = resolvedVoiceLanguage()
                    val text = if (lang == AppLanguage.ID) cue.textId else cue.textEn
                    voiceReplyEngine.speak(text, lang)
                }
            }
        }
        IslandSignals.onToggleVoice = { handleMicToggle() }
        IslandSignals.onStopVoice = {
            voiceReplyEngine.stop()
            if (voiceCommandController.uiState.value.isListening) {
                handleMicToggle()
            } else {
                voiceCommandController.dismissFeedback()
            }
        }
        IslandSignals.onDismissVoice = {
            voiceReplyEngine.stop()
            voiceCommandController.dismissFeedback()
        }
        tripGpsTracker = TripGpsTracker(
            context = applicationContext,
            onSpeedChanged = { kmh -> vehicleRepository.updateGpsSpeed(kmh, signalActive = true) },
            onPositionChanged = { lat, lng, bearing, hasBearing ->
                vehicleRepository.updateLiveGpsPosition(lat, lng, bearing, hasBearing)
            },
            onPointCaptured = { point, deltaKm -> vehicleRepository.recordGpsUpdate(point, deltaKm) }
        )
        appWidgetController = RioSenseAppWidgetController(this)
        UsbHardwarePolicy.init(applicationContext)
        usbHardwareManager = UsbHardwareManager(applicationContext, vehicleRepository)
        lifecycleScope.launch {
            combine(UsbHardwarePolicy.obdEnabled, UsbHardwarePolicy.tpmsEnabled) { obd, tpms ->
                obd to tpms
            }.collect { (obd, tpms) ->
                usbHardwareManager.syncConfig(obd, tpms)
            }
        }

        hasOverlayPermission = Settings.canDrawOverlays(this)
        hasLocationPermission = checkLocationPermission()
        hasFineLocationPermission = checkFineLocationPermission()
        hasMicPermission = checkMicPermission()
        handleLauncherPageIntent(pendingLaunchIntent ?: intent)
        pendingLaunchIntent = null

        lifecycleScope.launch(Dispatchers.IO) {
            delay(5_000L)
            RioSenseCacheManager.runScheduledAutoCleanup(applicationContext)
        }
        lifecycleScope.launch(Dispatchers.IO) {
            delay(8_000L)
            AppUpdateManager.checkForUpdates(applicationContext, force = false)
        }

        isUserUnlockedState = true
        if (notifyLifecycle) {
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                onUnlockedStarted()
            }
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                onUnlockedResumed()
            }
        }
    }

    @Composable
    private fun DashboardContent() {
            val telemetry by vehicleRepository.telemetry.collectAsState()
            val appLanguage by vehicleRepository.appLanguage.collectAsState()
            val launcherSettings by vehicleRepository.launcherSettings.collectAsState()
            val voiceUiState by voiceCommandController.uiState.collectAsState()

            // Sync Global Obsidian macOS Dock Service whenever dock config, voice button style, or overlay permission changes
            LaunchedEffect(launcherSettings, telemetry.voiceButtonStyle, hasOverlayPermission) {
                GlobalDockOverlayService.sync(this@MainActivity, launcherSettings)
            }

            // Preload authentic Kia Rio alarm chime once in SoundPool (~13 KB mono asset, <5ms latency)
            var alarmLoaded by remember { mutableStateOf(false) }
            val alarmEngine = remember {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val pool = SoundPool.Builder()
                    .setMaxStreams(1)
                    .setAudioAttributes(attrs)
                    .build()
                pool.setOnLoadCompleteListener { _, _, status ->
                    if (status == 0) alarmLoaded = true
                }
                val id = pool.load(this, R.raw.kia_rio_alarm, 1)
                pool to id
            }

            DisposableEffect(Unit) {
                onDispose {
                    alarmEngine.first.release()
                }
            }

            // Track offline GPS breadcrumbs & live GPS speedometer fallback when OBD-II is disconnected
            val maintenance by vehicleRepository.maintenance.collectAsState()
            val needsBackgroundTripGps = telemetry.tripRecordingEnabled ||
                (!telemetry.obdConnected && maintenance.odometerSynced)
            val needsLiveGps = needsBackgroundTripGps ||
                telemetry.homeStageBackdropMode == HomeStageBackdropMode.LIVE_MAP ||
                (!telemetry.obdConnected && !telemetry.simulatorMode)
            // GPS permission is asked by the tour's last setup step (and on demand by GPS features)
            LaunchedEffect(needsLiveGps, needsBackgroundTripGps, hasFineLocationPermission, hasLocationPermission, telemetry.homeStageBackdropMode) {
                val canTrackGps = hasFineLocationPermission ||
                    (telemetry.homeStageBackdropMode == HomeStageBackdropMode.LIVE_MAP && hasLocationPermission)
                if (needsLiveGps && canTrackGps) {
                    tripGpsTracker.startTracking()
                } else {
                    tripGpsTracker.stopTracking()
                    vehicleRepository.updateGpsSpeed(0, signalActive = false)
                }
                if (needsBackgroundTripGps && hasFineLocationPermission) {
                    if (RioSenseVisibility.isVisible.value) {
                        TripTrackingService.start(applicationContext)
                    }
                } else {
                    TripTrackingService.stop(applicationContext)
                }
            }

            // Keep TripTrackingService notification updated with live trip km
            val activeTrip by vehicleRepository.activeTrip.collectAsState()
            val formattedTripKm = String.format("%.1f", activeTrip?.distanceKm ?: 0f)
            LaunchedEffect(formattedTripKm, needsBackgroundTripGps, hasFineLocationPermission) {
                if (needsBackgroundTripGps && hasFineLocationPermission && TripTrackingService.isRunning) {
                    TripTrackingService.updateProgress(applicationContext, activeTrip?.distanceKm ?: 0f)
                }
            }

            // Stream real-time OBD-II TX/RX polling frames into the Activity Log
            LaunchedEffect(Unit) {
                while (true) {
                    delay(1500L)
                    vehicleRepository.emitRealtimePollingTick()
                }
            }

            // Play Kia Rio OEM chime periodically on Door Open / Speed Unlock / TPMS Alert / Coolant Overheat
            LaunchedEffect(
                alarmLoaded,
                telemetry.hasAnyCriticalAlert,
                telemetry.audioAlarmMuted,
                telemetry.isSpeedUnlockAlarm
            ) {
                if (alarmLoaded && telemetry.hasAnyCriticalAlert && !telemetry.audioAlarmMuted) {
                    val (pool, soundId) = alarmEngine
                    var streamId = 0
                    try {
                        while (telemetry.hasAnyCriticalAlert && !telemetry.audioAlarmMuted) {
                            streamId = pool.play(soundId, 0.90f, 0.90f, 1, 0, 1.0f)
                            delay(2400L)
                        }
                    } finally {
                        if (streamId != 0) pool.stop(streamId)
                    }
                }
            }

            val scaledDensity = rememberHeadUnitScaledDensity()
            CompositionLocalProvider(
                LocalDensity provides scaledDensity,
                LocalAppLanguage provides appLanguage
            ) {
                RioSenseObsidianTheme {
                    Box(modifier = Modifier.fillMaxSize()) {
                        RioSenseDashboardScreen(
                            telemetry = telemetry,
                            repository = vehicleRepository,
                            voiceUiState = voiceUiState,
                            voiceNavigation = voiceNavState,
                            appWidgetController = appWidgetController,
                            requestedLauncherPage = requestedLauncherPage,
                            hasOverlayPermission = hasOverlayPermission,
                            hasLocationPermission = hasLocationPermission,
                            hasPreciseLocationPermission = hasFineLocationPermission,
                            hasMicPermission = hasMicPermission,
                            onRequestOverlayPermission = {
                                InstalledAppsRepository.openOverlayPermissionSettings(this@MainActivity)
                            },
                            onRequestLocationPermission = {
                                requestLocationPermission(allowSettingsFallback = true)
                            },
                            onRequestPreciseLocationPermission = {
                                requestLocationPermission(allowSettingsFallback = true, requirePrecise = true)
                            },
                            onRequestMicPermission = {
                                requestMicPermissionFromSettings()
                            },
                            onOpenHomeLauncherSettings = {
                                InstalledAppsRepository.openHomeLauncherSettings(this@MainActivity)
                            },
                            onToggleVoiceListening = { handleMicToggle() },
                            onDismissVoiceFeedback = {
                                voiceReplyEngine.stop()
                                voiceCommandController.dismissFeedback()
                            },
                            onEnterPipMode = { enterFloatingPipWindow() },
                            isInPip = isInPip
                        )
                        BrandSplashOverlay(
                            showToken = splashToken,
                            brandLogo = telemetry.topBarBrandLogo
                        )
                        activePermissionGuide?.let { guide ->
                            PermissionGuideDialog(
                                guide = guide,
                                isIdLang = appLanguage == AppLanguage.ID,
                                onConfirm = {
                                    activePermissionGuide = null
                                    openAppDetailsSettings()
                                },
                                onDismiss = { activePermissionGuide = null }
                            )
                        }
                    }
                }
            }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!dashboardInitialized) {
            pendingLaunchIntent = intent
            if (isDeviceUserUnlocked()) {
                unregisterUserUnlockReceiver()
                initializeFullDashboard()
            }
            return
        }
        if (intent.action == UsbManager.ACTION_USB_DEVICE_ATTACHED &&
            (UsbHardwarePolicy.obdEnabled.value || UsbHardwarePolicy.tpmsEnabled.value)
        ) {
            usbHardwareManager.scanConnectedDevices()
        }
        handleLauncherPageIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (!isInPip) applyImmersiveSystemBars()
        if (!dashboardInitialized && isDeviceUserUnlocked()) {
            unregisterUserUnlockReceiver()
            initializeFullDashboard(notifyLifecycle = false)
            onUnlockedStarted()
        }
        if (!dashboardInitialized) return
        onUnlockedResumed()
    }

    private fun onUnlockedResumed() {
        // A mic foreground service may only be started while RioSense is in front
        WakeWordService.start(applicationContext)
        val prevLoc = hasLocationPermission
        hasOverlayPermission = Settings.canDrawOverlays(this)
        hasLocationPermission = checkLocationPermission()
        hasFineLocationPermission = checkFineLocationPermission()
        hasMicPermission = checkMicPermission()
        if (!prevLoc && hasLocationPermission) {
            lifecycleScope.launch {
                WeatherRepository.refreshIfStale(applicationContext, force = true)
            }
        }
        val currentTelemetry = vehicleRepository.telemetry.value
        val needsBackgroundTripGps = currentTelemetry.tripRecordingEnabled ||
            (!currentTelemetry.obdConnected && vehicleRepository.maintenance.value.odometerSynced)
        val needsLiveGps = needsBackgroundTripGps ||
            currentTelemetry.homeStageBackdropMode == HomeStageBackdropMode.LIVE_MAP ||
            (!currentTelemetry.obdConnected && !currentTelemetry.simulatorMode)
        val canTrackGps = hasFineLocationPermission ||
            (currentTelemetry.homeStageBackdropMode == HomeStageBackdropMode.LIVE_MAP && hasLocationPermission)
        if (needsLiveGps && canTrackGps) {
            tripGpsTracker.ensureTracking()
        }
        if (needsBackgroundTripGps && hasFineLocationPermission) {
            TripTrackingService.start(applicationContext)
        }
        GlobalDockOverlayService.sync(this, vehicleRepository.launcherSettings.value)
        MediaSessionBridge.refresh(this)
    }

    private fun handleLauncherPageIntent(intent: Intent?) {
        val target = intent?.getIntExtra(EXTRA_LAUNCHER_PAGE, -1) ?: -1
        if (target >= 0) {
            requestedLauncherPage = target to System.currentTimeMillis()
        }
        if (intent?.getBooleanExtra(EXTRA_START_VOICE, false) == true) {
            intent.removeExtra(EXTRA_START_VOICE)
            lifecycleScope.launch {
                delay(120L)
                if (!voiceCommandController.uiState.value.isListening) handleMicToggle()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !isInPip) applyImmersiveSystemBars()
    }

    private fun applyImmersiveSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                )
        }
    }

    override fun onStart() {
        super.onStart()
        if (!dashboardInitialized && isDeviceUserUnlocked()) {
            unregisterUserUnlockReceiver()
            initializeFullDashboard(notifyLifecycle = false)
        }
        if (!dashboardInitialized) return
        onUnlockedStarted()
    }

    private fun onUnlockedStarted() {
        ExternalProjectionGuard.onRioSenseVisible()
        RioSenseVisibility.set(true)
        val t = vehicleRepository.telemetry.value
        val needsBg = t.tripRecordingEnabled || (!t.obdConnected && vehicleRepository.maintenance.value.odometerSynced)
        if (needsBg && hasFineLocationPermission) {
            TripTrackingService.start(applicationContext)
        }
        appWidgetController.startListening()
    }

    override fun onStop() {
        super.onStop()
        RioSenseVisibility.set(false)
        if (!dashboardInitialized) return
        appWidgetController.stopListening()
        if (!voiceCommandController.uiState.value.isListening) {
            semanticNluEngine.unloadAsync(lifecycleScope, reason = "activity stopped")
        }
        lifecycleScope.launch(Dispatchers.IO) {
            RioSenseCacheManager.runScheduledAutoCleanup(applicationContext)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!dashboardInitialized) return
        RioSenseCacheManager.trimInMemoryCaches(level)
        // First signs of memory pressure while RioSense is in front -> optimize before the user feels lag
        if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            lifecycleScope.launch(Dispatchers.IO) { BackgroundAppTrimmer.trimIfNeeded(applicationContext) }
        }
        val shouldUnloadNlu = level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        if (shouldUnloadNlu && !voiceCommandController.uiState.value.isListening) {
            semanticNluEngine.unloadAsync(lifecycleScope, reason = "trimMemory($level)")
        }
    }

    override fun onDestroy() {
        unregisterUserUnlockReceiver()
        ScreenBlackoutController.turnOn()
        if (screenStateReceiverRegistered) {
            runCatching { unregisterReceiver(screenStateReceiver) }
            screenStateReceiverRegistered = false
        }
        IslandSignals.onToggleVoice = null
        IslandSignals.onStopVoice = null
        IslandSignals.onDismissVoice = null
        TripTrackingService.onTaskRemovedCallback = null
        if (::vehicleRepository.isInitialized) vehicleRepository.finalizeActiveTripOnExit()
        if (::tripGpsTracker.isInitialized) tripGpsTracker.stopTracking()
        if (dashboardInitialized) TripTrackingService.stop(applicationContext)
        if (::usbHardwareManager.isInitialized) usbHardwareManager.stop()
        if (::voiceCommandController.isInitialized) voiceCommandController.destroy()
        if (::semanticNluEngine.isInitialized) semanticNluEngine.close()
        if (::voiceReminderEngine.isInitialized) voiceReminderEngine.shutdown()
        if (::voiceReplyEngine.isInitialized) voiceReplyEngine.release()
        HeadUnitVolumeController.release()
        super.onDestroy()
    }

    private val wakeWordMicPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted || checkMicPermission()
        if (!dashboardInitialized) return@registerForActivityResult
        if (granted) WakeWordService.start(applicationContext)
        else WakeWordSignals.setEnabled(applicationContext, false)
    }

    private fun handleMicToggle() {
        if (!dashboardInitialized) return
        if (voiceCommandController.uiState.value.isListening) {
            voiceCommandController.stopListening()
            return
        }
        val hasMicPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMicPerm) {
            beginVoiceListening()
        } else if (!RioSenseVisibility.isVisible.value) {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_START_VOICE, true)
            }
            runCatching { startActivity(intent) }
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun resolvedVoiceLanguage(): AppLanguage =
        VoiceReplyPolicy.resolveLanguage(vehicleRepository.appLanguage.value)

    private fun beginVoiceListening() {
        voiceReplyEngine.stop()
        val state = vehicleRepository.telemetry.value
        if (!state.audioAlarmMuted) {
            voiceReminderEngine.playListenChime()
        }
        semanticNluEngine.warmUpAsync(
            scope = lifecycleScope,
            initialDelayMs = 0L,
            idleUnloadMs = SemanticNluEngine.DEFAULT_IDLE_UNLOAD_MS
        )
        voiceCommandController.startListening(
            language = resolvedVoiceLanguage()
        )
    }

    private var lastWakeOnlyRelistenMs = 0L

    private fun handleVoiceTranscript(rawTranscript: String, usedOfflineStt: Boolean) {
        // "Halo Rio" repeated while already listening, or prefixed to the command: it is not part of the command.
        val transcript = WakeWordVerifier.stripWakePhrase(rawTranscript)
        if (transcript.isBlank()) {
            val now = SystemClock.elapsedRealtime()
            VoiceDebugLog.log(applicationContext, "RioSenseVoice", "heard only wake phrase \"$rawTranscript\"")
            if (now - lastWakeOnlyRelistenMs > 10_000L) {
                lastWakeOnlyRelistenMs = now
                handleMicToggle() // listen again for the actual command (once, to avoid loops)
            } else {
                voiceCommandController.cancelExternalListening()
            }
            return
        }
        lifecycleScope.launch {
            semanticNluEngine.markActive(lifecycleScope)
            val parsed = VoiceCommandParser.parseHybrid(transcript, semanticNluEngine)
            val command = parsed.command
            VoiceDebugLog.log(
                applicationContext,
                "RioSenseVoice",
                "heard=\"$transcript\" -> $command (offline=$usedOfflineStt ai=${parsed.matchedByAi} conf=${"%.2f".format(parsed.confidence)})"
            )
            val voiceLang = resolvedVoiceLanguage()
            val now = System.currentTimeMillis()

            val baseCard = voiceActionExecutor.execute(
                command = command,
                language = voiceLang,
                onOpenControls = { tab ->
                    voiceNavState = VoiceDashboardNavigation.OpenControls(tab, now)
                },
                onCloseMenus = {
                    if (ScreenBlackoutController.isScreenOff.value) {
                        ScreenBlackoutController.turnOn()
                    }
                    if (vehicleRepository.telemetry.value.isMinimized) {
                        vehicleRepository.setMinimized(false)
                    }
                    voiceNavState = VoiceDashboardNavigation.CloseMenus(now)
                    if (!RioSenseVisibility.isVisible.value) {
                        val intent = Intent(this@MainActivity, MainActivity::class.java).apply {
                            addFlags(
                                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                            )
                        }
                        runCatching { startActivity(intent) }
                    }
                },
                onOpenLiveMapSearch = { query, places, avoidTolls ->
                    if (ScreenBlackoutController.isScreenOff.value) {
                        ScreenBlackoutController.turnOn()
                    }
                    if (vehicleRepository.telemetry.value.isMinimized) {
                        vehicleRepository.setMinimized(false)
                    }
                    voiceNavState = VoiceDashboardNavigation.OpenLiveMapSearch(
                        query = query,
                        places = places,
                        avoidTolls = avoidTolls,
                        token = now
                    )
                    if (!RioSenseVisibility.isVisible.value) {
                        val intent = Intent(this@MainActivity, MainActivity::class.java).apply {
                            addFlags(
                                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                            )
                        }
                        runCatching { startActivity(intent) }
                    }
                }
            )

            val finalCard = baseCard
            val latestVoiceLang = resolvedVoiceLanguage()
            val replyLang = if (VoiceReplyPolicy.languageMode.value == VoiceLanguageMode.AUTO) {
                finalCard.replyLanguage ?: latestVoiceLang
            } else {
                latestVoiceLang
            }
            // Spoken answer (the reply itself is the acknowledgement); chime only when voice replies are off
            // or no TTS voice is available for the language.
            val spoken = VoiceReplyPolicy.enabled.value &&
                voiceReplyEngine.speak(spokenTextFor(finalCard), replyLang)
            // Keep the Dynamic Island visible for the entire TTS utterance (collector dismisses 1.2s after
            // speech completes; 45s serves as a safety net if an HU TTS engine never fires onDone).
            voiceCommandController.showFeedback(
                card = finalCard,
                autoDismissMs = if (spoken) 45_000L else 5_200L
            )
            if (!spoken && !finalCard.isError && !vehicleRepository.telemetry.value.audioAlarmMuted) {
                voiceReminderEngine.playAckChime()
            }
        }
    }

    /**
     * What to say for a result card: explicit spokenText if provided, otherwise title + summary + up to 3 data
     * lines. The title is only a heading, so it is skipped when the summary already says it ("Volume" +
     * "Volume dinaikkan ke 75%") or when it is just a category label ("Media", "RioSense").
     */
    private fun spokenTextFor(card: VoiceFeedbackCard): String =
        card.spokenText?.takeIf { it.isNotBlank() } ?: buildList {
            val subtitle = card.subtitle.takeIf { it.isNotBlank() && !it.startsWith("\"") }
            val titleRedundant = card.title in SILENT_CARD_TITLES ||
                (subtitle != null && subtitle.contains(card.title, ignoreCase = true))
            if (!titleRedundant || subtitle == null) add(card.title)
            if (subtitle != null) add(subtitle)
            // Keep spoken alerts detailed, while skipping long on-screen help tips on Unknown commands
            if (card.speakDetails) addAll(card.detailLines.take(3))
        }.joinToString(". ")

    private fun enterFloatingPipWindow() {
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        val entered = supported && runCatching {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
            )
        }.getOrDefault(false)
        if (!entered) {
            // Head unit without PiP: step back to the previous app (Dock + Dynamic Island stay available)
            vehicleRepository.setMinimized(false)
            moveTaskToBack(true)
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPip = isInPictureInPictureMode
        // The small PiP window isn't "RioSense on screen": keep the global Dynamic Island visible over Maps
        RioSenseVisibility.set(!isInPictureInPictureMode)
        // Leaving PiP (expanded or closed) ends the minimized state
        if (!isInPictureInPictureMode && ::vehicleRepository.isInitialized) vehicleRepository.setMinimized(false)
    }
}
