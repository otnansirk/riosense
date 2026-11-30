package id.bangsadigital.riosense

import android.Manifest
import android.app.PictureInPictureParams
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
import android.provider.Settings
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import id.bangsadigital.riosense.audio.VoiceReminderEngine
import id.bangsadigital.riosense.data.RioSenseCacheManager
import id.bangsadigital.riosense.data.TripGpsTracker
import id.bangsadigital.riosense.data.VehicleRepository
import id.bangsadigital.riosense.launcher.GlobalDockOverlayService
import id.bangsadigital.riosense.launcher.InstalledAppsRepository
import id.bangsadigital.riosense.launcher.MediaSessionBridge
import id.bangsadigital.riosense.launcher.RioSenseAppWidgetController
import id.bangsadigital.riosense.launcher.WeatherRepository
import id.bangsadigital.riosense.ui.RioSenseDashboardScreen
import id.bangsadigital.riosense.ui.components.ControlsTab
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import id.bangsadigital.riosense.ui.i18n.LocalAppLanguage
import id.bangsadigital.riosense.ui.theme.RioSenseObsidianTheme
import id.bangsadigital.riosense.usb.UsbHardwareManager
import id.bangsadigital.riosense.voice.SemanticNluEngine
import id.bangsadigital.riosense.voice.VoiceActionExecutor
import id.bangsadigital.riosense.voice.VoiceCommand
import id.bangsadigital.riosense.voice.VoiceCommandController
import id.bangsadigital.riosense.voice.VoiceCommandParser
import id.bangsadigital.riosense.voice.VoiceFeedbackCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface VoiceDashboardNavigation {
    data class OpenControls(val tab: ControlsTab?, val token: Long) : VoiceDashboardNavigation
    data class CloseMenus(val token: Long) : VoiceDashboardNavigation
}

class MainActivity : ComponentActivity() {

    private lateinit var vehicleRepository: VehicleRepository
    private lateinit var voiceReminderEngine: VoiceReminderEngine
    private lateinit var voiceActionExecutor: VoiceActionExecutor
    private lateinit var voiceCommandController: VoiceCommandController
    private lateinit var semanticNluEngine: SemanticNluEngine
    private lateinit var tripGpsTracker: TripGpsTracker
    private lateinit var appWidgetController: RioSenseAppWidgetController
    private lateinit var usbHardwareManager: UsbHardwareManager

    private var voiceNavState by mutableStateOf<VoiceDashboardNavigation?>(null)
    private var requestedLauncherPage by mutableStateOf<Pair<Int, Long>?>(null)
    private var hasOverlayPermission by mutableStateOf(false)
    private var hasLocationPermission by mutableStateOf(false)
    private var hasPromptedLocationThisSession by mutableStateOf(false)
    // First-install GPS prompt waits until tour + ODO card are closed (true at launch if tour was done earlier)
    private var onboardingPromptsReady by mutableStateOf(false)

    companion object {
        const val EXTRA_LAUNCHER_PAGE = "extra_launcher_page"
    }

    private fun checkLocationPermission(): Boolean {
        val hasFine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return hasFine || hasCoarse
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            checkLocationPermission()
        hasLocationPermission = granted
        if (granted) {
            lifecycleScope.launch {
                WeatherRepository.refreshIfStale(applicationContext, force = true)
            }
        }
    }

    private fun requestLocationPermission(allowSettingsFallback: Boolean = true) {
        if (checkLocationPermission()) {
            hasLocationPermission = true
            lifecycleScope.launch {
                WeatherRepository.refreshIfStale(applicationContext, force = true)
            }
            return
        }
        val permPrefs = getSharedPreferences("riosense_persistent_state", Context.MODE_PRIVATE)
        val promptedBefore = permPrefs.getBoolean("location_prompted_once", false)
        val canShowDialog = !promptedBefore ||
            ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_FINE_LOCATION) ||
            ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (canShowDialog) {
            permPrefs.edit().putBoolean("location_prompted_once", true).apply()
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else if (allowSettingsFallback) {
            runCatching {
                startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$packageName")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val lang = vehicleRepository.appLanguage.value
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

        // Initialize repository with persistent local storage (SharedPreferences)
        vehicleRepository = VehicleRepository(applicationContext)
        voiceReminderEngine = VoiceReminderEngine(applicationContext)
        voiceActionExecutor = VoiceActionExecutor(applicationContext, vehicleRepository)
        // 0 MB startup RAM: ONNX voice NLU lazy-loads on first microphone tap and auto-unloads when idle/backgrounded
        semanticNluEngine = SemanticNluEngine(applicationContext)
        voiceCommandController = VoiceCommandController(applicationContext) { transcript, usedOfflineStt ->
            handleVoiceTranscript(transcript, usedOfflineStt)
        }
        tripGpsTracker = TripGpsTracker(applicationContext) { point, deltaKm ->
            vehicleRepository.recordGpsUpdate(point, deltaKm)
        }
        appWidgetController = RioSenseAppWidgetController(this)
        usbHardwareManager = UsbHardwareManager(applicationContext, vehicleRepository)
        usbHardwareManager.start()

        // Keep the Head Unit screen awake while the ignition/app is active
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hasOverlayPermission = Settings.canDrawOverlays(this)
        hasLocationPermission = checkLocationPermission()
        onboardingPromptsReady = vehicleRepository.hasCompletedAppTour.value
        handleLauncherPageIntent(intent)

        lifecycleScope.launch(Dispatchers.IO) {
            delay(5_000L)
            RioSenseCacheManager.runScheduledAutoCleanup(applicationContext)
        }

        setContent {
            val telemetry by vehicleRepository.telemetry.collectAsState()
            val appLanguage by vehicleRepository.appLanguage.collectAsState()
            val launcherSettings by vehicleRepository.launcherSettings.collectAsState()
            val engineOffTick by vehicleRepository.engineOffEventTick.collectAsState()
            val engineStartTick by vehicleRepository.engineStartEventTick.collectAsState()
            val voiceUiState by voiceCommandController.uiState.collectAsState()

            // Sync Global Obsidian macOS Dock Service whenever dock config or overlay permission changes
            LaunchedEffect(launcherSettings, hasOverlayPermission) {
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

            // Speak bilingual Engine-OFF safety reminder (ajar doors + closed windows check)
            LaunchedEffect(engineOffTick) {
                if (engineOffTick > 0L && telemetry.engineOffVoiceReminderEnabled && !telemetry.audioAlarmMuted) {
                    voiceReminderEngine.speakEngineOffReminder(telemetry.doors, appLanguage)
                }
            }

            // Play time-of-day Welcome Greeting (Off / Chime / Voice) when engine starts
            LaunchedEffect(engineStartTick) {
                if (engineStartTick > 0L && !telemetry.audioAlarmMuted) {
                    voiceReminderEngine.playWelcomeGreeting(telemetry.welcomeSoundMode, appLanguage)
                }
            }

            // Track offline GPS breadcrumbs & GPS ODO accumulation automatically when needed
            val activeTrip by vehicleRepository.activeTrip.collectAsState()
            val maintenance by vehicleRepository.maintenance.collectAsState()
            val hasCompletedAppTour by vehicleRepository.hasCompletedAppTour.collectAsState()
            val needsGpsTracking = (activeTrip != null && telemetry.tripRecordingEnabled) ||
                (!telemetry.obdConnected && maintenance.odometerSynced)
            LaunchedEffect(hasCompletedAppTour, onboardingPromptsReady, hasLocationPermission) {
                if (hasCompletedAppTour && onboardingPromptsReady && !hasLocationPermission && !hasPromptedLocationThisSession) {
                    val permPrefs = getSharedPreferences("riosense_persistent_state", Context.MODE_PRIVATE)
                    hasPromptedLocationThisSession = true
                    if (!permPrefs.getBoolean("location_prompted_once", false)) {
                        requestLocationPermission(allowSettingsFallback = false)
                    }
                }
            }
            LaunchedEffect(needsGpsTracking, hasLocationPermission) {
                if (needsGpsTracking && hasLocationPermission) {
                    tripGpsTracker.startTracking()
                } else {
                    tripGpsTracker.stopTracking()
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

            CompositionLocalProvider(LocalAppLanguage provides appLanguage) {
                RioSenseObsidianTheme {
                    RioSenseDashboardScreen(
                        telemetry = telemetry,
                        repository = vehicleRepository,
                        voiceUiState = voiceUiState,
                        voiceNavigation = voiceNavState,
                        appWidgetController = appWidgetController,
                        requestedLauncherPage = requestedLauncherPage,
                        hasOverlayPermission = hasOverlayPermission,
                        hasLocationPermission = hasLocationPermission,
                        onRequestOverlayPermission = {
                            InstalledAppsRepository.openOverlayPermissionSettings(this@MainActivity)
                        },
                        onRequestLocationPermission = {
                            requestLocationPermission(allowSettingsFallback = true)
                        },
                        onOpenHomeLauncherSettings = {
                            InstalledAppsRepository.openHomeLauncherSettings(this@MainActivity)
                        },
                        onOnboardingFinished = { onboardingPromptsReady = true },
                        onToggleVoiceListening = { handleMicToggle() },
                        onDismissVoiceFeedback = { voiceCommandController.dismissFeedback() },
                        onEnterPipMode = { enterFloatingPipWindow() }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            usbHardwareManager.scanConnectedDevices()
        }
        handleLauncherPageIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        val prevLoc = hasLocationPermission
        hasOverlayPermission = Settings.canDrawOverlays(this)
        hasLocationPermission = checkLocationPermission()
        if (!prevLoc && hasLocationPermission) {
            lifecycleScope.launch {
                WeatherRepository.refreshIfStale(applicationContext, force = true)
            }
        }
        GlobalDockOverlayService.sync(this, vehicleRepository.launcherSettings.value)
        MediaSessionBridge.refresh(this)
    }

    private fun handleLauncherPageIntent(intent: Intent?) {
        val target = intent?.getIntExtra(EXTRA_LAUNCHER_PAGE, -1) ?: -1
        if (target >= 0) {
            requestedLauncherPage = target to System.currentTimeMillis()
        }
    }

    override fun onStart() {
        super.onStart()
        appWidgetController.startListening()
    }

    override fun onStop() {
        super.onStop()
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
        RioSenseCacheManager.trimInMemoryCaches(level)
        val shouldUnloadNlu = level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        if (shouldUnloadNlu && !voiceCommandController.uiState.value.isListening) {
            semanticNluEngine.unloadAsync(lifecycleScope, reason = "trimMemory($level)")
        }
    }

    override fun onDestroy() {
        tripGpsTracker.stopTracking()
        usbHardwareManager.stop()
        voiceCommandController.destroy()
        semanticNluEngine.close()
        voiceReminderEngine.shutdown()
        super.onDestroy()
    }

    private fun handleMicToggle() {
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
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun beginVoiceListening() {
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
            language = vehicleRepository.appLanguage.value
        )
    }

    private fun handleVoiceTranscript(transcript: String, usedOfflineStt: Boolean) {
        lifecycleScope.launch {
            semanticNluEngine.markActive(lifecycleScope)
            val parsed = VoiceCommandParser.parseHybrid(transcript, semanticNluEngine)
            val command = parsed.command
            val lang = vehicleRepository.appLanguage.value
            val now = System.currentTimeMillis()

            val baseCard = withContext(Dispatchers.Main) {
                voiceActionExecutor.execute(
                    command = command,
                    language = lang,
                    onOpenControls = { tab ->
                        voiceNavState = VoiceDashboardNavigation.OpenControls(tab, now)
                    },
                    onCloseMenus = {
                        voiceNavState = VoiceDashboardNavigation.CloseMenus(now)
                    }
                )
            }

            val finalCard = baseCard

            if (!finalCard.isError && !vehicleRepository.telemetry.value.audioAlarmMuted) {
                voiceReminderEngine.playAckChime()
            }
            voiceCommandController.showFeedback(finalCard)
        }
    }

    private fun enterFloatingPipWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { enterPictureInPictureMode(params) }
        }
    }
}
