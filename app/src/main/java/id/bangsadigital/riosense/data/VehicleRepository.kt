package id.bangsadigital.riosense.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import id.bangsadigital.riosense.model.ActiveTripState
import id.bangsadigital.riosense.model.AppDrawerBackground
import id.bangsadigital.riosense.model.AppDrawerSlot
import id.bangsadigital.riosense.model.AppIconSize
import id.bangsadigital.riosense.model.DockDisplayMode
import id.bangsadigital.riosense.model.DockPosition
import id.bangsadigital.riosense.model.DockSize
import id.bangsadigital.riosense.model.DoorState
import id.bangsadigital.riosense.model.HomeStageBackdropMode
import id.bangsadigital.riosense.model.InstalledAppInfo
import id.bangsadigital.riosense.model.KiaRioPaintColor
import id.bangsadigital.riosense.model.LauncherSettings
import id.bangsadigital.riosense.model.LightState
import id.bangsadigital.riosense.model.MAX_WIDGET_PAGES
import id.bangsadigital.riosense.model.MaintenanceItem
import id.bangsadigital.riosense.model.MaintenanceState
import id.bangsadigital.riosense.model.MapPoiCategory
import id.bangsadigital.riosense.model.ServiceRecord
import id.bangsadigital.riosense.model.ObdActivityEntry
import id.bangsadigital.riosense.model.ObdDirection
import id.bangsadigital.riosense.model.ObdErrorEntry
import id.bangsadigital.riosense.model.ObdErrorSeverity
import id.bangsadigital.riosense.model.OdometerSource
import id.bangsadigital.riosense.model.PlacedWidgetItem
import id.bangsadigital.riosense.model.TireInfo
import id.bangsadigital.riosense.model.TpmsState
import id.bangsadigital.riosense.model.TripRecord
import id.bangsadigital.riosense.model.TripRoutePoint
import id.bangsadigital.riosense.model.TripSampleSeeder
import id.bangsadigital.riosense.model.VehicleTelemetry
import id.bangsadigital.riosense.model.VoiceButtonStyle
import id.bangsadigital.riosense.model.VoiceSttMode
import id.bangsadigital.riosense.model.WelcomeSoundMode
import id.bangsadigital.riosense.model.WidgetWorkspaceState
import id.bangsadigital.riosense.model.canPlaceWidget
import id.bangsadigital.riosense.model.defaultWidgetWorkspace
import id.bangsadigital.riosense.model.findFirstFreeSlot
import id.bangsadigital.riosense.model.overflowAndCompactAppDrawerPages
import id.bangsadigital.riosense.model.reconcileAppDrawerPages
import id.bangsadigital.riosense.ui.components.IslandSignals
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

data class SimulatorClearReport(
    val tripsRemoved: Int,
    val serviceRecordsRemoved: Int,
    val logsRemoved: Int,
    val odometerReset: Boolean
)

class VehicleRepository(context: Context? = null) {

    companion object {
        private const val MAX_ERROR_LOGS = 100
        private const val MAX_ACTIVITY_LOGS = 250
        private const val GPS_TRIP_IDLE_FINISH_MS = 10 * 60_000L
        private const val MIN_GPS_AUTO_SAVE_KM = 0.1f
        private const val MIN_GPS_EXIT_SAVE_KM = 0.05f
        private const val GPS_SPEED_STALE_MS = 4_500L
        private const val ACC_STATE_PREFS = "riosense_persistent_state"
        private const val KEY_ACC_LAST_GREETING_ELAPSED_MS = "acc_last_greeting_elapsed_ms"
        private const val KEY_ACC_LAST_GREETING_BOOT_COUNT = "acc_last_greeting_boot_count"
        private const val KEY_ACC_LAST_OFF_ELAPSED_MS = "acc_last_off_elapsed_ms"
        private const val KEY_ACC_OFF_SINCE_GREETING = "acc_off_since_greeting"
        private const val MIN_ACC_OFF_CYCLE_MS = 15_000L
        private const val ENGINE_EVENT_DEDUP_MS = 60_000L

        @Volatile
        private var lastEngineStartEventElapsedMs: Long = 0L

        @Volatile
        private var lastEngineOffEventElapsedMs: Long = 0L
    }

    private val appContext: Context? = context?.applicationContext
    private val prefs: RioSensePreferences? = context?.let { RioSensePreferences(it) }
    private val idSeq = AtomicLong(1L)
    private var pollingCycleIndex = 0
    private var accumulatedTripKm = prefs?.loadOdometerFractionKm() ?: 0.0
    private var dismissedConflictObdKm: Int? = null

    @Volatile
    private var lastGpsMovementMs: Long = 0L

    @Volatile
    private var lastGpsSpeedUpdateMs: Long = 0L

    @Volatile
    private var liveHardwareObdActive = false

    @Volatile
    private var liveHardwareTpmsActive = false

    private val lastLoggedTpmsSignature = HashMap<String, String>()

    // Clean fresh-install standby state (0 km/h, 0 RPM, no fake alerts until OBD or Simulator connects)
    private val _telemetry = MutableStateFlow(
        VehicleTelemetry(
            speedKmh = 0,
            rpm = 0,
            coolantTempC = 0,
            batteryVoltage = 0f,
            gear = "N",
            centralLocked = true,
            doors = DoorState(),
            tpmsSignalAvailable = false,
            paintColor = KiaRioPaintColor.SNOW_WHITE_PEARL,
            obdConnected = false,
            simulatorMode = false
        ).let { base ->
            prefs?.loadPersistedTelemetryOverrides(base) ?: base
        }
    )
    val telemetry: StateFlow<VehicleTelemetry> = _telemetry.asStateFlow()

    private val _maintenance = MutableStateFlow(
        prefs?.loadMaintenanceState() ?: MaintenanceState(
            items = MaintenanceState.defaultKiaRioItems()
        )
    )
    val maintenance: StateFlow<MaintenanceState> = _maintenance.asStateFlow()

    private val _appLanguage = MutableStateFlow(
        prefs?.loadAppLanguage() ?: run {
            val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
            if (lang == "id" || lang == "in") AppLanguage.ID else AppLanguage.EN
        }
    )
    val appLanguage: StateFlow<AppLanguage> = _appLanguage.asStateFlow()

    fun setAppLanguage(language: AppLanguage) {
        _appLanguage.value = language
        prefs?.saveAppLanguage(language)
    }

    private val _hasCompletedAppTour = MutableStateFlow(prefs?.isAppTourCompleted() ?: false)
    val hasCompletedAppTour: StateFlow<Boolean> = _hasCompletedAppTour.asStateFlow()

    fun markAppTourCompleted() {
        _hasCompletedAppTour.value = true
        prefs?.setAppTourCompleted(true)
        prefs?.setAppTourResumeStep(null)
    }

    fun getAppTourResumeStep(): String? = prefs?.getAppTourResumeStep()

    fun saveAppTourResumeStep(stepName: String?) {
        prefs?.setAppTourResumeStep(stepName)
    }

    private val _errorLogs = MutableStateFlow<List<ObdErrorEntry>>(emptyList())
    val errorLogs: StateFlow<List<ObdErrorEntry>> = _errorLogs.asStateFlow()

    private val _activityLogs = MutableStateFlow<List<ObdActivityEntry>>(emptyList())
    val activityLogs: StateFlow<List<ObdActivityEntry>> = _activityLogs.asStateFlow()

    private val _activityLogPaused = MutableStateFlow(false)
    val activityLogPaused: StateFlow<Boolean> = _activityLogPaused.asStateFlow()

    private val _engineOffEventTick = MutableStateFlow(0L)
    val engineOffEventTick: StateFlow<Long> = _engineOffEventTick.asStateFlow()

    private val _engineStartEventTick = MutableStateFlow(0L)
    val engineStartEventTick: StateFlow<Long> = _engineStartEventTick.asStateFlow()

    private var obdEngineWasRunning: Boolean = false
    private var obdZeroRpmStreak: Int = 0

    private fun readBootCount(): Int {
        val cr = appContext?.contentResolver ?: return -1
        return runCatching { Settings.Global.getInt(cr, Settings.Global.BOOT_COUNT, -1) }.getOrDefault(-1)
    }

    private fun markGreetingPlayedLocked(nowElapsed: Long) {
        val ctx = appContext ?: return
        val bootCount = readBootCount()
        ctx.getSharedPreferences(ACC_STATE_PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_ACC_LAST_GREETING_ELAPSED_MS, nowElapsed)
            .putInt(KEY_ACC_LAST_GREETING_BOOT_COUNT, bootCount)
            .putBoolean(KEY_ACC_OFF_SINCE_GREETING, false)
            .putLong(KEY_ACC_LAST_OFF_ELAPSED_MS, 0L)
            .apply()
    }

    private fun emitEngineStartEvent(fromObd: Boolean) {
        if (!fromObd && (liveHardwareObdActive || _telemetry.value.obdConnected || _telemetry.value.simulatorMode)) {
            return
        }
        val elapsed = SystemClock.elapsedRealtime()
        synchronized(VehicleRepository::class.java) {
            if (lastEngineStartEventElapsedMs > 0L && (elapsed - lastEngineStartEventElapsedMs) < ENGINE_EVENT_DEDUP_MS) {
                return
            }
            lastEngineStartEventElapsedMs = elapsed
            markGreetingPlayedLocked(elapsed)
        }
        _engineStartEventTick.value = System.currentTimeMillis()
    }

    private fun emitEngineOffEvent(fromObd: Boolean) {
        if (!fromObd && (liveHardwareObdActive || _telemetry.value.obdConnected || _telemetry.value.simulatorMode)) {
            return
        }
        val elapsed = SystemClock.elapsedRealtime()
        synchronized(VehicleRepository::class.java) {
            if (lastEngineOffEventElapsedMs > 0L && (elapsed - lastEngineOffEventElapsedMs) < ENGINE_EVENT_DEDUP_MS) {
                return
            }
            lastEngineOffEventElapsedMs = elapsed
        }
        _engineOffEventTick.value = System.currentTimeMillis()
    }

    fun notifyHeadUnitAccOn() {
        if (liveHardwareObdActive || _telemetry.value.obdConnected || _telemetry.value.simulatorMode) {
            return
        }
        // Driving guard: never fire an Engine-ON welcome greeting while the vehicle is already moving
        if (_telemetry.value.speedKmh >= 5) {
            return
        }
        val ctx = appContext
        if (ctx != null) {
            val sp = ctx.getSharedPreferences(ACC_STATE_PREFS, Context.MODE_PRIVATE)
            val nowElapsed = SystemClock.elapsedRealtime()
            val bootCount = readBootCount()
            val savedGreetingElapsed = sp.getLong(KEY_ACC_LAST_GREETING_ELAPSED_MS, 0L)
            val savedBootCount = sp.getInt(KEY_ACC_LAST_GREETING_BOOT_COUNT, -1)
            val offSinceGreeting = sp.getBoolean(KEY_ACC_OFF_SINCE_GREETING, false)
            val savedOffElapsed = sp.getLong(KEY_ACC_LAST_OFF_ELAPSED_MS, 0L)
            val isFreshBoot = savedGreetingElapsed <= 0L ||
                (bootCount >= 0 && savedBootCount >= 0 && bootCount != savedBootCount) ||
                nowElapsed < savedGreetingElapsed
            val hadRealOffCycle = offSinceGreeting &&
                savedOffElapsed > 0L &&
                (nowElapsed - savedOffElapsed) >= MIN_ACC_OFF_CYCLE_MS
            if (!isFreshBoot && !hadRealOffCycle) {
                return
            }
        }
        emitEngineStartEvent(fromObd = false)
    }

    fun notifyHeadUnitAccOff() {
        appContext?.getSharedPreferences(ACC_STATE_PREFS, Context.MODE_PRIVATE)?.let { sp ->
            val alreadyOff = sp.getBoolean(KEY_ACC_OFF_SINCE_GREETING, false)
            val offAt = sp.getLong(KEY_ACC_LAST_OFF_ELAPSED_MS, 0L)
            if (!alreadyOff || offAt <= 0L) {
                sp.edit()
                    .putLong(KEY_ACC_LAST_OFF_ELAPSED_MS, SystemClock.elapsedRealtime())
                    .putBoolean(KEY_ACC_OFF_SINCE_GREETING, true)
                    .apply()
            }
        }
        finalizeActiveTripOnExit()
        emitEngineOffEvent(fromObd = false)
    }

    private val _tripHistory = MutableStateFlow<List<TripRecord>>(
        prefs?.loadTripHistory() ?: emptyList()
    )
    val tripHistory: StateFlow<List<TripRecord>> = _tripHistory.asStateFlow()

    private val _activeTrip = MutableStateFlow<ActiveTripState?>(null)
    val activeTrip: StateFlow<ActiveTripState?> = _activeTrip.asStateFlow()

    private val _launcherSettings = MutableStateFlow(
        prefs?.loadLauncherSettings() ?: LauncherSettings()
    )
    val launcherSettings: StateFlow<LauncherSettings> = _launcherSettings.asStateFlow()

    private val initialPersistedWorkspace = prefs?.loadWidgetWorkspace()?.let { compactWidgetWorkspace(it) }
    private var widgetWorkspaceInitialized = initialPersistedWorkspace != null
    private val _widgetWorkspace = MutableStateFlow(
        initialPersistedWorkspace ?: defaultWidgetWorkspace(6)
    )
    val widgetWorkspace: StateFlow<WidgetWorkspaceState> = _widgetWorkspace.asStateFlow()

    private val _appDrawerPages = MutableStateFlow<List<List<AppDrawerSlot>>>(
        prefs?.loadAppDrawerPages() ?: emptyList()
    )
    val appDrawerPages: StateFlow<List<List<AppDrawerSlot>>> = _appDrawerPages.asStateFlow()

    private var simGpsStep = 0
    private var pinnedPackagesPrefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    init {
        IslandSignals.voiceButtonStyle.value = _telemetry.value.voiceButtonStyle
        pinnedPackagesPrefListener = prefs?.registerPinnedPackagesListener { latestPinned ->
            _launcherSettings.update { current ->
                if (current.pinnedPackages == latestPinned) current
                else current.copy(pinnedPackages = latestPinned)
            }
        }
    }

    private fun persistTelemetrySettings() {
        prefs?.saveTelemetrySettings(_telemetry.value)
    }

    private fun updateMaintenance(transform: (MaintenanceState) -> MaintenanceState) {
        _maintenance.update { current ->
            val next = transform(current)
            prefs?.saveMaintenanceState(next)
            next
        }
    }

    private fun currentSourceLabel(state: VehicleTelemetry = _telemetry.value): String =
        if (state.simulatorMode) "Simulator" else "USB OBD-II"

    fun toggleActivityLogPaused() {
        _activityLogPaused.update { !it }
    }

    fun clearErrorLogs() {
        _errorLogs.value = emptyList()
    }

    fun clearActivityLogs() {
        _activityLogs.value = emptyList()
    }

    fun recordActivity(entry: ObdActivityEntry) {
        if (_activityLogPaused.value) return
        _activityLogs.update { list ->
            (listOf(entry) + list).take(MAX_ACTIVITY_LOGS)
        }
    }

    fun recordError(entry: ObdErrorEntry) {
        _errorLogs.update { list ->
            (listOf(entry) + list).take(MAX_ERROR_LOGS)
        }
    }

    /**
     * Emits a real-time OBD-II TX/RX polling pair matching current telemetry.
     * Called periodically while the app is active so the Activity Log streams continuously.
     */
    fun emitRealtimePollingTick() {
        checkStaleGpsSpeed()
        checkGpsTripIdleTimeout()
        val state = _telemetry.value
        if (!state.obdConnected) return
        if (!liveHardwareObdActive && !state.simulatorMode) return

        // Unconditional background Odometer Auto-Sync from OBD-II speed (runs once odometer is synced)
        if (_maintenance.value.odometerSynced && state.rpm >= 400 && state.speedKmh > 0) {
            accumulatedTripKm += (state.speedKmh / 3600.0) * 1.5
            if (accumulatedTripKm >= 1.0) {
                val wholeKm = accumulatedTripKm.toInt()
                accumulatedTripKm -= wholeKm
                prefs?.saveOdometerFractionKm(accumulatedTripKm)
                updateMaintenance {
                    it.copy(
                        currentOdometerKm = it.currentOdometerKm + wholeKm,
                        odometerSource = OdometerSource.OBD
                    )
                }
            } else if (pollingCycleIndex % 10 == 0) {
                prefs?.saveOdometerFractionKm(accumulatedTripKm)
            }
        }

        // Accumulate active trip telemetry (1.5s interval) whenever engine is running
        accumulateActiveTripTick(state, deltaSec = 1.5f)

        if (liveHardwareObdActive) return
        if (_activityLogPaused.value) return

        val now = System.currentTimeMillis()
        val src = currentSourceLabel(state)

        when (pollingCycleIndex % 6) {
            0 -> {
                recordTxRx(
                    now = now,
                    pid = "010C",
                    parameterName = "Engine RPM",
                    txHeader = "7E0 (ECM)",
                    txFrame = "7E0 02 01 0C",
                    rxHeader = "7E8 (ECM)",
                    rxFrame = formatRpmFrame(state.rpm),
                    quickValue = "${state.rpm} RPM",
                    decodedDetail = "Engine speed ${state.rpm} RPM · Active Manual Gear: ${state.gear}",
                    formula = "((A * 256) + B) / 4",
                    source = src
                )
            }
            1 -> {
                recordTxRx(
                    now = now,
                    pid = "010D",
                    parameterName = "Vehicle Speed",
                    txHeader = "7E0 (ECM)",
                    txFrame = "7E0 02 01 0D",
                    rxHeader = "7E8 (ECM)",
                    rxFrame = formatSpeedFrame(state.speedKmh),
                    quickValue = "${state.speedKmh} km/h",
                    decodedDetail = "Vehicle speed ${state.speedKmh} km/h (Lock alarm threshold: ${state.speedLockAlarmThresholdKmh} km/h)",
                    formula = "Byte A (km/h)",
                    source = src
                )
            }
            2 -> {
                recordTxRx(
                    now = now,
                    pid = "0105",
                    parameterName = "Coolant Temperature",
                    txHeader = "7E0 (ECM)",
                    txFrame = "7E0 02 01 05",
                    rxHeader = "7E8 (ECM)",
                    rxFrame = formatCoolantFrame(state.coolantTempC),
                    quickValue = "${state.coolantTempC} °C",
                    decodedDetail = "Engine coolant temperature ${state.coolantTempC} °C (${if (state.isCoolantOverheat) "OVERHEAT" else "Normal"})",
                    formula = "Byte A - 40 (°C)",
                    source = src
                )
            }
            3 -> {
                val doorSummary = if (state.doors.anyDoorOpen) {
                    "${state.doors.openDoorNames().size} Open"
                } else {
                    "All Closed"
                }
                val lockSummary = if (state.centralLocked) "Locked" else "Unlocked"
                recordTxRx(
                    now = now,
                    pid = "2101",
                    parameterName = "BCM Doors & Lock",
                    txHeader = "770 (BCM)",
                    txFrame = "770 02 21 01",
                    rxHeader = "778 (BCM)",
                    rxFrame = formatBcmDoorFrame(state.doors, state.centralLocked),
                    quickValue = "$doorSummary · $lockSummary",
                    decodedDetail = "Doors: ${if (state.doors.anyDoorOpen) state.doors.openDoorNames().joinToString(", ") else "All Closed"} · Central Lock: $lockSummary",
                    formula = "Bitmask: FL=01 FR=02 RL=04 RR=08 TRK=10 | Lock=01",
                    source = src
                )
            }
            4 -> {
                val activeLights = summarizeLights(state.lights)
                recordTxRx(
                    now = now,
                    pid = "2102",
                    parameterName = "BCM Exterior Lights",
                    txHeader = "770 (BCM)",
                    txFrame = "770 02 21 02",
                    rxHeader = "778 (BCM)",
                    rxFrame = formatBcmLightFrame(state.lights),
                    quickValue = activeLights,
                    decodedDetail = "Exterior lamp state: $activeLights",
                    formula = "Bitmask: Park=01 Low=02 High=04 Fog=08 LT=10 RT=20 Haz=40 Brk=80",
                    source = src
                )
            }
            else -> {
                val voltStr = String.format("%.1f V", state.batteryVoltage)
                recordTxRx(
                    now = now,
                    pid = "ATRV",
                    parameterName = "Battery Voltage",
                    txHeader = "ELM327",
                    txFrame = "ATRV",
                    rxHeader = "ELM327",
                    rxFrame = String.format("%.1fV>", state.batteryVoltage),
                    quickValue = voltStr,
                    decodedDetail = "OBD-II Pin 16 battery voltage reading: $voltStr",
                    formula = "Adapter ADC voltage reading",
                    source = src
                )
            }
        }
        pollingCycleIndex = (pollingCycleIndex + 1) % 6
    }

    private fun recordTxRx(
        now: Long,
        pid: String,
        parameterName: String,
        txHeader: String,
        txFrame: String,
        rxHeader: String,
        rxFrame: String,
        quickValue: String,
        decodedDetail: String,
        formula: String,
        source: String
    ) {
        val tx = ObdActivityEntry(
            id = idSeq.getAndIncrement(),
            timestampMs = now,
            direction = ObdDirection.TX,
            pid = pid,
            parameterName = parameterName,
            quickValue = "Request $pid",
            ecuHeader = txHeader,
            rawFrame = txFrame,
            decodedDetail = "Polling request sent for $parameterName (PID $pid).",
            formula = formula,
            source = source
        )
        val rx = ObdActivityEntry(
            id = idSeq.getAndIncrement(),
            timestampMs = now + 18L,
            direction = ObdDirection.RX,
            pid = pid,
            parameterName = parameterName,
            quickValue = quickValue,
            ecuHeader = rxHeader,
            rawFrame = rxFrame,
            decodedDetail = decodedDetail,
            formula = formula,
            source = source
        )
        _activityLogs.update { list ->
            (listOf(rx, tx) + list).take(MAX_ACTIVITY_LOGS)
        }
    }

    /**
     * Injects a standard Kia Rio UB OBD-II Diagnostic Trouble Code (DTC) for simulator testing.
     */
    fun injectSimulatedDtc(dtcCode: String) {
        if (!_telemetry.value.simulatorMode) return
        val now = System.currentTimeMillis()
        val src = currentSourceLabel()
        val entry = when (dtcCode) {
            "P0300" -> ObdErrorEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                code = "P0300",
                title = "Random / Multiple Cylinder Misfire",
                subsystem = "ECM (7E0 / 7E8)",
                pid = "Mode 03 DTC",
                rawFrame = "7E8 04 43 01 03 00",
                severity = ObdErrorSeverity.CRITICAL,
                description = "Powertrain ECU detected irregular combustion misfires across multiple cylinders on 1.4L Gamma engine.",
                recommendedAction = "Inspect ignition coils, spark plugs, fuel injectors, and intake vacuum lines.",
                source = src
            )
            "P0118" -> ObdErrorEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                code = "P0118",
                title = "ECT Sensor Circuit High Input",
                subsystem = "ECM (7E0 / 7E8)",
                pid = "Mode 03 DTC",
                rawFrame = "7E8 04 43 01 01 18",
                severity = ObdErrorSeverity.CRITICAL,
                description = "Engine Coolant Temperature (ECT) sensor voltage exceeded upper specification (> 4.8V).",
                recommendedAction = "Check ECT sensor connector, wiring harness continuity, and coolant level.",
                source = src
            )
            "C1202" -> ObdErrorEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                code = "C1202",
                title = "ABS Front-Left Wheel Speed Sensor",
                subsystem = "ABS / ESC (7D1)",
                pid = "Mode 03 DTC",
                rawFrame = "7D9 04 43 01 52 02",
                severity = ObdErrorSeverity.WARNING,
                description = "Intermittent or invalid signal from Front-Left wheel speed sensor tone ring.",
                recommendedAction = "Clean wheel speed sensor tip and inspect front-left ABS wiring harness.",
                source = src
            )
            else -> ObdErrorEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                code = "B1213",
                title = "BCM Central Lock Actuator Fault",
                subsystem = "BCM (770 / 778)",
                pid = "Service 19 DTC",
                rawFrame = "778 05 59 02 92 13 08",
                severity = ObdErrorSeverity.WARNING,
                description = "Body Control Module detected delayed feedback from driver door central locking actuator.",
                recommendedAction = "Verify door lock actuator operation and check BCM fuse box relay.",
                source = src
            )
        }
        recordError(entry)
        recordActivity(
            ObdActivityEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                direction = ObdDirection.RX,
                pid = "03",
                parameterName = "Stored DTC Response",
                quickValue = "${entry.code} (${entry.severity.label})",
                ecuHeader = entry.subsystem,
                rawFrame = entry.rawFrame,
                decodedDetail = "${entry.code}: ${entry.title} — ${entry.description}",
                formula = "OBD-II Mode 03 / UDS 19 DTC Decode",
                source = src
            )
        )
    }

    private fun updateWithAutoWake(transform: (VehicleTelemetry) -> VehicleTelemetry) {
        _telemetry.update { current ->
            val hadAlertBefore = current.hasAnyCriticalAlert
            val next = transform(current)
            // Auto-expand dashboard from minimized state when a new critical alert triggers
            if (current.isMinimized && !hadAlertBefore && next.hasAnyCriticalAlert) {
                next.copy(isMinimized = false)
            } else {
                next
            }
        }
    }

    fun setSpeedAndRpm(speedKmh: Int, rpm: Int) {
        if (!_telemetry.value.simulatorMode) return
        val prev = _telemetry.value
        val clampedSpeed = speedKmh.coerceIn(0, 220)
        val clampedRpm = rpm.coerceIn(0, 7000)
        val gear = ObdCommandEngine.estimateManualGear(clampedSpeed, clampedRpm)
        updateWithAutoWake {
            it.copy(
                obdConnected = true,
                speedKmh = clampedSpeed,
                rpm = clampedRpm,
                gear = gear,
                coolantTempC = if (it.coolantTempC <= 0) 86 else it.coolantTempC,
                batteryVoltage = if (it.batteryVoltage <= 0f) 14.1f else it.batteryVoltage
            )
        }
        val next = _telemetry.value
        val now = System.currentTimeMillis()
        val src = currentSourceLabel(next)

        // Detect live Engine-OFF transition (running >= 500 RPM -> 0 RPM at 0 km/h)
        if (prev.rpm >= 500 && clampedRpm == 0 && clampedSpeed == 0) {
            finalizeActiveTrip()
            _engineOffEventTick.value = now
        }
        // Detect live Engine-START transition (stopped 0 RPM -> running >= 500 RPM)
        if (prev.rpm == 0 && clampedRpm >= 500) {
            startNewTripIfNeeded(now)
            _engineStartEventTick.value = now
        }
        recordActivity(
            ObdActivityEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                direction = ObdDirection.RX,
                pid = "010D",
                parameterName = "Vehicle Speed",
                quickValue = "$clampedSpeed km/h · $clampedRpm RPM",
                ecuHeader = "7E8 (ECM)",
                rawFrame = formatSpeedFrame(clampedSpeed),
                decodedDetail = "Speed $clampedSpeed km/h, RPM $clampedRpm, Estimated Gear: $gear",
                formula = "Speed=A | RPM=((A*256)+B)/4",
                source = src
            )
        )
        if (!prev.isSpeedUnlockAlarm && next.isSpeedUnlockAlarm) {
            recordError(
                ObdErrorEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    code = "B1610",
                    title = "Doors Unlocked at Speed",
                    subsystem = "BCM (770 / 778)",
                    pid = "Service 21 PID 01",
                    rawFrame = formatBcmDoorFrame(next.doors, next.centralLocked),
                    severity = ObdErrorSeverity.WARNING,
                    description = "Vehicle reached $clampedSpeed km/h (threshold ${next.speedLockAlarmThresholdKmh} km/h) with central door locks disengaged.",
                    recommendedAction = "Engage central door lock switch for passenger safety.",
                    source = src
                )
            )
        }
    }

    fun setCoolantTemp(tempC: Int) {
        if (!_telemetry.value.simulatorMode) return
        val prev = _telemetry.value
        val clamped = tempC.coerceIn(40, 130)
        updateWithAutoWake {
            it.copy(
                obdConnected = true,
                coolantTempC = clamped,
                batteryVoltage = if (it.batteryVoltage <= 0f) 14.1f else it.batteryVoltage
            )
        }
        val next = _telemetry.value
        val now = System.currentTimeMillis()
        val src = currentSourceLabel(next)
        recordActivity(
            ObdActivityEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                direction = ObdDirection.RX,
                pid = "0105",
                parameterName = "Coolant Temperature",
                quickValue = "$clamped °C",
                ecuHeader = "7E8 (ECM)",
                rawFrame = formatCoolantFrame(clamped),
                decodedDetail = "Engine coolant temperature updated to $clamped °C",
                formula = "Byte A - 40 (°C)",
                source = src
            )
        )
        if (!prev.isCoolantOverheat && next.isCoolantOverheat) {
            recordError(
                ObdErrorEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    code = "P0217",
                    title = "Engine Coolant Overtemperature",
                    subsystem = "ECM (7E0 / 7E8)",
                    pid = "PID 0105",
                    rawFrame = formatCoolantFrame(clamped),
                    severity = ObdErrorSeverity.CRITICAL,
                    description = "Engine coolant temperature reached $clamped °C (threshold ${next.coolantOverheatThresholdC} °C).",
                    recommendedAction = "Pull over safely, idle engine to cool down, and check radiator fan & coolant reservoir.",
                    source = src
                )
            )
        }
    }

    fun toggleCentralLock() {
        if (!_telemetry.value.simulatorMode) return
        updateWithAutoWake {
            it.copy(centralLocked = !it.centralLocked)
        }
        val next = _telemetry.value
        val now = System.currentTimeMillis()
        val src = currentSourceLabel(next)
        recordActivity(
            ObdActivityEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                direction = ObdDirection.RX,
                pid = "2101",
                parameterName = "BCM Central Lock",
                quickValue = if (next.centralLocked) "Doors Locked" else "Doors Unlocked",
                ecuHeader = "778 (BCM)",
                rawFrame = formatBcmDoorFrame(next.doors, next.centralLocked),
                decodedDetail = "Central lock state changed to ${if (next.centralLocked) "LOCKED (0x01)" else "UNLOCKED (0x00)"}.",
                formula = "Lock Byte & 0x01",
                source = src
            )
        )
    }

    fun toggleDoor(doorCode: String) {
        if (!_telemetry.value.simulatorMode) return
        updateWithAutoWake { state ->
            val d = state.doors
            val updated = when (doorCode) {
                "FL" -> d.copy(frontLeftOpen = !d.frontLeftOpen)
                "FR" -> d.copy(frontRightOpen = !d.frontRightOpen)
                "RL" -> d.copy(rearLeftOpen = !d.rearLeftOpen)
                "RR" -> d.copy(rearRightOpen = !d.rearRightOpen)
                "TRUNK" -> d.copy(trunkOpen = !d.trunkOpen)
                else -> d
            }
            state.copy(doors = updated)
        }
        val next = _telemetry.value
        val now = System.currentTimeMillis()
        val src = currentSourceLabel(next)
        val isNowOpen = when (doorCode) {
            "FL" -> next.doors.frontLeftOpen
            "FR" -> next.doors.frontRightOpen
            "RL" -> next.doors.rearLeftOpen
            "RR" -> next.doors.rearRightOpen
            "TRUNK" -> next.doors.trunkOpen
            else -> false
        }
        val doorLabel = when (doorCode) {
            "FL" -> "Front-Left Door (FL)"
            "FR" -> "Front-Right Door (FR)"
            "RL" -> "Rear-Left Door (RL)"
            "RR" -> "Rear-Right Door (RR)"
            "TRUNK" -> "Tailgate / Trunk"
            else -> doorCode
        }
        recordActivity(
            ObdActivityEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                direction = ObdDirection.RX,
                pid = "2101",
                parameterName = "BCM Door Switch",
                quickValue = "$doorCode ${if (isNowOpen) "OPEN" else "CLOSED"}",
                ecuHeader = "778 (BCM)",
                rawFrame = formatBcmDoorFrame(next.doors, next.centralLocked),
                decodedDetail = "$doorLabel switched to ${if (isNowOpen) "OPEN" else "CLOSED"}.",
                formula = "Bitmask: FL=01 FR=02 RL=04 RR=08 TRK=10",
                source = src
            )
        )
        if (isNowOpen) {
            val dtc = when (doorCode) {
                "FL" -> "B1600"
                "FR" -> "B1601"
                "RL" -> "B1602"
                "RR" -> "B1603"
                else -> "B1604"
            }
            recordError(
                ObdErrorEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    code = dtc,
                    title = "$doorLabel Ajar",
                    subsystem = "BCM (770 / 778)",
                    pid = "Service 21 PID 01",
                    rawFrame = formatBcmDoorFrame(next.doors, next.centralLocked),
                    severity = if (next.speedKmh > 3) ObdErrorSeverity.CRITICAL else ObdErrorSeverity.WARNING,
                    description = "$doorLabel switch reported open state at ${next.speedKmh} km/h.",
                    recommendedAction = "Ensure $doorLabel is closed securely.",
                    source = src
                )
            )
        }
    }

    fun setTpmsSignalAvailable(available: Boolean) {
        if (!_telemetry.value.simulatorMode) return
        _telemetry.update { it.copy(tpmsSignalAvailable = available) }
    }

    /** Last time each tire sensor reported (code -> epoch ms); used to detect a silent sensor. */
    private val tireLastSeenMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun tireLastSeenSnapshot(): Map<String, Long> = HashMap(tireLastSeenMs)

    fun setTirePressure(code: String, psi: Float) {
        if (!_telemetry.value.simulatorMode) return
        tireLastSeenMs[code] = System.currentTimeMillis()
        val prevTire = getTire(_telemetry.value.tpms, code)
        val clamped = psi.coerceIn(15.0f, 42.0f)
        updateWithAutoWake { state ->
            val t = state.tpms
            val updated = when (code) {
                "FL" -> t.copy(frontLeft = t.frontLeft.copy(pressurePsi = clamped))
                "FR" -> t.copy(frontRight = t.frontRight.copy(pressurePsi = clamped))
                "RL" -> t.copy(rearLeft = t.rearLeft.copy(pressurePsi = clamped))
                "RR" -> t.copy(rearRight = t.rearRight.copy(pressurePsi = clamped))
                else -> t
            }
            state.copy(tpms = updated, tpmsSignalAvailable = true)
        }
        val next = _telemetry.value
        val nextTire = getTire(next.tpms, code)
        val now = System.currentTimeMillis()
        val src = currentSourceLabel(next)
        val wasAlert = prevTire.isPressureAlert(next.tpmsLowThresholdPsi, next.tpmsHighThresholdPsi)
        val isAlert = nextTire.isPressureAlert(next.tpmsLowThresholdPsi, next.tpmsHighThresholdPsi)
        if (!wasAlert && isAlert) {
            val psiStr = String.format("%.1f PSI", clamped)
            val isLow = clamped < next.tpmsLowThresholdPsi
            recordError(
                ObdErrorEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    code = tpmsDtcCode(code),
                    title = "${nextTire.label} ${if (isLow) "Low" else "High"} Pressure",
                    subsystem = "TPMS Module",
                    pid = "Service 22 PID 01",
                    rawFrame = String.format("7A8 06 62 01 %02X %02X %02X 00", tpmsIndex(code), clamped.toInt(), nextTire.tempC),
                    severity = ObdErrorSeverity.WARNING,
                    description = "${nextTire.label} ($code) pressure is $psiStr (safe window ${next.tpmsLowThresholdPsi.toInt()}–${next.tpmsHighThresholdPsi.toInt()} PSI).",
                    recommendedAction = "Check ${nextTire.label} tire and adjust inflation pressure to 32 PSI.",
                    source = src
                )
            )
        }
    }

    fun setTireTemp(code: String, tempC: Int) {
        if (!_telemetry.value.simulatorMode) return
        tireLastSeenMs[code] = System.currentTimeMillis()
        val prevTire = getTire(_telemetry.value.tpms, code)
        val clampedTemp = tempC.coerceIn(20, 70)
        updateWithAutoWake { state ->
            val t = state.tpms
            val updated = when (code) {
                "FL" -> t.copy(frontLeft = t.frontLeft.copy(tempC = clampedTemp))
                "FR" -> t.copy(frontRight = t.frontRight.copy(tempC = clampedTemp))
                "RL" -> t.copy(rearLeft = t.rearLeft.copy(tempC = clampedTemp))
                "RR" -> t.copy(rearRight = t.rearRight.copy(tempC = clampedTemp))
                else -> t
            }
            state.copy(tpms = updated, tpmsSignalAvailable = true)
        }
        val next = _telemetry.value
        val nextTire = getTire(next.tpms, code)
        val now = System.currentTimeMillis()
        val src = currentSourceLabel(next)
        if (!prevTire.isTempAlert(next.tpmsHighTempC) && nextTire.isTempAlert(next.tpmsHighTempC)) {
            recordError(
                ObdErrorEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    code = tpmsDtcCode(code),
                    title = "${nextTire.label} High Tire Temp",
                    subsystem = "TPMS Module",
                    pid = "Service 22 PID 01",
                    rawFrame = String.format("7A8 06 62 01 %02X %02X %02X 00", tpmsIndex(code), nextTire.pressurePsi.toInt(), clampedTemp),
                    severity = ObdErrorSeverity.WARNING,
                    description = "${nextTire.label} ($code) temperature reached $clampedTemp °C (threshold ${next.tpmsHighTempC} °C).",
                    recommendedAction = "Reduce speed and inspect ${nextTire.label} tire & brake caliper for excessive heat.",
                    source = src
                )
            )
        }
    }

    // --- Live USB Hardware Integration (OBD-II USB & External USB TPMS) ---

    fun onLiveObdConnected(adapterSummary: String) {
        liveHardwareObdActive = true
        prefs?.setSimOdometerInjected(false)
        _telemetry.update {
            it.copy(
                obdConnected = true,
                simulatorMode = false
            )
        }
        recordActivity(
            ObdActivityEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = System.currentTimeMillis(),
                direction = ObdDirection.RX,
                pid = "ATZ",
                parameterName = "USB OBD-II Connected",
                quickValue = adapterSummary,
                ecuHeader = "ELM327 / CAN",
                rawFrame = "ATSP6 -> OK",
                decodedDetail = "Live USB OBD-II session active: $adapterSummary",
                formula = "ISO 15765-4 CAN (500 kbps)",
                source = "USB OBD-II"
            )
        )
    }

    fun onLiveObdDisconnected() {
        liveHardwareObdActive = false
        obdEngineWasRunning = false
        obdZeroRpmStreak = 0
        val prev = _telemetry.value
        if (prev.rpm >= 500) {
            finalizeActiveTrip()
        }
        _telemetry.update {
            it.copy(
                obdConnected = false,
                speedKmh = 0,
                rpm = 0,
                gear = "N"
            )
        }
    }

    fun applyLiveObdTelemetry(
        speedKmh: Int? = null,
        rpm: Int? = null,
        coolantTempC: Int? = null,
        batteryVoltage: Float? = null,
        rawFrame: String? = null,
        pid: String? = null
    ) {
        val prev = _telemetry.value
        updateWithAutoWake { state ->
            val nextSpeed = speedKmh?.coerceIn(0, 220) ?: state.speedKmh
            val nextRpm = rpm?.coerceIn(0, 7000) ?: state.rpm
            val nextGear = if (speedKmh != null || rpm != null) {
                ObdCommandEngine.estimateManualGear(nextSpeed, nextRpm)
            } else {
                state.gear
            }
            val nextCoolant = coolantTempC?.coerceIn(40, 130) ?: state.coolantTempC
            val nextVoltage = batteryVoltage?.let { ((it.coerceIn(6.0f, 18.0f) * 10f).toInt() / 10f) }
                ?: state.batteryVoltage

            state.copy(
                obdConnected = true,
                simulatorMode = false,
                speedKmh = nextSpeed,
                rpm = nextRpm,
                gear = nextGear,
                coolantTempC = nextCoolant,
                batteryVoltage = nextVoltage
            )
        }

        val next = _telemetry.value
        val now = System.currentTimeMillis()
        val src = "USB OBD-II"

        // Debounce 2 consecutive 0-RPM/0-speed readings so a brief OBD glitch at a traffic light
        // never triggers a false Engine-OFF reminder (idling at red lights is ~700-900 RPM).
        if (next.rpm >= 500) {
            if (!obdEngineWasRunning) {
                obdEngineWasRunning = true
                obdZeroRpmStreak = 0
                startNewTripIfNeeded(now)
                emitEngineStartEvent(fromObd = true)
            } else {
                obdZeroRpmStreak = 0
            }
        } else if (next.rpm == 0 && next.speedKmh == 0 && obdEngineWasRunning) {
            obdZeroRpmStreak++
            if (obdZeroRpmStreak >= 2) {
                obdEngineWasRunning = false
                obdZeroRpmStreak = 0
                finalizeActiveTrip()
                emitEngineOffEvent(fromObd = true)
            }
        }

        if (rawFrame != null && pid != null) {
            val (paramName, quickVal, formula) = when (pid) {
                "010C" -> Triple("Engine RPM", "${next.rpm} RPM", "((A * 256) + B) / 4")
                "010D" -> Triple("Vehicle Speed", "${next.speedKmh} km/h", "Byte A (km/h)")
                "0105" -> Triple("Coolant Temperature", "${next.coolantTempC} °C", "Byte A - 40 (°C)")
                "ATRV" -> Triple("Battery Voltage", String.format("%.1f V", next.batteryVoltage), "Adapter ADC voltage reading")
                else -> Triple("Live OBD Telemetry", "${next.speedKmh} km/h · ${next.rpm} RPM", "ISO 15765-4 CAN")
            }
            recordActivity(
                ObdActivityEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    direction = ObdDirection.RX,
                    pid = pid,
                    parameterName = paramName,
                    quickValue = quickVal,
                    ecuHeader = if (pid == "ATRV") "ELM327" else "7E8 (ECM)",
                    rawFrame = rawFrame,
                    decodedDetail = "$paramName live reading: $quickVal",
                    formula = formula,
                    source = src
                )
            )
        }

        if (!prev.isSpeedUnlockAlarm && next.isSpeedUnlockAlarm) {
            recordError(
                ObdErrorEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    code = "B1610",
                    title = "Doors Unlocked at Speed",
                    subsystem = "BCM (770 / 778)",
                    pid = "Service 21 PID 01",
                    rawFrame = formatBcmDoorFrame(next.doors, next.centralLocked),
                    severity = ObdErrorSeverity.WARNING,
                    description = "Vehicle reached ${next.speedKmh} km/h (threshold ${next.speedLockAlarmThresholdKmh} km/h) with central door locks disengaged.",
                    recommendedAction = "Engage central door lock switch for passenger safety.",
                    source = src
                )
            )
        }
        if (!prev.isCoolantOverheat && next.isCoolantOverheat) {
            recordError(
                ObdErrorEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    code = "P0217",
                    title = "Engine Coolant Overtemperature",
                    subsystem = "ECM (7E0 / 7E8)",
                    pid = "PID 0105",
                    rawFrame = rawFrame ?: formatCoolantFrame(next.coolantTempC),
                    severity = ObdErrorSeverity.CRITICAL,
                    description = "Engine coolant temperature reached ${next.coolantTempC} °C (threshold ${next.coolantOverheatThresholdC} °C).",
                    recommendedAction = "Pull over safely, idle engine to cool down, and check radiator fan & coolant reservoir.",
                    source = src
                )
            )
        }
        if (!prev.isBatteryLow && next.isBatteryLow) {
            val voltStr = String.format("%.1f V", next.batteryVoltage)
            recordError(
                ObdErrorEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    code = "P0562",
                    title = "System Voltage Low",
                    subsystem = "ECM / Charging System",
                    pid = "ATRV",
                    rawFrame = String.format("%.1fV>", next.batteryVoltage),
                    severity = ObdErrorSeverity.CRITICAL,
                    description = "Battery voltage dropped to $voltStr (at or below ${String.format("%.1f", next.batteryLowThresholdV)} V threshold).",
                    recommendedAction = "Inspect battery health, alternator charging output, and battery terminal clamps.",
                    source = src
                )
            )
        } else if (!prev.isBatteryHigh && next.isBatteryHigh) {
            val voltStr = String.format("%.1f V", next.batteryVoltage)
            recordError(
                ObdErrorEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    code = "P0563",
                    title = "System Voltage High",
                    subsystem = "ECM / Charging System",
                    pid = "ATRV",
                    rawFrame = String.format("%.1fV>", next.batteryVoltage),
                    severity = ObdErrorSeverity.CRITICAL,
                    description = "Battery voltage spiked to $voltStr (at or above ${String.format("%.1f", next.batteryHighThresholdV)} V threshold).",
                    recommendedAction = "Inspect alternator voltage regulator immediately to prevent ECU/module damage.",
                    source = src
                )
            )
        }
    }

    fun onLiveTpmsConnected(deviceLabel: String) {
        liveHardwareTpmsActive = true
        recordActivity(
            ObdActivityEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = System.currentTimeMillis(),
                direction = ObdDirection.RX,
                pid = "55AA",
                parameterName = "USB TPMS Receiver",
                quickValue = deviceLabel,
                ecuHeader = "TPMS USB",
                rawFrame = "55 AA 06 07 00 FE",
                decodedDetail = "External USB TPMS receiver active ($deviceLabel @ 19200 bps).",
                formula = "Header 0x55AA · 19200 bps",
                source = "TPMS USB"
            )
        )
    }

    fun onLiveTpmsDisconnected() {
        liveHardwareTpmsActive = false
        tireLastSeenMs.clear()
        synchronized(lastLoggedTpmsSignature) {
            lastLoggedTpmsSignature.clear()
        }
        _telemetry.update { it.copy(tpmsSignalAvailable = false) }
    }

    fun applyLiveTpmsReading(
        code: String,
        pressurePsi: Float,
        tempC: Int,
        rawHex: String
    ) {
        val prevTire = getTire(_telemetry.value.tpms, code)
        val clampedPsi = pressurePsi.coerceIn(0f, 65f)
        val clampedTemp = tempC.coerceIn(-20, 90)
        tireLastSeenMs[code] = System.currentTimeMillis()

        updateWithAutoWake { state ->
            val t = state.tpms
            val updated = when (code) {
                "FL" -> t.copy(frontLeft = t.frontLeft.copy(pressurePsi = clampedPsi, tempC = clampedTemp))
                "FR" -> t.copy(frontRight = t.frontRight.copy(pressurePsi = clampedPsi, tempC = clampedTemp))
                "RL" -> t.copy(rearLeft = t.rearLeft.copy(pressurePsi = clampedPsi, tempC = clampedTemp))
                "RR" -> t.copy(rearRight = t.rearRight.copy(pressurePsi = clampedPsi, tempC = clampedTemp))
                else -> t
            }
            state.copy(tpms = updated, tpmsSignalAvailable = true)
        }

        val next = _telemetry.value
        val nextTire = getTire(next.tpms, code)
        val now = System.currentTimeMillis()
        val src = "TPMS USB"
        val psiRounded = String.format("%.1f", clampedPsi)
        val signature = "$psiRounded|$clampedTemp"

        val shouldLog = synchronized(lastLoggedTpmsSignature) {
            if (lastLoggedTpmsSignature[code] == signature) {
                false
            } else {
                lastLoggedTpmsSignature[code] = signature
                true
            }
        }
        if (shouldLog) {
            recordActivity(
                ObdActivityEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    direction = ObdDirection.RX,
                    pid = "55AA",
                    parameterName = "${nextTire.label} ($code)",
                    quickValue = "$psiRounded PSI · $clampedTemp°C",
                    ecuHeader = "TPMS USB",
                    rawFrame = rawHex,
                    decodedDetail = "${nextTire.label} live sensor: $psiRounded PSI, $clampedTemp °C.",
                    formula = "P=raw*3.44kPa · T=raw-50°C",
                    source = src
                )
            )
        }

        val wasPressureAlert = prevTire.isPressureAlert(next.tpmsLowThresholdPsi, next.tpmsHighThresholdPsi)
        val isPressureAlert = nextTire.isPressureAlert(next.tpmsLowThresholdPsi, next.tpmsHighThresholdPsi)
        if (!wasPressureAlert && isPressureAlert) {
            val isLow = clampedPsi < next.tpmsLowThresholdPsi
            recordError(
                ObdErrorEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    code = tpmsDtcCode(code),
                    title = "${nextTire.label} ${if (isLow) "Low" else "High"} Pressure",
                    subsystem = "TPMS USB",
                    pid = "55AA",
                    rawFrame = rawHex,
                    severity = ObdErrorSeverity.WARNING,
                    description = "${nextTire.label} ($code) pressure is $psiRounded PSI (safe window ${next.tpmsLowThresholdPsi.toInt()}–${next.tpmsHighThresholdPsi.toInt()} PSI).",
                    recommendedAction = "Check ${nextTire.label} tire and adjust inflation pressure to 32 PSI.",
                    source = src
                )
            )
        }
        if (!prevTire.isTempAlert(next.tpmsHighTempC) && nextTire.isTempAlert(next.tpmsHighTempC)) {
            recordError(
                ObdErrorEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    code = tpmsDtcCode(code),
                    title = "${nextTire.label} High Tire Temp",
                    subsystem = "TPMS USB",
                    pid = "55AA",
                    rawFrame = rawHex,
                    severity = ObdErrorSeverity.WARNING,
                    description = "${nextTire.label} ($code) temperature reached $clampedTemp °C (threshold ${next.tpmsHighTempC} °C).",
                    recommendedAction = "Reduce speed and inspect ${nextTire.label} tire & brake caliper for excessive heat.",
                    source = src
                )
            )
        }
    }

    fun setPaintColor(color: KiaRioPaintColor) {
        _telemetry.update { it.copy(paintColor = color) }
        persistTelemetrySettings()
    }

    fun toggleLight(lightCode: String) {
        if (!_telemetry.value.simulatorMode) return
        _telemetry.update { state ->
            val l = state.lights
            val updated = when (lightCode) {
                "PARKING" -> l.copy(parkingLights = !l.parkingLights)
                "LOW_BEAM" -> l.copy(lowBeam = !l.lowBeam)
                "HIGH_BEAM" -> l.copy(highBeam = !l.highBeam)
                "FOG" -> l.copy(fogLights = !l.fogLights)
                "LEFT_TURN" -> {
                    val next = !l.leftTurn
                    l.copy(leftTurn = next, rightTurn = if (next) false else l.rightTurn)
                }
                "RIGHT_TURN" -> {
                    val next = !l.rightTurn
                    l.copy(rightTurn = next, leftTurn = if (next) false else l.leftTurn)
                }
                "HAZARD" -> l.copy(hazard = !l.hazard)
                "BRAKE" -> l.copy(brake = !l.brake)
                else -> l
            }
            state.copy(lights = updated)
        }
        val next = _telemetry.value
        val now = System.currentTimeMillis()
        recordActivity(
            ObdActivityEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                direction = ObdDirection.RX,
                pid = "2102",
                parameterName = "BCM Exterior Lights",
                quickValue = "$lightCode · ${summarizeLights(next.lights)}",
                ecuHeader = "778 (BCM)",
                rawFrame = formatBcmLightFrame(next.lights),
                decodedDetail = "Toggled $lightCode. Active lamps: ${summarizeLights(next.lights)}",
                formula = "Bitmask: Park=01 Low=02 High=04 Fog=08 LT=10 RT=20 Haz=40 Brk=80",
                source = currentSourceLabel(next)
            )
        )
    }

    fun setMinimized(minimized: Boolean) {
        _telemetry.update { it.copy(isMinimized = minimized) }
    }

    fun setSimulatorMode(enabled: Boolean) {
        if (!enabled) {
            if (_activeTrip.value?.isSimulated == true) {
                _activeTrip.value = null
            }
            if (!liveHardwareTpmsActive) {
                tireLastSeenMs.clear()
            }
            _telemetry.update { state ->
                val baseCleared = if (!liveHardwareObdActive) {
                    state.copy(
                        simulatorMode = false,
                        obdConnected = false,
                        speedKmh = 0,
                        rpm = 0,
                        coolantTempC = 0,
                        batteryVoltage = 0f,
                        gear = "N",
                        centralLocked = true,
                        doors = DoorState(),
                        lights = LightState()
                    )
                } else {
                    state.copy(simulatorMode = false)
                }
                if (!liveHardwareTpmsActive) {
                    baseCleared.copy(tpmsSignalAvailable = false)
                } else {
                    baseCleared
                }
            }
        } else {
            _telemetry.update { it.copy(simulatorMode = true) }
        }
    }

    fun toggleSimulatorMode() {
        setSimulatorMode(!_telemetry.value.simulatorMode)
    }

    fun updateGpsSpeed(speedKmh: Int, signalActive: Boolean) {
        val clamped = speedKmh.coerceIn(0, 220)
        lastGpsSpeedUpdateMs = if (signalActive) System.currentTimeMillis() else 0L
        _telemetry.update { state ->
            if (state.gpsSpeedKmh == clamped && state.gpsSignalActive == signalActive) state
            else state.copy(gpsSpeedKmh = clamped, gpsSignalActive = signalActive)
        }
    }

    fun updateLiveGpsPosition(lat: Double, lng: Double, bearingDeg: Float?, hasBearing: Boolean) {
        _telemetry.update { state ->
            val nextBearing = if (hasBearing && bearingDeg != null && bearingDeg.isFinite()) {
                ((bearingDeg % 360f) + 360f) % 360f
            } else {
                state.liveBearingDeg
            }
            val nextHasBearing = (hasBearing && bearingDeg != null && bearingDeg.isFinite()) || state.hasLiveBearing
            if (state.liveLatitude == lat &&
                state.liveLongitude == lng &&
                state.liveBearingDeg == nextBearing &&
                state.hasLiveBearing == nextHasBearing &&
                state.gpsSignalActive
            ) {
                state
            } else {
                state.copy(
                    liveLatitude = lat,
                    liveLongitude = lng,
                    liveBearingDeg = nextBearing,
                    hasLiveBearing = nextHasBearing,
                    gpsSignalActive = true
                )
            }
        }
    }

    private fun checkStaleGpsSpeed(nowMs: Long = System.currentTimeMillis()) {
        val state = _telemetry.value
        val lastSpeedAt = lastGpsSpeedUpdateMs
        if (!state.obdConnected && state.gpsSpeedKmh > 0 && lastSpeedAt > 0L && nowMs - lastSpeedAt >= GPS_SPEED_STALE_MS) {
            _telemetry.update { current ->
                if (!current.obdConnected && current.gpsSpeedKmh > 0) current.copy(gpsSpeedKmh = 0)
                else current
            }
        }
    }

    fun toggleAudioMute() {
        _telemetry.update { it.copy(audioAlarmMuted = !it.audioAlarmMuted) }
        persistTelemetrySettings()
    }

    fun setEngineOffVoiceReminderEnabled(enabled: Boolean) {
        _telemetry.update { it.copy(engineOffVoiceReminderEnabled = enabled) }
        persistTelemetrySettings()
    }

    fun setWelcomeSoundMode(mode: WelcomeSoundMode) {
        _telemetry.update { it.copy(welcomeSoundMode = mode) }
        persistTelemetrySettings()
    }

    fun setVoiceSttMode(mode: VoiceSttMode) {
        _telemetry.update { it.copy(voiceSttMode = mode) }
        persistTelemetrySettings()
    }

    fun setVoiceButtonStyle(style: VoiceButtonStyle) {
        _telemetry.update { it.copy(voiceButtonStyle = style) }
        IslandSignals.voiceButtonStyle.value = style
        persistTelemetrySettings()
    }

    fun setTripRecordingEnabled(enabled: Boolean) {
        _telemetry.update { it.copy(tripRecordingEnabled = enabled) }
        if (!enabled) {
            val endOverride = if (!_telemetry.value.obdConnected) {
                lastGpsMovementMs.takeIf { it > 0L }
            } else null
            finalizeActiveTrip(endTimeOverrideMs = endOverride)
            _activeTrip.value = null
            lastGpsMovementMs = 0L
        }
        persistTelemetrySettings()
    }

    fun setTopBarBrandLogo(logo: id.bangsadigital.riosense.model.TopBarBrandLogo) {
        _telemetry.update { it.copy(topBarBrandLogo = logo) }
        persistTelemetrySettings()
    }

    fun setRoadEffectEnabled(enabled: Boolean) {
        _telemetry.update { it.copy(roadEffectEnabled = enabled) }
        persistTelemetrySettings()
    }

    fun setHomeStageBackdropMode(mode: HomeStageBackdropMode) {
        _telemetry.update { it.copy(homeStageBackdropMode = mode) }
        persistTelemetrySettings()
    }

    fun toggleLiveMapPoiCategory(category: MapPoiCategory) {
        _telemetry.update { current ->
            val next = if (category in current.liveMapPoiCategories) {
                current.liveMapPoiCategories - category
            } else {
                current.liveMapPoiCategories + category
            }
            current.copy(liveMapPoiCategories = next)
        }
        persistTelemetrySettings()
    }

    fun loadSampleTrips() {
        seedSimulatedTrips()
    }

    fun seedSimulatedTrips() {
        if (!_telemetry.value.simulatorMode) return
        val samples = TripSampleSeeder.defaultShowcaseTrips()
        _tripHistory.update { existing ->
            val realTrips = existing.filterNot {
                it.id.startsWith("sim_trip_") || it.id.startsWith("demo_trip_")
            }
            val updated = (samples + realTrips).take(500)
            prefs?.saveTripHistory(updated)
            updated
        }
    }

    fun seedSimulatedServiceRecords() {
        if (!_telemetry.value.simulatorMode) return
        val nowMs = System.currentTimeMillis()
        val dayMs = TimeUnit.DAYS.toMillis(1)
        val simRecordsByPart: Map<String, List<ServiceRecord>> = mapOf(
            "engine_oil" to listOf(
                ServiceRecord(
                    id = "sim_srv_oil_1",
                    dateMs = nowMs - 170L * dayMs,
                    odometerKm = 75_820,
                    costIdr = 685_000L,
                    note = "Simulasi: Oli 5W-30 Full Synthetic + Filter Oli OEM"
                ),
                ServiceRecord(
                    id = "sim_srv_oil_2",
                    dateMs = nowMs - 350L * dayMs,
                    odometerKm = 65_900,
                    costIdr = 650_000L,
                    note = "Simulasi: Servis berkala 10.000 km"
                )
            ),
            "air_cabin_filter" to listOf(
                ServiceRecord(
                    id = "sim_srv_air_1",
                    dateMs = nowMs - 395L * dayMs,
                    odometerKm = 64_100,
                    costIdr = 290_000L,
                    note = "Simulasi: Filter Udara & Filter AC Kabin"
                )
            ),
            "ac_service" to listOf(
                ServiceRecord(
                    id = "sim_srv_ac_1",
                    dateMs = nowMs - 110L * dayMs,
                    odometerKm = 80_200,
                    costIdr = 420_000L,
                    note = "Simulasi: Flushing freon & cuci evaporator"
                )
            ),
            "brake_pads" to listOf(
                ServiceRecord(
                    id = "sim_srv_brake_1",
                    dateMs = nowMs - 280L * dayMs,
                    odometerKm = 71_000,
                    costIdr = 780_000L,
                    note = "Simulasi: Kampas rem depan + minyak rem DOT 4"
                )
            ),
            "battery" to listOf(
                ServiceRecord(
                    id = "sim_srv_batt_1",
                    dateMs = nowMs - 240L * dayMs,
                    odometerKm = 73_500,
                    costIdr = 1_150_000L,
                    note = "Simulasi: Aki MF 45Ah"
                )
            ),
            "tire_rotation" to listOf(
                ServiceRecord(
                    id = "sim_srv_rot_1",
                    dateMs = nowMs - 65L * dayMs,
                    odometerKm = 82_600,
                    costIdr = 250_000L,
                    note = "Simulasi: Rotasi ban, spooring & balancing"
                )
            )
        )

        updateMaintenance { state ->
            val needSimOdo = !state.odometerSynced || state.currentOdometerKm <= 0
            if (needSimOdo) {
                prefs?.setSimOdometerInjected(true)
            }
            val nextOdo = if (needSimOdo) 85_420 else state.currentOdometerKm
            val nextSource = if (needSimOdo) OdometerSource.OBD else state.odometerSource
            val updatedItems = state.items.map { item ->
                val simList = simRecordsByPart[item.id]
                if (simList != null) {
                    val realHistory = item.history.filterNot { it.id.startsWith("sim_srv_") }
                    val merged = (simList + realHistory).sortedByDescending { it.dateMs }
                    val latest = merged.firstOrNull()
                    item.copy(
                        lastServiceDateMs = latest?.dateMs ?: 0L,
                        lastServiceOdometerKm = latest?.odometerKm ?: 0,
                        history = merged
                    )
                } else {
                    item
                }
            }
            state.copy(
                currentOdometerKm = nextOdo,
                odometerSynced = state.odometerSynced || needSimOdo,
                odometerSource = nextSource,
                items = updatedItems
            )
        }
    }

    fun isSimOdometerInjected(): Boolean = prefs?.isSimOdometerInjected() == true

    fun clearAllSimulatorData(): SimulatorClearReport {
        var tripsRemoved = 0
        _tripHistory.update { existing ->
            val realTrips = existing.filterNot {
                val isSim = it.id.startsWith("sim_trip_") || it.id.startsWith("demo_trip_")
                if (isSim) tripsRemoved++
                isSim
            }
            prefs?.saveTripHistory(realTrips)
            realTrips
        }
        if (_activeTrip.value?.isSimulated == true) {
            _activeTrip.value = null
            lastGpsMovementMs = 0L
        }

        var serviceRecordsRemoved = 0
        var odometerReset = false
        updateMaintenance { state ->
            val cleanedItems = state.items
                .filterNot { it.id.startsWith("sim_custom_") }
                .map { item ->
                    val remaining = item.history.filterNot { rec ->
                        val isSim = rec.id.startsWith("sim_srv_")
                        if (isSim) serviceRecordsRemoved++
                        isSim
                    }
                    if (remaining.size != item.history.size) {
                        val latest = remaining.firstOrNull()
                        item.copy(
                            lastServiceDateMs = latest?.dateMs ?: 0L,
                            lastServiceOdometerKm = latest?.odometerKm ?: 0,
                            history = remaining
                        )
                    } else {
                        item
                    }
                }
            val shouldResetOdo = prefs?.isSimOdometerInjected() == true ||
                (!liveHardwareObdActive && state.odometerSource == OdometerSource.OBD)
            if (shouldResetOdo) {
                odometerReset = true
                accumulatedTripKm = 0.0
                dismissedConflictObdKm = null
                prefs?.saveOdometerFractionKm(0.0)
                prefs?.setSimOdometerInjected(false)
            }
            state.copy(
                currentOdometerKm = if (shouldResetOdo) 0 else state.currentOdometerKm,
                odometerSynced = if (shouldResetOdo) false else state.odometerSynced,
                odometerSource = if (shouldResetOdo) OdometerSource.UNSYNCED else state.odometerSource,
                pendingObdOdometerKm = if (!liveHardwareObdActive) null else state.pendingObdOdometerKm,
                items = cleanedItems
            )
        }

        var logsRemoved = 0
        _activityLogs.update { list ->
            val kept = list.filterNot { entry ->
                val isSim = entry.source == "Simulator"
                if (isSim) logsRemoved++
                isSim
            }
            kept
        }
        _errorLogs.update { list ->
            val kept = list.filterNot { entry ->
                val isSim = entry.source == "Simulator"
                if (isSim) logsRemoved++
                isSim
            }
            kept
        }

        if (!liveHardwareTpmsActive) {
            tireLastSeenMs.clear()
        }
        _telemetry.update { state ->
            val cleaned = if (!liveHardwareObdActive) {
                state.copy(
                    obdConnected = false,
                    speedKmh = 0,
                    rpm = 0,
                    coolantTempC = 0,
                    batteryVoltage = 0f,
                    gear = "N",
                    centralLocked = true,
                    doors = DoorState(),
                    lights = LightState()
                )
            } else {
                state
            }
            if (!liveHardwareTpmsActive) {
                cleaned.copy(tpmsSignalAvailable = false)
            } else {
                cleaned
            }
        }
        IslandSignals.deviceStatus.value = null

        return SimulatorClearReport(
            tripsRemoved = tripsRemoved,
            serviceRecordsRemoved = serviceRecordsRemoved,
            logsRemoved = logsRemoved,
            odometerReset = odometerReset
        )
    }

    fun recordGpsUpdate(point: TripRoutePoint, deltaKm: Float) {
        val state = _telemetry.value
        if (state.tripRecordingEnabled) {
            val obdOrSimDriving = state.obdConnected && state.rpm >= 400
            val gpsDrivenTrip = !obdOrSimDriving
            val now = System.currentTimeMillis()
            val splitPreviousTrip = if (gpsDrivenTrip) checkGpsTripIdleTimeout(now) else false
            val effectiveDeltaKm = if (splitPreviousTrip) 0f else deltaKm.coerceAtLeast(0f)
            val isRealMove = effectiveDeltaKm >= 0.008f ||
                point.speedKmh >= 3 ||
                (splitPreviousTrip && (deltaKm >= 0.015f || point.speedKmh >= 5))

            val current = _activeTrip.value ?: if (gpsDrivenTrip && isRealMove) {
                lastGpsMovementMs = now
                ActiveTripState(
                    startTimeMs = now,
                    maxCoolantTempC = state.coolantTempC,
                    minBatteryV = state.batteryVoltage
                )
            } else null

            if (current != null) {
                if (gpsDrivenTrip && isRealMove) {
                    lastGpsMovementMs = now
                }
                val speed = if (point.speedKmh > 0) point.speedKmh else state.speedKmh
                val updatedPoints = if (current.routePoints.size < 1200) {
                    current.routePoints + point.copy(speedKmh = speed)
                } else {
                    current.routePoints
                }
                _activeTrip.value = if (gpsDrivenTrip) {
                    current.copy(
                        distanceKm = current.distanceKm + effectiveDeltaKm,
                        durationSec = ((now - current.startTimeMs) / 1000L).coerceAtLeast(1L),
                        maxSpeedKmh = maxOf(current.maxSpeedKmh, point.speedKmh),
                        routePoints = updatedPoints
                    )
                } else {
                    current.copy(routePoints = updatedPoints)
                }
            }
        }

        // Fallback GPS distance accumulation when OBD is disconnected and user already synced initial ODO
        if (!state.obdConnected && _maintenance.value.odometerSynced && deltaKm > 0f && deltaKm <= 25.0f) {
            accumulatedTripKm += deltaKm.toDouble()
            if (accumulatedTripKm >= 1.0) {
                val wholeKm = accumulatedTripKm.toInt()
                accumulatedTripKm -= wholeKm
                prefs?.saveOdometerFractionKm(accumulatedTripKm)
                updateMaintenance {
                    it.copy(
                        currentOdometerKm = (it.currentOdometerKm + wholeKm).coerceIn(0, 999_999),
                        odometerSource = OdometerSource.MANUAL_GPS
                    )
                }
            } else if ((accumulatedTripKm * 10).toInt() != ((accumulatedTripKm - deltaKm) * 10).toInt()) {
                prefs?.saveOdometerFractionKm(accumulatedTripKm)
            }
        }
    }

    fun deleteTrip(tripId: String) {
        _tripHistory.update { list ->
            val updated = list.filterNot { it.id == tripId }
            prefs?.saveTripHistory(updated)
            updated
        }
    }

    fun clearTripHistory() {
        _tripHistory.value = emptyList()
        prefs?.saveTripHistory(emptyList())
    }

    private fun startNewTripIfNeeded(nowMs: Long) {
        if (!_telemetry.value.tripRecordingEnabled) return
        if (_activeTrip.value != null) return
        val state = _telemetry.value
        val simulated = !liveHardwareObdActive && state.simulatorMode
        simGpsStep = 0
        _activeTrip.value = ActiveTripState(
            startTimeMs = nowMs,
            isSimulated = simulated,
            maxCoolantTempC = state.coolantTempC,
            minBatteryV = state.batteryVoltage
        )
    }

    private fun accumulateActiveTripTick(state: VehicleTelemetry, deltaSec: Float) {
        if (!state.tripRecordingEnabled) return
        if (state.rpm < 400) return
        val now = System.currentTimeMillis()
        val simulated = !liveHardwareObdActive && state.simulatorMode
        val current = _activeTrip.value ?: ActiveTripState(
            startTimeMs = now,
            isSimulated = simulated,
            maxCoolantTempC = state.coolantTempC,
            minBatteryV = state.batteryVoltage
        )

        val deltaKm = (state.speedKmh / 3600f) * deltaSec
        val isIdle = state.speedKmh <= 2
        // Realistic Kia Rio 1.4L Gamma fuel burn estimate (L/s): ~0.8 L/h idle, ~6.5-8.5 L/100km cruising
        val fuelRateLph = if (isIdle) 0.85f else (2.4f + (state.rpm / 1000f) * 1.45f)
        val deltaFuelL = (fuelRateLph / 3600f) * deltaSec

        var updatedPoints = current.routePoints
        if (state.simulatorMode && state.speedKmh > 5 && updatedPoints.size < 400) {
            simGpsStep++
            val baseLat = -7.7828 + simGpsStep * 0.00055
            val baseLng = 110.3670 + kotlin.math.sin(simGpsStep * 0.35) * 0.0012 + simGpsStep * 0.0003
            updatedPoints = updatedPoints + TripRoutePoint(baseLat, baseLng, state.speedKmh)
        } else if (isIdle && updatedPoints.isNotEmpty() && updatedPoints.size < 1200) {
            // Capture traffic-light / intersection stop once per stop transition for realistic replay
            val lastPt = updatedPoints.last()
            if (lastPt.speedKmh > 2) {
                updatedPoints = updatedPoints + lastPt.copy(speedKmh = 0)
            }
        }

        _activeTrip.value = current.copy(
            distanceKm = current.distanceKm + deltaKm,
            durationSec = ((now - current.startTimeMs) / 1000L).coerceAtLeast(1L),
            idleSec = current.idleSec + if (isIdle) deltaSec.toLong().coerceAtLeast(1L) else 0L,
            maxSpeedKmh = maxOf(current.maxSpeedKmh, state.speedKmh),
            maxRpm = maxOf(current.maxRpm, state.rpm),
            maxCoolantTempC = maxOf(current.maxCoolantTempC, state.coolantTempC),
            minBatteryV = minOf(current.minBatteryV, state.batteryVoltage),
            estimatedFuelLiters = current.estimatedFuelLiters + deltaFuelL,
            routePoints = updatedPoints
        )
    }

    /**
     * Auto-closes an active pure-GPS trip after 10 minutes with no movement so parked stops
     * split naturally into separate Trip History records without needing OBD-II.
     */
    fun checkGpsTripIdleTimeout(nowMs: Long = System.currentTimeMillis()): Boolean {
        val state = _telemetry.value
        if (state.obdConnected && state.rpm >= 400) return false
        val active = _activeTrip.value ?: return false
        if (active.isSimulated) return false
        val lastMove = lastGpsMovementMs
        if (lastMove <= 0L || nowMs - lastMove < GPS_TRIP_IDLE_FINISH_MS) return false

        val endOverride = lastMove.coerceAtLeast(active.startTimeMs + 1_000L)
        if (active.distanceKm >= MIN_GPS_AUTO_SAVE_KM) {
            finalizeActiveTrip(endTimeOverrideMs = endOverride)
        } else {
            _activeTrip.value = null
        }
        lastGpsMovementMs = 0L
        return true
    }

    /**
     * Saves any meaningful in-progress trip when RioSense is closed or the Head Unit shuts down.
     */
    fun finalizeActiveTripOnExit() {
        val active = _activeTrip.value ?: return
        val state = _telemetry.value
        if (!state.obdConnected) {
            if (active.distanceKm >= MIN_GPS_EXIT_SAVE_KM) {
                val endOverride = lastGpsMovementMs.takeIf { it > active.startTimeMs }
                finalizeActiveTrip(endTimeOverrideMs = endOverride)
            } else {
                _activeTrip.value = null
            }
            lastGpsMovementMs = 0L
        } else {
            finalizeActiveTrip()
        }
    }

    private fun finalizeActiveTrip(endTimeOverrideMs: Long? = null) {
        val active = _activeTrip.value ?: return
        _activeTrip.value = null
        lastGpsMovementMs = 0L
        val endMs = (endTimeOverrideMs ?: System.currentTimeMillis()).coerceAtLeast(active.startTimeMs + 1_000L)
        val durationSec = ((endMs - active.startTimeMs) / 1000L).coerceAtLeast(1L)
        if (durationSec < 5L && active.distanceKm < 0.05f) return

        val avgSpeed = if (durationSec > 0L) (active.distanceKm / (durationSec / 3600f)) else 0f
        val startPt = active.routePoints.firstOrNull()
        val endPt = active.routePoints.lastOrNull()
        val startLbl = if (startPt != null) String.format("%.3f, %.3f", startPt.lat, startPt.lng) else "Start"
        val endLbl = if (endPt != null) String.format("%.3f, %.3f", endPt.lat, endPt.lng) else "Finish"

        val record = TripRecord(
            id = if (active.isSimulated) "sim_trip_${UUID.randomUUID().toString().take(8)}" else UUID.randomUUID().toString(),
            startTimeMs = active.startTimeMs,
            endTimeMs = endMs,
            distanceKm = active.distanceKm,
            durationSec = durationSec,
            idleSec = active.idleSec,
            avgSpeedKmh = avgSpeed,
            maxSpeedKmh = active.maxSpeedKmh,
            maxRpm = active.maxRpm,
            maxCoolantTempC = active.maxCoolantTempC,
            minBatteryV = active.minBatteryV,
            estimatedFuelLiters = active.estimatedFuelLiters,
            startLabel = startLbl,
            endLabel = endLbl,
            routePoints = active.routePoints
        )
        _tripHistory.update { list ->
            val updated = (listOf(record) + list).take(500)
            prefs?.saveTripHistory(updated)
            updated
        }
        prefs?.saveMaintenanceState(_maintenance.value)
    }

    /**
     * Simulates starting the Kia Rio engine (RPM -> 820, Speed -> 0, Battery -> 14.2V)
     * and triggers the time-of-day Welcome Greeting sound.
     */
    fun simulateEngineStart() {
        if (!_telemetry.value.simulatorMode) return
        val now = System.currentTimeMillis()
        _telemetry.update {
            it.copy(
                obdConnected = true,
                speedKmh = 0,
                rpm = 820,
                gear = "N",
                coolantTempC = if (it.coolantTempC <= 0) 84 else it.coolantTempC,
                batteryVoltage = 14.2f
            )
        }
        val next = _telemetry.value
        recordActivity(
            ObdActivityEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                direction = ObdDirection.RX,
                pid = "010C",
                parameterName = "Engine RPM (Ignition START)",
                quickValue = "820 RPM · 14.2 V",
                ecuHeader = "7E8 (ECM)",
                rawFrame = formatRpmFrame(820),
                decodedDetail = "Engine started (820 RPM idle, 14.2V charging). Triggering Welcome Greeting (${next.welcomeSoundMode.name}).",
                formula = "((A * 256) + B) / 4",
                source = currentSourceLabel(next)
            )
        )
        startNewTripIfNeeded(now)
        _engineStartEventTick.value = now
    }

    /**
     * Simulates turning the Kia Rio ignition/engine OFF (RPM -> 0, Speed -> 0, Battery -> 12.4V)
     * and fires the Engine-OFF Voice Reminder event immediately for testing.
     */
    fun simulateEngineOff() {
        if (!_telemetry.value.simulatorMode) return
        val now = System.currentTimeMillis()
        finalizeActiveTrip()
        _telemetry.update {
            it.copy(
                obdConnected = true,
                speedKmh = 0,
                rpm = 0,
                gear = "N",
                batteryVoltage = 12.4f
            )
        }
        val next = _telemetry.value
        recordActivity(
            ObdActivityEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                direction = ObdDirection.RX,
                pid = "010C",
                parameterName = "Engine RPM (Ignition OFF)",
                quickValue = "0 RPM · 12.4 V",
                ecuHeader = "7E8 (ECM)",
                rawFrame = "7E8 04 41 0C 00 00",
                decodedDetail = "Engine stopped (0 RPM, 0 km/h, 12.4V). Triggering Engine-OFF voice safety reminder.",
                formula = "((A * 256) + B) / 4",
                source = currentSourceLabel(next)
            )
        )
        _engineOffEventTick.value = now
    }

    fun setSpeedLockThreshold(kmh: Int) {
        updateWithAutoWake {
            it.copy(speedLockAlarmThresholdKmh = kmh.coerceIn(10, 60))
        }
        persistTelemetrySettings()
    }

    fun setTpmsLowThreshold(psi: Float) {
        updateWithAutoWake {
            val clamped = ((psi.coerceIn(18f, 32f) * 2f).toInt() / 2f)
            it.copy(tpmsLowThresholdPsi = clamped)
        }
        persistTelemetrySettings()
    }

    fun setTpmsHighThreshold(psi: Float) {
        updateWithAutoWake {
            val clamped = ((psi.coerceIn(34f, 45f) * 2f).toInt() / 2f)
            it.copy(tpmsHighThresholdPsi = clamped)
        }
        persistTelemetrySettings()
    }

    fun setTpmsHighTempThreshold(tempC: Int) {
        updateWithAutoWake {
            it.copy(tpmsHighTempC = tempC.coerceIn(35, 65))
        }
        persistTelemetrySettings()
    }

    fun setCoolantOverheatThreshold(tempC: Int) {
        updateWithAutoWake {
            it.copy(coolantOverheatThresholdC = tempC.coerceIn(92, 118))
        }
        persistTelemetrySettings()
    }

    fun setBatteryLowThreshold(volts: Float) {
        updateWithAutoWake {
            val clamped = ((volts.coerceIn(10.5f, 12.6f) * 10f).toInt() / 10f)
            it.copy(batteryLowThresholdV = clamped)
        }
        persistTelemetrySettings()
    }

    fun setBatteryHighThreshold(volts: Float) {
        updateWithAutoWake {
            val clamped = ((volts.coerceIn(14.4f, 16.0f) * 10f).toInt() / 10f)
            it.copy(batteryHighThresholdV = clamped)
        }
        persistTelemetrySettings()
    }

    /**
     * Updates simulated or live OBD-II Pin 16 battery voltage and logs alert transitions.
     */
    fun setBatteryVoltage(volts: Float) {
        if (!_telemetry.value.simulatorMode) return
        val prev = _telemetry.value
        val clamped = ((volts.coerceIn(10.0f, 16.0f) * 10f).toInt() / 10f)
        updateWithAutoWake {
            it.copy(
                obdConnected = true,
                batteryVoltage = clamped,
                coolantTempC = if (it.coolantTempC <= 0) 88 else it.coolantTempC
            )
        }
        val next = _telemetry.value
        val now = System.currentTimeMillis()
        val src = currentSourceLabel(next)
        val voltStr = String.format("%.1f V", clamped)
        recordActivity(
            ObdActivityEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                direction = ObdDirection.RX,
                pid = "ATRV",
                parameterName = "Battery Voltage",
                quickValue = voltStr,
                ecuHeader = "ELM327",
                rawFrame = String.format("%.1fV>", clamped),
                decodedDetail = "Battery voltage updated to $voltStr (safe window ${String.format("%.1f", next.batteryLowThresholdV)}–${String.format("%.1f", next.batteryHighThresholdV)} V).",
                formula = "Adapter ADC voltage reading",
                source = src
            )
        )
        if (!prev.isBatteryLow && next.isBatteryLow) {
            recordError(
                ObdErrorEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    code = "P0562",
                    title = "System Voltage Low",
                    subsystem = "ECM / Charging System",
                    pid = "ATRV",
                    rawFrame = String.format("%.1fV>", clamped),
                    severity = ObdErrorSeverity.CRITICAL,
                    description = "Battery voltage dropped to $voltStr (at or below ${String.format("%.1f", next.batteryLowThresholdV)} V threshold).",
                    recommendedAction = "Inspect battery health, alternator charging output, and battery terminal clamps.",
                    source = src
                )
            )
        } else if (!prev.isBatteryHigh && next.isBatteryHigh) {
            recordError(
                ObdErrorEntry(
                    id = idSeq.getAndIncrement(),
                    timestampMs = now,
                    code = "P0563",
                    title = "System Voltage High",
                    subsystem = "ECM / Charging System",
                    pid = "ATRV",
                    rawFrame = String.format("%.1fV>", clamped),
                    severity = ObdErrorSeverity.CRITICAL,
                    description = "Battery voltage spiked to $voltStr (at or above ${String.format("%.1f", next.batteryHighThresholdV)} V threshold).",
                    recommendedAction = "Have alternator voltage regulator checked to prevent ECU/lamp overvoltage damage.",
                    source = src
                )
            )
        }
    }

    /**
     * Restores all alarm thresholds to Kia Rio UB recommended standard defaults and persists them.
     */
    fun resetAlertSettingsToStandard() {
        updateWithAutoWake {
            it.copy(
                speedLockAlarmThresholdKmh = VehicleTelemetry.DEFAULT_SPEED_LOCK_THRESHOLD_KMH,
                tpmsLowThresholdPsi = VehicleTelemetry.DEFAULT_TPMS_LOW_PSI,
                tpmsHighThresholdPsi = VehicleTelemetry.DEFAULT_TPMS_HIGH_PSI,
                tpmsHighTempC = VehicleTelemetry.DEFAULT_TPMS_HIGH_TEMP_C,
                coolantOverheatThresholdC = VehicleTelemetry.DEFAULT_COOLANT_OVERHEAT_C,
                batteryLowThresholdV = VehicleTelemetry.DEFAULT_BATTERY_LOW_V,
                batteryHighThresholdV = VehicleTelemetry.DEFAULT_BATTERY_HIGH_V
            )
        }
        persistTelemetrySettings()
    }

    // --- Fast-Moving Parts & Maintenance Reminder Management (Persisted Locally) ---

    fun updateOdometerKm(odometerKm: Int) {
        val clamped = odometerKm.coerceIn(0, 999_999)
        accumulatedTripKm = 0.0
        dismissedConflictObdKm = null
        prefs?.saveOdometerFractionKm(0.0)
        prefs?.setSimOdometerInjected(false)
        updateMaintenance {
            it.copy(
                currentOdometerKm = clamped,
                odometerSynced = clamped > 0,
                odometerSource = if (clamped > 0) OdometerSource.MANUAL_GPS else OdometerSource.UNSYNCED,
                pendingObdOdometerKm = null
            )
        }
    }

    /**
     * Handles an authoritative total odometer reading parsed from OBD-II (PID 01A6 / CLU 7C6).
     * Auto-fills when unsynced, auto-updates if OBD is active, or surfaces an OBD-vs-GPS
     * conflict prompt when manual/GPS tracking differs from the live OBD odometer.
     */
    fun onObdOdometerSignalReceived(obdOdometerKm: Int) {
        if (obdOdometerKm !in 1..999_999) return
        if (liveHardwareObdActive) {
            prefs?.setSimOdometerInjected(false)
        }
        _telemetry.update {
            it.copy(
                obdConnected = true,
                coolantTempC = if (it.coolantTempC <= 0) 86 else it.coolantTempC,
                batteryVoltage = if (it.batteryVoltage <= 0f) 14.1f else it.batteryVoltage
            )
        }

        val now = System.currentTimeMillis()
        val src = currentSourceLabel(_telemetry.value)
        val rawFrame = String.format("7E8 06 41 A6 %08X", obdOdometerKm.toLong() * 10L)
        recordActivity(
            ObdActivityEntry(
                id = idSeq.getAndIncrement(),
                timestampMs = now,
                direction = ObdDirection.RX,
                pid = "01A6",
                parameterName = "Total Vehicle Odometer",
                quickValue = "${String.format("%,d", obdOdometerKm)} km",
                ecuHeader = "7E8 (ECM / CLU)",
                rawFrame = rawFrame,
                decodedDetail = "OBD total odometer reported ${String.format("%,d", obdOdometerKm)} km.",
                formula = "((A*2^24)+(B*2^16)+(C*2^8)+D)/10",
                source = src
            )
        )

        val cur = _maintenance.value
        when {
            !cur.odometerSynced || cur.currentOdometerKm <= 0 -> {
                accumulatedTripKm = 0.0
                dismissedConflictObdKm = null
                prefs?.saveOdometerFractionKm(0.0)
                updateMaintenance {
                    it.copy(
                        currentOdometerKm = obdOdometerKm,
                        odometerSynced = true,
                        odometerSource = OdometerSource.OBD,
                        pendingObdOdometerKm = null
                    )
                }
            }
            cur.odometerSource == OdometerSource.OBD -> {
                updateMaintenance {
                    it.copy(
                        currentOdometerKm = maxOf(it.currentOdometerKm, obdOdometerKm),
                        pendingObdOdometerKm = null
                    )
                }
            }
            else -> {
                if (abs(obdOdometerKm - cur.currentOdometerKm) <= 1) {
                    accumulatedTripKm = 0.0
                    prefs?.saveOdometerFractionKm(0.0)
                    updateMaintenance {
                        it.copy(
                            currentOdometerKm = obdOdometerKm,
                            odometerSource = OdometerSource.OBD,
                            pendingObdOdometerKm = null
                        )
                    }
                } else if (dismissedConflictObdKm != obdOdometerKm) {
                    _maintenance.update { it.copy(pendingObdOdometerKm = obdOdometerKm) }
                }
            }
        }
    }

    fun resolveOdometerConflictUseObd() {
        val pending = _maintenance.value.pendingObdOdometerKm ?: return
        accumulatedTripKm = 0.0
        dismissedConflictObdKm = null
        prefs?.saveOdometerFractionKm(0.0)
        updateMaintenance {
            it.copy(
                currentOdometerKm = pending,
                odometerSynced = true,
                odometerSource = OdometerSource.OBD,
                pendingObdOdometerKm = null
            )
        }
    }

    fun resolveOdometerConflictKeepGps() {
        val pending = _maintenance.value.pendingObdOdometerKm ?: return
        dismissedConflictObdKm = pending
        _maintenance.update {
            it.copy(
                odometerSource = OdometerSource.MANUAL_GPS,
                pendingObdOdometerKm = null
            )
        }
    }

    fun simulateObdOdometerSignal() {
        if (!_telemetry.value.simulatorMode) return
        val cur = _maintenance.value
        val wasUnsynced = !cur.odometerSynced || cur.currentOdometerKm <= 0
        if (wasUnsynced) {
            prefs?.setSimOdometerInjected(true)
        }
        val simOdo = if (wasUnsynced) {
            85_420
        } else {
            (cur.currentOdometerKm + 35).coerceIn(1, 999_999)
        }
        onObdOdometerSignalReceived(simOdo)
    }

    fun setMaintenanceRemindDays(days: Int) = updateMaintenance {
        it.copy(remindDaysBefore = days.coerceIn(1, 30))
    }

    fun setMaintenanceRemindKm(km: Int) = updateMaintenance {
        it.copy(remindKmBefore = km.coerceIn(100, 3000))
    }

    /**
     * Logs a new permanent service history record (supports today or backdated entries,
     * exact odometer, optional cost in IDR, and optional part/brand note).
     */
    fun logMaintenanceServiceRecord(
        itemId: String,
        dateMs: Long,
        odometerKm: Int,
        costIdr: Long,
        note: String
    ) {
        val clampedOdo = odometerKm.coerceIn(0, 999_999)
        val clampedCost = costIdr.coerceAtLeast(0L)
        val trimmedNote = note.trim()
        val record = ServiceRecord(
            id = "srv_${UUID.randomUUID().toString().take(8)}",
            dateMs = dateMs,
            odometerKm = clampedOdo,
            costIdr = clampedCost,
            note = trimmedNote
        )
        updateMaintenance { state ->
            val updatedOdometer = maxOf(state.currentOdometerKm, clampedOdo)
            val becomeSynced = state.odometerSynced || updatedOdometer > 0
            state.copy(
                currentOdometerKm = updatedOdometer,
                odometerSynced = becomeSynced,
                odometerSource = if (state.odometerSynced) state.odometerSource else if (updatedOdometer > 0) OdometerSource.MANUAL_GPS else OdometerSource.UNSYNCED,
                items = state.items.map { item ->
                    if (item.id == itemId) {
                        val nextHistory = (listOf(record) + item.history)
                            .sortedByDescending { it.dateMs }
                        val latest = nextHistory.first()
                        item.copy(
                            lastServiceDateMs = latest.dateMs,
                            lastServiceOdometerKm = latest.odometerKm,
                            history = nextHistory
                        )
                    } else {
                        item
                    }
                }
            )
        }
    }

    /**
     * Deletes a specific history record from a part and recalculates its latest service date/odometer.
     */
    fun deleteMaintenanceHistoryRecord(itemId: String, recordId: String) = updateMaintenance { state ->
        state.copy(
            items = state.items.map { item ->
                if (item.id == itemId) {
                    val remaining = item.history.filterNot { it.id == recordId }
                    val latest = remaining.firstOrNull()
                    item.copy(
                        lastServiceDateMs = latest?.dateMs ?: 0L,
                        lastServiceOdometerKm = latest?.odometerKm ?: 0,
                        history = remaining
                    )
                } else {
                    item
                }
            }
        )
    }

    fun updateMaintenanceItemSchedule(
        itemId: String,
        intervalMonths: Int,
        intervalKm: Int
    ) = updateMaintenance { state ->
        state.copy(
            items = state.items.map { item ->
                if (item.id == itemId) {
                    item.copy(
                        intervalMonths = intervalMonths.coerceIn(0, 60),
                        intervalKm = intervalKm.coerceIn(0, 100_000)
                    )
                } else {
                    item
                }
            }
        )
    }

    fun addCustomMaintenanceItem(
        name: String,
        intervalMonths: Int,
        intervalKm: Int,
        initialDateMs: Long,
        initialOdometerKm: Int,
        initialCostIdr: Long,
        initialNote: String
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val clampedOdo = initialOdometerKm.coerceIn(0, 999_999)
        val clampedCost = initialCostIdr.coerceAtLeast(0L)
        val firstRecord = ServiceRecord(
            id = "srv_${UUID.randomUUID().toString().take(8)}",
            dateMs = initialDateMs,
            odometerKm = clampedOdo,
            costIdr = clampedCost,
            note = initialNote.trim()
        )
        updateMaintenance { state ->
            val newItem = MaintenanceItem(
                id = "custom_${UUID.randomUUID().toString().take(8)}",
                name = trimmed,
                category = "Custom",
                lastServiceDateMs = initialDateMs,
                lastServiceOdometerKm = clampedOdo,
                intervalMonths = intervalMonths.coerceIn(0, 60),
                intervalKm = intervalKm.coerceIn(0, 100_000),
                isCustom = true,
                history = listOf(firstRecord)
            )
            val updatedOdometer = maxOf(state.currentOdometerKm, clampedOdo)
            val becomeSynced = state.odometerSynced || updatedOdometer > 0
            state.copy(
                currentOdometerKm = updatedOdometer,
                odometerSynced = becomeSynced,
                odometerSource = if (state.odometerSynced) state.odometerSource else if (updatedOdometer > 0) OdometerSource.MANUAL_GPS else OdometerSource.UNSYNCED,
                items = state.items + newItem
            )
        }
    }

    fun deleteCustomMaintenanceItem(itemId: String) = updateMaintenance { state ->
        state.copy(items = state.items.filterNot { it.id == itemId && it.isCustom })
    }

    fun resetMaintenanceToStandard() = updateMaintenance { state ->
        MaintenanceState(
            currentOdometerKm = state.currentOdometerKm,
            odometerSynced = state.odometerSynced,
            odometerSource = state.odometerSource,
            remindDaysBefore = MaintenanceState.DEFAULT_REMIND_DAYS_BEFORE,
            remindKmBefore = MaintenanceState.DEFAULT_REMIND_KM_BEFORE,
            items = MaintenanceState.defaultKiaRioItems(baseOdometerKm = state.currentOdometerKm)
        )
    }

    /** Preset 1: All Systems Nominal & Locked */
    fun applyNormalPreset() {
        if (!_telemetry.value.simulatorMode) return
        _telemetry.update {
            it.copy(
                obdConnected = true,
                speedKmh = 62,
                rpm = 1950,
                coolantTempC = 88,
                batteryVoltage = 14.1f,
                gear = ObdCommandEngine.estimateManualGear(62, 1950),
                centralLocked = true,
                doors = DoorState(),
                tpms = TpmsState(
                    frontLeft = TireInfo("FL", "Front Left", 32.0f, 34),
                    frontRight = TireInfo("FR", "Front Right", 32.0f, 34),
                    rearLeft = TireInfo("RL", "Rear Left", 31.5f, 34),
                    rearRight = TireInfo("RR", "Rear Right", 31.5f, 34)
                )
            )
        }
    }

    /** Preset 2: Demo Rear-Right Door Open + Rear-Left Low Tire Pressure/High Temp + Unlocked */
    fun applyAlertShowcasePreset() {
        if (!_telemetry.value.simulatorMode) return
        updateWithAutoWake {
            it.copy(
                obdConnected = true,
                speedKmh = 45,
                rpm = 2400,
                coolantTempC = 88,
                batteryVoltage = if (it.batteryVoltage <= 0f) 14.1f else it.batteryVoltage,
                gear = ObdCommandEngine.estimateManualGear(45, 2400),
                centralLocked = false,
                doors = DoorState(rearRightOpen = true),
                tpmsSignalAvailable = true,
                tpms = TpmsState(
                    frontLeft = TireInfo("FL", "Front Left", 32.0f, 34),
                    frontRight = TireInfo("FR", "Front Right", 32.0f, 35),
                    rearLeft = TireInfo("RL", "Rear Left", 22.0f, 41),
                    rearRight = TireInfo("RR", "Rear Right", 31.0f, 34)
                )
            )
        }
    }

    private fun getTire(tpms: TpmsState, code: String): TireInfo = when (code) {
        "FL" -> tpms.frontLeft
        "FR" -> tpms.frontRight
        "RL" -> tpms.rearLeft
        else -> tpms.rearRight
    }

    private fun tpmsDtcCode(code: String): String = when (code) {
        "FL" -> "C2101"
        "FR" -> "C2102"
        "RL" -> "C2103"
        else -> "C2104"
    }

    private fun tpmsIndex(code: String): Int = when (code) {
        "FL" -> 1
        "FR" -> 2
        "RL" -> 3
        else -> 4
    }

    private fun formatRpmFrame(rpm: Int): String {
        val raw = (rpm * 4).coerceIn(0, 65535)
        val a = (raw shr 8) and 0xFF
        val b = raw and 0xFF
        return String.format("7E8 04 41 0C %02X %02X", a, b)
    }

    private fun formatSpeedFrame(speedKmh: Int): String {
        val a = speedKmh.coerceIn(0, 255)
        return String.format("7E8 03 41 0D %02X", a)
    }

    private fun formatCoolantFrame(tempC: Int): String {
        val a = (tempC + 40).coerceIn(0, 255)
        return String.format("7E8 03 41 05 %02X", a)
    }

    private fun formatBcmDoorFrame(doors: DoorState, locked: Boolean): String {
        var doorByte = 0
        if (doors.frontLeftOpen) doorByte = doorByte or 0x01
        if (doors.frontRightOpen) doorByte = doorByte or 0x02
        if (doors.rearLeftOpen) doorByte = doorByte or 0x04
        if (doors.rearRightOpen) doorByte = doorByte or 0x08
        if (doors.trunkOpen) doorByte = doorByte or 0x10
        val lockByte = if (locked) 0x01 else 0x00
        return String.format("778 04 61 01 %02X %02X", doorByte, lockByte)
    }

    private fun formatBcmLightFrame(lights: LightState): String {
        var mask = 0
        if (lights.parkingLights) mask = mask or 0x01
        if (lights.lowBeam) mask = mask or 0x02
        if (lights.highBeam) mask = mask or 0x04
        if (lights.fogLights) mask = mask or 0x08
        if (lights.leftTurn) mask = mask or 0x10
        if (lights.rightTurn) mask = mask or 0x20
        if (lights.hazard) mask = mask or 0x40
        if (lights.brake) mask = mask or 0x80
        return String.format("778 03 61 02 %02X", mask)
    }

    private fun summarizeLights(lights: LightState): String {
        val active = buildList {
            if (lights.parkingLights) add("Park")
            if (lights.lowBeam) add("Low")
            if (lights.highBeam) add("High")
            if (lights.fogLights) add("Fog")
            if (lights.hazard) add("Hazard")
            else {
                if (lights.leftTurn) add("L-Turn")
                if (lights.rightTurn) add("R-Turn")
            }
            if (lights.brake) add("Brake")
        }
        return if (active.isEmpty()) "All Off" else active.joinToString(", ")
    }

    private val launcherSettingsLock = Any()

    /**
     * Applies [transform] exactly once, then persists OUTSIDE the atomic update.
     * Saving inside `_launcherSettings.update {}` fired the pinned-apps preference listener synchronously,
     * which changed the flow mid-update; `update` then retried the transform, so a pin TOGGLE flipped back
     * and forth forever (main-thread ANR when dragging an app onto the dock).
     */
    private fun updateLauncherSettings(transform: (LauncherSettings) -> LauncherSettings) {
        val next = synchronized(launcherSettingsLock) {
            val current = _launcherSettings.value
            val updated = transform(current)
            if (updated == current) return
            _launcherSettings.value = updated
            updated
        }
        prefs?.saveLauncherSettings(next)
    }

    fun setDockEnabled(enabled: Boolean) {
        updateLauncherSettings { it.copy(dockEnabled = enabled) }
    }

    fun setDockDisplayMode(mode: DockDisplayMode) {
        updateLauncherSettings { it.copy(dockDisplayMode = mode) }
    }

    fun setDockPosition(position: DockPosition) {
        updateLauncherSettings { it.copy(dockPosition = position) }
    }

    fun setDockSize(size: DockSize) {
        updateLauncherSettings { it.copy(dockSize = size) }
    }

    fun setAppIconSize(size: AppIconSize) {
        updateLauncherSettings { it.copy(appIconSize = size) }
    }

    fun setWidgetsBackground(background: AppDrawerBackground) {
        updateLauncherSettings { it.copy(widgetsBackground = background) }
    }

    fun setAppDrawerBackground(background: AppDrawerBackground) {
        updateLauncherSettings { it.copy(appDrawerBackground = background) }
    }

    fun setSharedBackground(background: AppDrawerBackground) {
        updateLauncherSettings { it.copy(widgetsBackground = background, appDrawerBackground = background) }
    }

    fun togglePinnedDockApp(packageName: String): Boolean {
        var isNowPinned = false
        updateLauncherSettings { current ->
            val updated = if (current.pinnedPackages.contains(packageName)) {
                isNowPinned = false
                current.pinnedPackages.filterNot { it == packageName }
            } else {
                isNowPinned = true
                (current.pinnedPackages + packageName).takeLast(LauncherSettings.MAX_PINNED_APPS)
            }
            current.copy(pinnedPackages = updated)
        }
        return isNowPinned
    }

    fun unpinDockApp(packageName: String): Boolean {
        var wasPinned = false
        updateLauncherSettings { current ->
            if (!current.pinnedPackages.contains(packageName)) return@updateLauncherSettings current
            wasPinned = true
            current.copy(pinnedPackages = current.pinnedPackages.filterNot { it == packageName })
        }
        return wasPinned
    }

    fun syncPinnedAppsWithInstalled(installedApps: List<InstalledAppInfo>) {
        if (installedApps.isEmpty()) return
        val installedSet = installedApps.mapTo(HashSet(installedApps.size)) { it.packageName }
        updateLauncherSettings { current ->
            val filtered = current.pinnedPackages.filter { it in installedSet }
            if (filtered == current.pinnedPackages) current else current.copy(pinnedPackages = filtered)
        }
    }

    fun reorderPinnedDockApp(packageName: String, targetIndex: Int) {
        updateLauncherSettings { current ->
            val fromIdx = current.pinnedPackages.indexOf(packageName)
            if (fromIdx < 0) return@updateLauncherSettings current
            val mutable = current.pinnedPackages.toMutableList()
            mutable.removeAt(fromIdx)
            mutable.add(targetIndex.coerceIn(0, mutable.size), packageName)
            current.copy(pinnedPackages = mutable)
        }
    }

    private fun updateWidgetWorkspace(transform: (WidgetWorkspaceState) -> WidgetWorkspaceState) {
        _widgetWorkspace.update { current ->
            val next = transform(current)
            prefs?.saveWidgetWorkspace(next)
            next
        }
    }

    fun ensureWidgetWorkspaceInitialized(gridCols: Int) {
        if (widgetWorkspaceInitialized) return
        widgetWorkspaceInitialized = true
        updateWidgetWorkspace { defaultWidgetWorkspace(gridCols) }
    }

    fun addWidgetItem(item: PlacedWidgetItem) {
        updateWidgetWorkspace { current ->
            val neededPages = maxOf(current.pageCount, item.pageIndex + 1).coerceIn(1, MAX_WIDGET_PAGES)
            current.copy(
                pageCount = neededPages,
                items = current.items + item
            )
        }
    }

    fun updateWidgetPlacement(id: String, col: Int, row: Int, colSpan: Int, rowSpan: Int) {
        updateWidgetWorkspace { current ->
            current.copy(
                items = current.items.map { item ->
                    if (item.id == id) {
                        item.copy(col = col, row = row, colSpan = colSpan, rowSpan = rowSpan)
                    } else {
                        item
                    }
                }
            )
        }
    }

    private fun compactWidgetWorkspace(state: WidgetWorkspaceState): WidgetWorkspaceState {
        if (state.items.isEmpty()) {
            return state.copy(pageCount = 1)
        }
        val occupiedPages = state.items.map { it.pageIndex }.distinct().sorted()
        val remap = occupiedPages.withIndex().associate { (newIdx, oldIdx) -> oldIdx to newIdx }
        val remappedItems = state.items.map { item ->
            val nextPage = remap[item.pageIndex] ?: 0
            if (nextPage == item.pageIndex) item else item.copy(pageIndex = nextPage)
        }
        return state.copy(
            pageCount = occupiedPages.size.coerceIn(1, MAX_WIDGET_PAGES),
            items = remappedItems
        )
    }

    fun replaceWidgetPageItems(pageIndex: Int, updatedPageItems: List<PlacedWidgetItem>) {
        updateWidgetWorkspace { current ->
            val otherItems = current.items.filter { it.pageIndex != pageIndex }
            val normalizedPageItems = updatedPageItems.map { it.copy(pageIndex = pageIndex) }
            compactWidgetWorkspace(current.copy(items = otherItems + normalizedPageItems))
        }
    }

    fun removeWidgetItem(id: String): PlacedWidgetItem? {
        var removed: PlacedWidgetItem? = null
        updateWidgetWorkspace { current ->
            removed = current.items.firstOrNull { it.id == id }
            compactWidgetWorkspace(current.copy(items = current.items.filterNot { it.id == id }))
        }
        return removed
    }

    fun addWidgetPage(): Int {
        var createdPage = 0
        updateWidgetWorkspace { current ->
            val nextCount = (current.pageCount + 1).coerceAtMost(MAX_WIDGET_PAGES)
            createdPage = nextCount - 1
            current.copy(pageCount = nextCount)
        }
        return createdPage
    }

    fun moveWidgetToPage(
        widgetId: String,
        targetPageIndex: Int,
        gridCols: Int,
        gridRows: Int,
        preferredRow: Int = 0
    ): Int? {
        val current = _widgetWorkspace.value
        val moving = current.items.firstOrNull { it.id == widgetId } ?: return null
        val safeTarget = targetPageIndex.coerceIn(0, MAX_WIDGET_PAGES - 1)
        if (safeTarget == moving.pageIndex) return safeTarget

        val safeW = moving.colSpan.coerceIn(1, gridCols)
        val safeH = moving.rowSpan.coerceIn(1, gridRows)
        val otherItems = current.items.filterNot { it.id == widgetId }

        val clampedPrefRow = preferredRow.coerceIn(0, (gridRows - safeH).coerceAtLeast(0))
        var targetSlot: Pair<Int, Int>? = null
        for (c in 0..(gridCols - safeW)) {
            if (canPlaceWidget(otherItems, safeTarget, null, c, clampedPrefRow, safeW, safeH, gridCols, gridRows)) {
                targetSlot = c to clampedPrefRow
                break
            }
        }
        if (targetSlot == null) {
            targetSlot = findFirstFreeSlot(otherItems, safeTarget, safeW, safeH, gridCols, gridRows)
        }
        val placedSlot = targetSlot ?: return null

        val updatedMoving = moving.copy(
            pageIndex = safeTarget,
            col = placedSlot.first,
            row = placedSlot.second,
            colSpan = safeW,
            rowSpan = safeH
        )
        var finalPage = safeTarget
        updateWidgetWorkspace { cur ->
            val compacted = compactWidgetWorkspace(
                cur.copy(items = cur.items.filterNot { it.id == widgetId } + updatedMoving)
            )
            finalPage = compacted.items.firstOrNull { it.id == widgetId }?.pageIndex ?: safeTarget
            compacted
        }
        return finalPage
    }

    fun commitWidgetDragLayout(
        widgetId: String,
        targetPageIndex: Int,
        targetPageItems: List<PlacedWidgetItem>
    ): Int {
        val safeTarget = targetPageIndex.coerceIn(0, MAX_WIDGET_PAGES - 1)
        var landedPage = safeTarget
        updateWidgetWorkspace { cur ->
            val normalizedTarget = targetPageItems.map { it.copy(pageIndex = safeTarget) }
            val otherItems = cur.items.filter { it.pageIndex != safeTarget && it.id != widgetId }
            val compacted = compactWidgetWorkspace(
                cur.copy(items = otherItems + normalizedTarget)
            )
            landedPage = compacted.items.firstOrNull { it.id == widgetId }?.pageIndex ?: safeTarget
            compacted
        }
        return landedPage
    }

    fun resetWidgetWorkspace(gridCols: Int): List<Int> {
        val oldAppWidgetIds = _widgetWorkspace.value.items
            .mapNotNull { it.appWidgetId.takeIf { id -> id > 0 } }
        widgetWorkspaceInitialized = true
        updateWidgetWorkspace { defaultWidgetWorkspace(gridCols) }
        return oldAppWidgetIds
    }

    private fun updateAppDrawerPages(transform: (List<List<AppDrawerSlot>>) -> List<List<AppDrawerSlot>>) {
        _appDrawerPages.update { current ->
            val next = transform(current)
            if (next != current) {
                prefs?.saveAppDrawerPages(next)
            }
            next
        }
    }

    /** Layout before the last auto-organize, for "Undo". */
    private var pagesBeforeAutoOrganize: List<List<AppDrawerSlot>>? = null

    /** Drawer layout already existed when RioSense started = not a fresh install. */
    private val hadSavedAppDrawerLayout: Boolean = _appDrawerPages.value.isNotEmpty()

    /**
     * First-install auto-organize must never surprise existing users: if a drawer layout was already saved
     * (RioSense used before this feature), treat it as done and leave their layout alone.
     */
    fun isAppDrawerAutoOrganized(): Boolean {
        val p = prefs ?: return true
        if (p.isAppDrawerAutoOrganized()) return true
        if (hadSavedAppDrawerLayout) {
            p.setAppDrawerAutoOrganized()
            return true
        }
        return false
    }

    /**
     * Groups loose apps into category folders (see [AppAutoOrganizer]); user folders are untouched.
     * Returns true when something changed. Call off the main thread (reads PackageManager).
     */
    fun autoOrganizeAppDrawer(
        context: android.content.Context,
        installedApps: List<InstalledAppInfo>,
        maxPerPage: Int,
        isId: Boolean
    ): Boolean {
        prefs?.setAppDrawerAutoOrganized()
        val before = _appDrawerPages.value
        // Re-pack in order so every page is full again: grouping frees slots on earlier pages, and the normal
        // page sync deliberately never pulls items backwards (to respect manual layouts), which left gaps.
        val limit = maxPerPage.coerceAtLeast(1)
        val organized = id.bangsadigital.riosense.launcher.AppAutoOrganizer.organize(
            context, before, installedApps, _launcherSettings.value.pinnedPackages, isId
        ).flatten().chunked(limit)
        if (organized == before) return false
        pagesBeforeAutoOrganize = before
        _appDrawerPages.value = organized
        prefs?.saveAppDrawerPages(organized)
        return true
    }

    fun undoAutoOrganize() {
        val previous = pagesBeforeAutoOrganize ?: return
        pagesBeforeAutoOrganize = null
        _appDrawerPages.value = previous
        prefs?.saveAppDrawerPages(previous)
    }

    fun syncAppDrawerWithInstalled(installedApps: List<InstalledAppInfo>, maxPerPage: Int) {
        if (installedApps.isEmpty()) return
        updateAppDrawerPages { current ->
            reconcileAppDrawerPages(current, installedApps, maxPerPage)
        }
    }

    fun moveAppDrawerSlotToPage(
        slotId: String,
        targetPageIndex: Int,
        targetLocalIndex: Int,
        maxPerPage: Int
    ): Int {
        var landedPage = targetPageIndex
        updateAppDrawerPages { current ->
            var moved: AppDrawerSlot? = null
            val mutablePages = current.map { page ->
                val list = page.toMutableList()
                val idx = list.indexOfFirst { it.id == slotId }
                if (idx >= 0) {
                    moved = list.removeAt(idx)
                }
                list
            }.toMutableList()
            val itemToMove = moved ?: return@updateAppDrawerPages current

            val clampedPage = targetPageIndex.coerceIn(0, mutablePages.size)
            while (mutablePages.size <= clampedPage) {
                mutablePages.add(mutableListOf())
            }
            val destPage = mutablePages[clampedPage]
            destPage.add(targetLocalIndex.coerceIn(0, destPage.size), itemToMove)

            val compacted = overflowAndCompactAppDrawerPages(mutablePages, maxPerPage)
            val foundPage = compacted.indexOfFirst { p -> p.any { it.id == slotId } }
            if (foundPage >= 0) landedPage = foundPage
            compacted
        }
        return landedPage
    }

    fun mergeAppIntoSlot(
        sourcePackage: String,
        targetSlotId: String,
        defaultFolderName: String
    ): String? {
        if (targetSlotId == "app:$sourcePackage") return null
        var resultingFolderId: String? = null
        updateAppDrawerPages { current ->
            var targetFound = false
            val updated = current.mapNotNull { page ->
                val stripped = page.mapNotNull { slot ->
                    when (slot) {
                        is AppDrawerSlot.SingleApp -> {
                            if (slot.packageName == sourcePackage) null else slot
                        }
                        is AppDrawerSlot.Folder -> {
                            val filtered = slot.packages.filterNot { it == sourcePackage }
                            when {
                                filtered.size == slot.packages.size -> slot
                                filtered.size >= 2 -> slot.copy(packages = filtered)
                                filtered.size == 1 -> AppDrawerSlot.SingleApp(filtered.first())
                                else -> null
                            }
                        }
                    }
                }.toMutableList()

                val targetIdx = stripped.indexOfFirst { it.id == targetSlotId }
                if (targetIdx >= 0) {
                    targetFound = true
                    when (val target = stripped[targetIdx]) {
                        is AppDrawerSlot.SingleApp -> {
                            val newFolderId = "folder_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}"
                            resultingFolderId = newFolderId
                            stripped[targetIdx] = AppDrawerSlot.Folder(
                                id = newFolderId,
                                name = defaultFolderName.ifBlank { "Folder" },
                                packages = listOf(target.packageName, sourcePackage).distinct()
                            )
                        }
                        is AppDrawerSlot.Folder -> {
                            resultingFolderId = target.id
                            stripped[targetIdx] = target.copy(
                                packages = (target.packages + sourcePackage).distinct()
                            )
                        }
                    }
                }
                stripped.takeIf { it.isNotEmpty() }
            }
            if (!targetFound) current else updated
        }
        return resultingFolderId
    }

    fun renameAppFolder(folderId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        updateAppDrawerPages { current ->
            current.map { page ->
                page.map { slot ->
                    if (slot is AppDrawerSlot.Folder && slot.id == folderId) {
                        slot.copy(name = trimmed)
                    } else {
                        slot
                    }
                }
            }
        }
    }

    fun removeAppFromFolder(folderId: String, packageName: String, maxPerPage: Int) {
        updateAppDrawerPages { current ->
            val mutablePages = current.map { it.toMutableList() }.toMutableList()
            var changed = false
            for (page in mutablePages) {
                val folderIdx = page.indexOfFirst { it is AppDrawerSlot.Folder && it.id == folderId }
                if (folderIdx < 0) continue
                val folder = page[folderIdx] as AppDrawerSlot.Folder
                val remaining = folder.packages.filterNot { it == packageName }
                if (remaining.size == folder.packages.size) return@updateAppDrawerPages current

                when {
                    remaining.size >= 2 -> {
                        page[folderIdx] = folder.copy(packages = remaining)
                        page.add(folderIdx + 1, AppDrawerSlot.SingleApp(packageName))
                    }
                    remaining.size == 1 -> {
                        page[folderIdx] = AppDrawerSlot.SingleApp(remaining.first())
                        page.add(folderIdx + 1, AppDrawerSlot.SingleApp(packageName))
                    }
                    else -> {
                        page[folderIdx] = AppDrawerSlot.SingleApp(packageName)
                    }
                }
                changed = true
                break
            }
            if (!changed) current else overflowAndCompactAppDrawerPages(mutablePages, maxPerPage)
        }
    }
}
