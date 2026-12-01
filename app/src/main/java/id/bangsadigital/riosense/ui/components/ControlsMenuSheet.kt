package id.bangsadigital.riosense.ui.components

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.ModelDownloadListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.R
import id.bangsadigital.riosense.launcher.ForegroundAppTracker
import id.bangsadigital.riosense.launcher.IconPackInfo
import id.bangsadigital.riosense.launcher.IconPackManager
import id.bangsadigital.riosense.launcher.IconStyle
import id.bangsadigital.riosense.launcher.IconStyler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import id.bangsadigital.riosense.data.SystemHealthSnapshot
import id.bangsadigital.riosense.audio.VoiceReplyPolicy
import id.bangsadigital.riosense.voice.WakeTemplateMatcher
import id.bangsadigital.riosense.voice.WakeWordSignals
import id.bangsadigital.riosense.data.SystemHealth
import id.bangsadigital.riosense.data.BackgroundAppTrimmer
import id.bangsadigital.riosense.launcher.InstalledAppsRepository
import id.bangsadigital.riosense.model.ActiveTripState
import id.bangsadigital.riosense.model.AppIconSize
import id.bangsadigital.riosense.model.DockDisplayMode
import id.bangsadigital.riosense.model.DockPosition
import id.bangsadigital.riosense.model.DockSize
import id.bangsadigital.riosense.model.LauncherSettings
import id.bangsadigital.riosense.model.MaintenanceState
import id.bangsadigital.riosense.model.MaintenanceStatus
import id.bangsadigital.riosense.model.ObdActivityEntry
import id.bangsadigital.riosense.model.ObdDirection
import id.bangsadigital.riosense.model.ObdErrorEntry
import id.bangsadigital.riosense.model.ObdErrorSeverity
import id.bangsadigital.riosense.model.TopBarBrandLogo
import id.bangsadigital.riosense.model.TripRecord
import id.bangsadigital.riosense.model.VehicleTelemetry
import id.bangsadigital.riosense.model.VoiceButtonStyle
import id.bangsadigital.riosense.model.WelcomeSoundMode
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import id.bangsadigital.riosense.ui.i18n.appStrings
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ControlsTab(val label: String, val subtitle: String) {
    ERROR_LOG("Error Log", "OBD-II detected faults & DTC history"),
    ACTIVITY_LOG("Activity Log", "Real-time OBD-II TX/RX stream & PIDs"),
    SERVICE("Service", "Fast-moving parts & maintenance reminders"),
    TRIP_HISTORY("Trip History", "GPS route trace, distance & OBD driving stats"),
    SETTINGS("Settings", "Custom alarm thresholds & standard reset")
}

@Composable
fun ControlsMenuSheet(
    telemetry: VehicleTelemetry,
    maintenance: MaintenanceState,
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onWelcomeSoundModeChange: (WelcomeSoundMode) -> Unit,
    onEngineOffVoiceReminderChange: (Boolean) -> Unit,
    onVoiceButtonStyleChange: (VoiceButtonStyle) -> Unit,
    onTripRecordingEnabledChange: (Boolean) -> Unit,
    onTopBarBrandLogoChange: (TopBarBrandLogo) -> Unit,
    onRoadEffectEnabledChange: (Boolean) -> Unit,
    launcherSettings: LauncherSettings,
    hasOverlayPermission: Boolean,
    hasLocationPermission: Boolean = true,
    onDockEnabledChange: (Boolean) -> Unit,
    onDockDisplayModeChange: (DockDisplayMode) -> Unit,
    onDockPositionChange: (DockPosition) -> Unit,
    onDockSizeChange: (DockSize) -> Unit,
    onAppIconSizeChange: (AppIconSize) -> Unit,
    onOpenBackgroundPicker: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenHomeLauncherSettings: () -> Unit,
    initialTab: ControlsTab? = null,
    autoEditOdometerTrigger: Long = 0L,
    tripHistory: List<TripRecord>,
    activeTrip: ActiveTripState?,
    onDeleteTrip: (String) -> Unit,
    onLoadSampleTrips: () -> Unit,
    onClearTripHistory: () -> Unit,
    errorLogs: List<ObdErrorEntry>,
    activityLogs: List<ObdActivityEntry>,
    isActivityPaused: Boolean,
    onToggleActivityPause: () -> Unit,
    onClearErrorLogs: () -> Unit,
    onClearActivityLogs: () -> Unit,
    onUpdateOdometer: (Int) -> Unit,
    onUseObdOdometer: () -> Unit = {},
    onKeepGpsOdometer: () -> Unit = {},
    onRemindDaysChange: (Int) -> Unit,
    onRemindKmChange: (Int) -> Unit,
    onLogServiceRecord: (itemId: String, dateMs: Long, odometerKm: Int, costIdr: Long, note: String) -> Unit,
    onDeleteHistoryRecord: (itemId: String, recordId: String) -> Unit,
    onUpdateServiceSchedule: (String, Int, Int) -> Unit,
    onAddCustomServiceItem: (name: String, months: Int, km: Int, dateMs: Long, odoKm: Int, costIdr: Long, note: String) -> Unit,
    onDeleteCustomServiceItem: (String) -> Unit,
    onResetMaintenanceToStandard: () -> Unit,
    onSpeedLockThresholdChange: (Int) -> Unit,
    onTpmsLowPsiChange: (Float) -> Unit,
    onTpmsHighPsiChange: (Float) -> Unit,
    onTpmsHighTempChange: (Int) -> Unit,
    onCoolantOverheatChange: (Int) -> Unit,
    onBatteryLowChange: (Float) -> Unit,
    onBatteryHighChange: (Float) -> Unit,
    onResetSettingsToStandard: () -> Unit,
    onReplayAppTour: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSection by remember(initialTab) { mutableStateOf(initialTab) }
    var selectedError by remember { mutableStateOf<ObdErrorEntry?>(null) }
    var selectedActivity by remember { mutableStateOf<ObdActivityEntry?>(null) }
    var selectedTrip by remember { mutableStateOf<TripRecord?>(null) }
    var selectedServiceId by remember { mutableStateOf<String?>(null) }
    var showAddServiceForm by remember { mutableStateOf(false) }
    var showRecordServiceForm by remember { mutableStateOf(false) }

    LaunchedEffect(initialTab) {
        activeSection = initialTab
        selectedError = null
        selectedActivity = null
        selectedTrip = null
        selectedServiceId = null
        showAddServiceForm = false
        showRecordServiceForm = false
    }

    LaunchedEffect(autoEditOdometerTrigger) {
        if (autoEditOdometerTrigger > 0L) {
            activeSection = ControlsTab.SERVICE
            selectedServiceId = null
            showAddServiceForm = false
            showRecordServiceForm = false
        }
    }

    val dueServiceItems = remember(maintenance) { maintenance.dueOrOverdueItems() }
    val hasOverdueService = dueServiceItems.any {
        it.evaluateStatus(
            System.currentTimeMillis(),
            maintenance.currentOdometerKm,
            maintenance.remindDaysBefore,
            maintenance.remindKmBefore
        ) == MaintenanceStatus.OVERDUE
    }

    val s = appStrings()

    val headerTitle = when {
        activeSection == ControlsTab.ERROR_LOG && selectedError != null -> s.errorDetailTitle
        activeSection == ControlsTab.ACTIVITY_LOG && selectedActivity != null -> s.activityDetailTitle
        activeSection == ControlsTab.TRIP_HISTORY && selectedTrip != null -> s.tripDetailTitle
        activeSection == ControlsTab.TRIP_HISTORY -> s.tripHistoryTitle
        activeSection == ControlsTab.SERVICE && showAddServiceForm -> s.newPartTitle
        activeSection == ControlsTab.SERVICE && showRecordServiceForm -> s.recordServiceTitle
        activeSection == ControlsTab.SERVICE && selectedServiceId != null -> s.serviceDetailTitle
        activeSection == ControlsTab.SERVICE -> s.serviceTitle
        activeSection == ControlsTab.SETTINGS -> s.settingsTitle
        activeSection == ControlsTab.ERROR_LOG -> s.errorLogTitle
        activeSection == ControlsTab.ACTIVITY_LOG -> s.activityLogTitle
        else -> s.controlsTitle
    }

    val headerSubtitle = when {
        activeSection == ControlsTab.ERROR_LOG && selectedError != null -> selectedError!!.code
        activeSection == ControlsTab.ACTIVITY_LOG && selectedActivity != null -> "PID ${selectedActivity!!.pid}"
        activeSection == ControlsTab.TRIP_HISTORY && selectedTrip != null -> s.tripDetailSubtitle
        activeSection == ControlsTab.TRIP_HISTORY -> s.tripHistorySubtitle
        activeSection == ControlsTab.SERVICE && showAddServiceForm -> s.newPartSubtitle
        activeSection == ControlsTab.SERVICE && showRecordServiceForm -> s.recordServiceSubtitle
        activeSection == ControlsTab.SERVICE && selectedServiceId != null -> s.serviceDetailSubtitle
        activeSection == ControlsTab.SERVICE -> s.serviceSubtitle
        activeSection == ControlsTab.SETTINGS -> s.settingsSubtitle
        activeSection == ControlsTab.ERROR_LOG -> s.errorLogSubtitle
        activeSection == ControlsTab.ACTIVITY_LOG -> s.activityLogSubtitle
        else -> s.controlsSubtitle
    }

    fun navigateBackOneLevel() {
        when {
            activeSection == ControlsTab.ERROR_LOG && selectedError != null -> selectedError = null
            activeSection == ControlsTab.ACTIVITY_LOG && selectedActivity != null -> selectedActivity = null
            activeSection == ControlsTab.TRIP_HISTORY && selectedTrip != null -> selectedTrip = null
            activeSection == ControlsTab.SERVICE && showAddServiceForm -> showAddServiceForm = false
            activeSection == ControlsTab.SERVICE && showRecordServiceForm -> showRecordServiceForm = false
            activeSection == ControlsTab.SERVICE && selectedServiceId != null -> selectedServiceId = null
            activeSection != null -> {
                activeSection = null
                selectedError = null
                selectedActivity = null
                selectedTrip = null
                selectedServiceId = null
                showAddServiceForm = false
                showRecordServiceForm = false
            }
            else -> onClose()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth(0.58f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0E1015))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header: Top-Left Back Arrow (steps back 1 level at a time) + Dynamic Section Title
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF181B22))
                    .clickable { navigateBackOneLevel() },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(14.dp)) {
                    val w = size.width
                    val h = size.height
                    val cy = h * 0.5f
                    val leftX = w * 0.16f
                    val rightX = w * 0.84f
                    val headX = w * 0.46f
                    val stroke = 1.6.dp.toPx()
                    drawLine(
                        color = ObsidianColors.PureSilver,
                        start = Offset(rightX, cy),
                        end = Offset(leftX, cy),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = ObsidianColors.PureSilver,
                        start = Offset(headX, h * 0.22f),
                        end = Offset(leftX, cy),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = ObsidianColors.PureSilver,
                        start = Offset(headX, h * 0.78f),
                        end = Offset(leftX, cy),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = headerTitle,
                    color = ObsidianColors.PureSilver,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = headerSubtitle,
                    color = ObsidianColors.DimSilver,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (activeSection == null) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF181B22))
                        .clickable { activeSection = ControlsTab.SETTINGS },
                    contentAlignment = Alignment.Center
                ) {
                    SettingsGearVectorIcon(
                        tint = if (telemetry.isCustomAlertSettings) {
                            ObsidianColors.CobaltAccent
                        } else {
                            ObsidianColors.PureSilver
                        },
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        // Content Body: Clean Flat Menu List OR Full-Sheet Active Section
        when (activeSection) {
            null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    ControlsMenuRowItem(
                        title = s.serviceTitle,
                        subtitle = s.serviceSubtitle,
                        statusText = when {
                            hasOverdueService -> s.statusOverdue(dueServiceItems.size)
                            dueServiceItems.isNotEmpty() -> s.statusDueSoon(dueServiceItems.size)
                            else -> s.statusAllOk
                        },
                        statusColor = when {
                            hasOverdueService -> ObsidianColors.CrimsonAlert
                            dueServiceItems.isNotEmpty() -> ObsidianColors.AmberCaution
                            else -> ObsidianColors.DimSilver
                        },
                        showDivider = true,
                        onClick = { activeSection = ControlsTab.SERVICE }
                    )

                    ControlsMenuRowItem(
                        title = s.tripHistoryTitle,
                        subtitle = s.tripHistorySubtitle,
                        statusText = if (activeTrip != null) {
                            s.tripRecordingStatus(String.format("%.1f", activeTrip.distanceKm))
                        } else {
                            s.tripCountStatus(tripHistory.size)
                        },
                        statusColor = if (activeTrip != null) ObsidianColors.EmeraldNominal else ObsidianColors.DimSilver,
                        showDivider = true,
                        onClick = { activeSection = ControlsTab.TRIP_HISTORY }
                    )

                    ControlsMenuRowItem(
                        title = s.errorLogTitle,
                        subtitle = s.errorLogSubtitle,
                        statusText = if (errorLogs.isNotEmpty()) s.statusDetected(errorLogs.size) else s.statusClean,
                        statusColor = if (errorLogs.isNotEmpty()) ObsidianColors.CrimsonAlert else ObsidianColors.DimSilver,
                        showDivider = true,
                        onClick = { activeSection = ControlsTab.ERROR_LOG }
                    )

                    ControlsMenuRowItem(
                        title = s.activityLogTitle,
                        subtitle = s.activityLogSubtitle,
                        statusText = if (isActivityPaused) s.statusPaused else s.statusLive(activityLogs.size),
                        statusColor = if (isActivityPaused) ObsidianColors.DimSilver else ObsidianColors.EmeraldNominal,
                        showDivider = false,
                        onClick = { activeSection = ControlsTab.ACTIVITY_LOG }
                    )
                }
            }

            ControlsTab.TRIP_HISTORY -> {
                val detail = selectedTrip
                if (detail != null) {
                    TripHistoryDetailView(
                        trip = detail,
                        paintColor = telemetry.paintColor,
                        onDelete = {
                            onDeleteTrip(detail.id)
                            selectedTrip = null
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    TripHistoryListView(
                        trips = tripHistory,
                        onSelectTrip = { selectedTrip = it },
                        onLoadSampleTrips = onLoadSampleTrips,
                        onClearAll = onClearTripHistory,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            ControlsTab.ERROR_LOG -> {
                val detail = selectedError
                if (detail != null) {
                    ErrorLogDetailView(
                        entry = detail,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    ErrorLogListView(
                        entries = errorLogs,
                        onSelect = { selectedError = it },
                        onClear = onClearErrorLogs,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            ControlsTab.ACTIVITY_LOG -> {
                val detail = selectedActivity
                if (detail != null) {
                    ActivityLogDetailView(
                        entry = detail,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    ActivityLogListView(
                        entries = activityLogs,
                        isPaused = isActivityPaused,
                        onTogglePause = onToggleActivityPause,
                        onSelect = { selectedActivity = it },
                        onClear = onClearActivityLogs,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            ControlsTab.SERVICE -> {
                MaintenanceServiceTabContent(
                    maintenance = maintenance,
                    autoEditOdometerTrigger = autoEditOdometerTrigger,
                    selectedItemId = selectedServiceId,
                    showAddForm = showAddServiceForm,
                    showRecordForm = showRecordServiceForm,
                    onShowAddFormChange = { showAddServiceForm = it },
                    onShowRecordFormChange = { showRecordServiceForm = it },
                    onSelectItem = { selectedServiceId = it },
                    onUpdateOdometer = onUpdateOdometer,
                    onUseObdOdometer = onUseObdOdometer,
                    onKeepGpsOdometer = onKeepGpsOdometer,
                    onRemindDaysChange = onRemindDaysChange,
                    onRemindKmChange = onRemindKmChange,
                    onLogServiceRecord = onLogServiceRecord,
                    onDeleteHistoryRecord = onDeleteHistoryRecord,
                    onUpdateSchedule = onUpdateServiceSchedule,
                    onAddCustomItem = onAddCustomServiceItem,
                    onDeleteCustomItem = onDeleteCustomServiceItem,
                    onResetStandard = onResetMaintenanceToStandard,
                    modifier = Modifier.weight(1f)
                )
            }

            ControlsTab.SETTINGS -> {
                AlarmSettingsView(
                    telemetry = telemetry,
                    currentLanguage = currentLanguage,
                    onLanguageChange = onLanguageChange,
                    onWelcomeSoundModeChange = onWelcomeSoundModeChange,
                    onEngineOffVoiceReminderChange = onEngineOffVoiceReminderChange,
                    onVoiceButtonStyleChange = onVoiceButtonStyleChange,
                    onTripRecordingEnabledChange = onTripRecordingEnabledChange,
                    onTopBarBrandLogoChange = onTopBarBrandLogoChange,
                    onRoadEffectEnabledChange = onRoadEffectEnabledChange,
                    launcherSettings = launcherSettings,
                    hasOverlayPermission = hasOverlayPermission,
                    hasLocationPermission = hasLocationPermission,
                    onDockEnabledChange = onDockEnabledChange,
                    onDockDisplayModeChange = onDockDisplayModeChange,
                    onDockPositionChange = onDockPositionChange,
                    onDockSizeChange = onDockSizeChange,
                    onAppIconSizeChange = onAppIconSizeChange,
                    onOpenBackgroundPicker = onOpenBackgroundPicker,
                    onRequestOverlayPermission = onRequestOverlayPermission,
                    onOpenHomeLauncherSettings = onOpenHomeLauncherSettings,
                    onSpeedLockThresholdChange = onSpeedLockThresholdChange,
                    onTpmsLowPsiChange = onTpmsLowPsiChange,
                    onTpmsHighPsiChange = onTpmsHighPsiChange,
                    onTpmsHighTempChange = onTpmsHighTempChange,
                    onCoolantOverheatChange = onCoolantOverheatChange,
                    onBatteryLowChange = onBatteryLowChange,
                    onBatteryHighChange = onBatteryHighChange,
                    onResetToStandard = onResetSettingsToStandard,
                    onReplayAppTour = onReplayAppTour,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ControlsMenuRowItem(
    title: String,
    subtitle: String,
    statusText: String,
    statusColor: Color,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = ObsidianColors.PureSilver,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    color = ObsidianColors.DimSilver,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "›",
                    color = ObsidianColors.DimSilver,
                    fontSize = 16.sp
                )
            }
        }

        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.7.dp)
                    .background(Color(0xFF1A1E27))
            )
        }
    }
}

@Composable
private fun ErrorLogListView(
    entries: List<ObdErrorEntry>,
    onSelect: (ObdErrorEntry) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (entries.isEmpty()) s.noErrorsDetected else s.detectedTapDetails(entries.size),
                color = ObsidianColors.DimSilver,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
            if (entries.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ObsidianColors.CrimsonSurface)
                        .clickable { onClear() }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = s.clear,
                        color = ObsidianColors.CrimsonAlert,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        SettingsHairlineDivider()

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = s.allModulesClean,
                    color = ObsidianColors.DimSilver,
                    fontSize = 11.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                itemsIndexed(entries, key = { _, item -> item.id }) { index, item ->
                    val accentColor = severityColor(item.severity)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(item) }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = item.code,
                                    color = accentColor,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = item.title,
                                    color = ObsidianColors.PureSilver,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = formatDateTimeCompact(item.timestampMs),
                                color = ObsidianColors.DimSilver,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Text(
                            text = "›",
                            color = ObsidianColors.DimSilver,
                            fontSize = 16.sp,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    if (index < entries.lastIndex) {
                        SettingsHairlineDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorLogDetailView(
    entry: ObdErrorEntry,
    modifier: Modifier = Modifier
) {
    val accent = severityColor(entry.severity)
    val s = appStrings()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Metadata Group (ObsidianPanel + 1dp ObsidianBorder)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianColors.ObsidianPanel)
                .border(1.dp, ObsidianColors.ObsidianBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = entry.code,
                        color = accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = entry.title,
                        color = ObsidianColors.PureSilver,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = entry.severity.label.uppercase(),
                    color = accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            SettingsHairlineDivider()
            DetailMetaRow(label = s.timestamp, value = formatDateTimeFull(entry.timestampMs), mono = true)
            SettingsHairlineDivider()
            DetailMetaRow(label = s.ecuModule, value = entry.subsystem)
            SettingsHairlineDivider()
            DetailMetaRow(label = s.servicePid, value = entry.pid, mono = true)
            SettingsHairlineDivider()
            DetailMetaRow(label = s.rawFrame, value = entry.rawFrame, mono = true)
            SettingsHairlineDivider()
            DetailMetaRow(label = s.source, value = entry.source)
        }

        // 2. Description & Recommended Action Group
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianColors.ObsidianPanel)
                .border(1.dp, ObsidianColors.ObsidianBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = s.description,
                color = ObsidianColors.DimSilver,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            )
            Text(
                text = entry.description,
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )

            Spacer(modifier = Modifier.height(2.dp))
            SettingsHairlineDivider()
            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = s.recommendedAction,
                color = ObsidianColors.DimSilver,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            )
            Text(
                text = entry.recommendedAction,
                color = ObsidianColors.MutedSilver,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun ActivityLogListView(
    entries: List<ObdActivityEntry>,
    isPaused: Boolean,
    onTogglePause: () -> Unit,
    onSelect: (ObdActivityEntry) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isPaused) ObsidianColors.DimSilver else ObsidianColors.EmeraldNominal)
                )
                Text(
                    text = if (isPaused) s.streamPausedTap else s.liveStreamTap,
                    color = ObsidianColors.DimSilver,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isPaused) ObsidianColors.CobaltSurface else ObsidianColors.ObsidianSubPanel)
                        .clickable { onTogglePause() }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isPaused) s.resume else s.pause,
                        color = if (isPaused) ObsidianColors.CobaltAccent else ObsidianColors.PureSilver,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (entries.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ObsidianColors.CrimsonSurface)
                            .clickable { onClear() }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = s.clear,
                            color = ObsidianColors.CrimsonAlert,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        SettingsHairlineDivider()

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = s.waitingFrames,
                    color = ObsidianColors.DimSilver,
                    fontSize = 11.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                itemsIndexed(entries, key = { _, item -> item.id }) { index, item ->
                    val isTx = item.direction == ObdDirection.TX
                    val dirColor = if (isTx) ObsidianColors.CobaltAccent else ObsidianColors.EmeraldNominal
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(item) }
                            .padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(dirColor.copy(alpha = 0.14f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = item.direction.tag,
                                    color = dirColor,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = item.pid,
                                        color = ObsidianColors.PureSilver,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = item.quickValue,
                                        color = ObsidianColors.MutedSilver,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = formatDateTimeCompact(item.timestampMs),
                                    color = ObsidianColors.DimSilver,
                                    fontSize = 9.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Text(
                            text = "›",
                            color = ObsidianColors.DimSilver,
                            fontSize = 16.sp,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                    if (index < entries.lastIndex) {
                        SettingsHairlineDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityLogDetailView(
    entry: ObdActivityEntry,
    modifier: Modifier = Modifier
) {
    val isTx = entry.direction == ObdDirection.TX
    val dirColor = if (isTx) ObsidianColors.CobaltAccent else ObsidianColors.EmeraldNominal
    val sDetail = appStrings()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Frame Metadata Group (ObsidianPanel + 1dp ObsidianBorder)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianColors.ObsidianPanel)
                .border(1.dp, ObsidianColors.ObsidianBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "PID ${entry.pid}",
                        color = dirColor,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = entry.parameterName,
                        color = ObsidianColors.PureSilver,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (isTx) sDetail.txSentToEcu else sDetail.rxReceivedFromEcu,
                    color = dirColor,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            SettingsHairlineDivider()
            DetailMetaRow(label = sDetail.timestamp, value = formatDateTimeFull(entry.timestampMs), mono = true)
            SettingsHairlineDivider()
            DetailMetaRow(label = sDetail.quickValue, value = entry.quickValue)
            SettingsHairlineDivider()
            DetailMetaRow(label = sDetail.ecuHeader, value = entry.ecuHeader, mono = true)
            SettingsHairlineDivider()
            DetailMetaRow(label = sDetail.rawFrame, value = entry.rawFrame, mono = true)
            SettingsHairlineDivider()
            DetailMetaRow(label = sDetail.formula, value = entry.formula, mono = true)
            SettingsHairlineDivider()
            DetailMetaRow(label = sDetail.source, value = entry.source)
        }

        // 2. Decoded Detail Group
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianColors.ObsidianPanel)
                .border(1.dp, ObsidianColors.ObsidianBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = sDetail.decodedData,
                color = ObsidianColors.DimSilver,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            )
            Text(
                text = entry.decodedDetail,
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun DetailMetaRow(
    label: String,
    value: String,
    mono: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = ObsidianColors.DimSilver,
            fontSize = 10.sp
        )
        Text(
            text = value,
            color = ObsidianColors.PureSilver,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default
        )
    }
}

private fun severityColor(severity: ObdErrorSeverity): Color = when (severity) {
    ObdErrorSeverity.CRITICAL -> ObsidianColors.CrimsonAlert
    ObdErrorSeverity.WARNING -> ObsidianColors.AmberCaution
    ObdErrorSeverity.INFO -> ObsidianColors.MutedSilver
}

private fun formatDateTimeCompact(timestampMs: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    return sdf.format(Date(timestampMs))
}

private fun formatDateTimeFull(timestampMs: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    return sdf.format(Date(timestampMs))
}

/**
 * Checks whether Android's On-Device Offline Speech Packs for Indonesian (`id-ID`)
 * and English (`en-US`) are already installed on Android 13+.
 */
private fun checkOnDeviceOfflinePacks(
    context: Context,
    isId: Boolean,
    onResult: (statusText: String, allReady: Boolean) -> Unit
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    ) {
        onResult(
            if (isId) "Paket offline: Kelola di Android" else "Offline packs: Manage in Android",
            false
        )
        return
    }
    val recognizer = runCatching {
        SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext)
    }.getOrNull() ?: return

    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    runCatching {
        recognizer.checkRecognitionSupport(
            intent,
            context.mainExecutor,
            object : RecognitionSupportCallback {
                override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                    val installed = recognitionSupport.installedOnDeviceLanguages
                        .map { it.lowercase(Locale.US) }
                    val pending = recognitionSupport.pendingOnDeviceLanguages
                        .map { it.lowercase(Locale.US) }
                    val supported = recognitionSupport.supportedOnDeviceLanguages
                        .map { it.lowercase(Locale.US) }

                    val hasId = installed.any { it.startsWith("id") }
                    val hasEn = installed.any { it.startsWith("en") }
                    val pendingId = pending.any { it.startsWith("id") }
                    val supportsId = supported.any { it.startsWith("id") } || hasId || pendingId
                    val supportsEn = supported.any { it.startsWith("en") } || hasEn

                    val idLabel = when {
                        hasId -> if (isId) "ID: Terpasang ✓" else "ID: Installed ✓"
                        pendingId -> if (isId) "ID: Mengunduh..." else "ID: Downloading..."
                        supportsId -> if (isId) "ID: Belum diunduh" else "ID: Not downloaded"
                        else -> if (isId) "ID: Tidak didukung offline di ROM ini" else "ID: Unsupported offline on this ROM"
                    }
                    val enLabel = when {
                        hasEn -> if (isId) "EN: Terpasang ✓" else "EN: Installed ✓"
                        supportsEn -> if (isId) "EN: Belum diunduh" else "EN: Not downloaded"
                        else -> if (isId) "EN: Tidak didukung offline" else "EN: Unsupported offline"
                    }
                    onResult("$idLabel  ·  $enLabel", hasId && hasEn)
                    runCatching { recognizer.destroy() }
                }

                override fun onError(error: Int) {
                    runCatching { recognizer.destroy() }
                }
            }
        )
    }.onFailure {
        runCatching { recognizer.destroy() }
    }
}

/**
 * Triggers Android 13/14+ official On-Device Speech Model download for Indonesian (`id-ID`)
 * and English (`en-US`) directly without requiring the user to hunt through Settings.
 * Falls back to Android Voice Input settings on Android 12 and below.
 */
private fun triggerOrOpenOfflineSpeechPacks(
    context: Context,
    isId: Boolean,
    onStatusUpdate: (statusText: String, allReady: Boolean) -> Unit
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    ) {
        val recognizer = runCatching {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext)
        }.getOrNull()

        if (recognizer != null) {
            onStatusUpdate(
                if (isId) "Memeriksa ketersediaan paket offline..." else "Checking offline pack support...",
                false
            )
            val checkIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            runCatching {
                recognizer.checkRecognitionSupport(
                    checkIntent,
                    context.mainExecutor,
                    object : RecognitionSupportCallback {
                        override fun onSupportResult(support: RecognitionSupport) {
                            val installed = support.installedOnDeviceLanguages.map { it.lowercase(Locale.US) }
                            val supported = support.supportedOnDeviceLanguages.map { it.lowercase(Locale.US) }
                            val targetLocale = if (isId) "id-ID" else "en-US"
                            val prefix = if (isId) "id" else "en"

                            val alreadyInstalled = installed.any { it.startsWith(prefix) }
                            if (alreadyInstalled) {
                                onStatusUpdate(
                                    if (isId) "Paket offline ${targetLocale.uppercase(Locale.US)} sudah terpasang ✓"
                                    else "Offline pack ${targetLocale.uppercase(Locale.US)} already installed ✓",
                                    true
                                )
                                runCatching { recognizer.destroy() }
                                return
                            }

                            val exactMatch = supported.firstOrNull { it.startsWith(prefix) }
                            if (exactMatch == null) {
                                onStatusUpdate(
                                    if (isId) "ROM HP ini tidak menyediakan paket offline Bahasa Indonesia via API Android. Gunakan mode Otomatis."
                                    else "This device ROM does not offer an offline pack for $targetLocale. Use Auto mode.",
                                    false
                                )
                                runCatching { recognizer.destroy() }
                                return
                            }

                            val dlIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, exactMatch)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                onStatusUpdate(
                                    if (isId) "Mengunduh paket offline ($exactMatch)..." else "Downloading offline pack ($exactMatch)...",
                                    false
                                )
                                recognizer.triggerModelDownload(
                                    dlIntent,
                                    context.mainExecutor,
                                    object : ModelDownloadListener {
                                        override fun onProgress(completedPercent: Int) {
                                            onStatusUpdate(
                                                if (isId) "Mengunduh paket offline ($exactMatch): $completedPercent%"
                                                else "Downloading offline pack ($exactMatch): $completedPercent%",
                                                false
                                            )
                                        }

                                        override fun onSuccess() {
                                            checkOnDeviceOfflinePacks(context, isId, onStatusUpdate)
                                            runCatching { recognizer.destroy() }
                                        }

                                        override fun onScheduled() {
                                            onStatusUpdate(
                                                if (isId) "Unduhan dijadwalkan oleh Android (pastikan Wi-Fi aktif)."
                                                else "Download scheduled by Android (ensure Wi-Fi is connected).",
                                                false
                                            )
                                            runCatching { recognizer.destroy() }
                                        }

                                        override fun onError(error: Int) {
                                            onStatusUpdate(
                                                if (isId) "Gagal mengunduh (kode $error). Pastikan internet aktif."
                                                else "Download failed (code $error). Ensure internet is active.",
                                                false
                                            )
                                            runCatching { recognizer.destroy() }
                                        }
                                    }
                                )
                            } else {
                                recognizer.triggerModelDownload(dlIntent)
                                onStatusUpdate(
                                    if (isId) "Unduhan paket offline ($exactMatch) diminta ke Android (cek notifikasi)."
                                    else "Offline pack download ($exactMatch) requested (check notifications).",
                                    false
                                )
                                runCatching { recognizer.destroy() }
                            }
                        }

                        override fun onError(error: Int) {
                            onStatusUpdate(
                                if (isId) "Tidak dapat memeriksa paket offline (kode $error). Gunakan mode Otomatis."
                                else "Unable to check offline packs (code $error). Use Auto mode.",
                                false
                            )
                            runCatching { recognizer.destroy() }
                        }
                    }
                )
            }.onFailure {
                runCatching { recognizer.destroy() }
                openOfflineSpeechPackSettings(context)
            }
            return
        }
    }

    openOfflineSpeechPackSettings(context)
}

/**
 * Fallback for Android < 13: opens Android's Voice Input / Speech settings.
 */
private fun openOfflineSpeechPackSettings(context: Context) {
    val candidates = listOf(
        // 1. Direct Google Speech Recognition & Synthesis offline language manager (Android 12+)
        Intent().apply {
            component = ComponentName(
                "com.google.android.tts",
                "com.google.android.apps.speech.tts.googletts.settings.OfflineSpeechRecognitionSettingsActivity"
            )
        },
        // 2. Google App Voice / Offline Speech settings
        Intent("com.google.android.googlequicksearchbox.action.VOICE_SETTINGS"),
        // 3. Android system Voice Input settings (tap gear icon next to Google Speech Services)
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
        // 4. Google Speech Recognition & Synthesis app info (Storage / Offline packs)
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:com.google.android.tts")),
        // 5. Text-to-Speech / Speech Services settings fallback
        Intent("com.android.settings.TTS_SETTINGS"),
        // 5. System Languages fallback
        Intent(Settings.ACTION_LOCALE_SETTINGS),
        // 6. Final fallback to Android Settings
        Intent(Settings.ACTION_SETTINGS)
    )

    for (intent in candidates) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (launched) return
    }
}

@Composable
private fun AlarmSettingsView(
    telemetry: VehicleTelemetry,
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onWelcomeSoundModeChange: (WelcomeSoundMode) -> Unit,
    onEngineOffVoiceReminderChange: (Boolean) -> Unit,
    onVoiceButtonStyleChange: (VoiceButtonStyle) -> Unit,
    onTripRecordingEnabledChange: (Boolean) -> Unit,
    onTopBarBrandLogoChange: (TopBarBrandLogo) -> Unit,
    onRoadEffectEnabledChange: (Boolean) -> Unit,
    launcherSettings: LauncherSettings,
    hasOverlayPermission: Boolean,
    hasLocationPermission: Boolean = true,
    onDockEnabledChange: (Boolean) -> Unit,
    onDockDisplayModeChange: (DockDisplayMode) -> Unit,
    onDockPositionChange: (DockPosition) -> Unit,
    onDockSizeChange: (DockSize) -> Unit,
    onAppIconSizeChange: (AppIconSize) -> Unit,
    onOpenBackgroundPicker: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenHomeLauncherSettings: () -> Unit,
    onSpeedLockThresholdChange: (Int) -> Unit,
    onTpmsLowPsiChange: (Float) -> Unit,
    onTpmsHighPsiChange: (Float) -> Unit,
    onTpmsHighTempChange: (Int) -> Unit,
    onCoolantOverheatChange: (Int) -> Unit,
    onBatteryLowChange: (Float) -> Unit,
    onBatteryHighChange: (Float) -> Unit,
    onResetToStandard: () -> Unit,
    onReplayAppTour: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val sliderColors = SliderDefaults.colors(
        thumbColor = ObsidianSelectedColor,
        activeTrackColor = ObsidianSelectedColor,
        inactiveTrackColor = ObsidianTrackColor
    )

    val context = LocalContext.current
    val isIdLang = currentLanguage == AppLanguage.ID
    var offlinePackStatus by remember {
        mutableStateOf(
            if (isIdLang) "Memeriksa paket offline..." else "Checking offline packs..."
        )
    }
    var offlinePackReady by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val tourRegistry = LocalAppTourRegistry.current
    var dockSectionY by remember { mutableIntStateOf(0) }

    LaunchedEffect(currentLanguage) {
        checkOnDeviceOfflinePacks(context, isIdLang) { statusText, allReady ->
            offlinePackStatus = statusText
            offlinePackReady = allReady
        }
    }

    LaunchedEffect(tourRegistry?.activeStep, dockSectionY, scrollState.maxValue) {
        if (tourRegistry?.activeStep == AppTourStep.SETTINGS_DOCK &&
            dockSectionY > 0 &&
            scrollState.maxValue in 1 until Int.MAX_VALUE
        ) {
            val targetScroll = (dockSectionY - 12).coerceIn(0, scrollState.maxValue)
            if (abs(scrollState.value - targetScroll) > 6) {
                scrollState.animateScrollTo(targetScroll)
            }
            delay(32L)
            tourRegistry.refreshTarget(AppTourTarget.SETTINGS_DOCK)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        // 1. Language (flat row, no box, no redundant title)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = s.languageLabel,
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            ObsidianSegmentedRow {
                AppLanguage.entries.forEach { lang ->
                    val selected = lang == currentLanguage
                    ObsidianSegment(
                        text = lang.displayName,
                        selected = selected,
                        onClick = { onLanguageChange(lang) }
                    )
                }
            }
        }
        SettingsHairlineDivider()

        // 2. Welcome Sound on Engine Start (flat row)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = s.welcomeSoundLabel,
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 2
            )
            Spacer(modifier = Modifier.width(8.dp))
            ObsidianSegmentedRow {
                listOf(
                    WelcomeSoundMode.OFF to s.offLabel,
                    WelcomeSoundMode.CHIME to s.chimeModeLabel,
                    WelcomeSoundMode.VOICE to s.voiceModeLabel
                ).forEach { (mode, label) ->
                    val selected = telemetry.welcomeSoundMode == mode
                    ObsidianSegment(
                        text = label,
                        selected = selected,
                        onClick = { onWelcomeSoundModeChange(mode) }
                    )
                }
            }
        }
        SettingsHairlineDivider()

        // 3. Engine-OFF Voice Reminder Toggle (flat row)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = s.voiceReminderLabel,
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 2
            )
            Spacer(modifier = Modifier.width(8.dp))
            ObsidianToggle(
                checked = telemetry.engineOffVoiceReminderEnabled,
                onCheckedChange = { onEngineOffVoiceReminderChange(it) }
            )
        }
        SettingsHairlineDivider()

        // 3b. Spoken answers for voice commands (Android TTS)
        val voiceReplyOn by VoiceReplyPolicy.enabled.collectAsState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isIdLang) "Jawab dengan suara" else "Answer with voice",
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            ObsidianToggle(
                checked = voiceReplyOn,
                onCheckedChange = { VoiceReplyPolicy.setEnabled(context, it) }
            )
        }
        SettingsHairlineDivider()

        // 3c. "Hey Rio" wake word (offline, off by default)
        val wakeWordOn by WakeWordSignals.enabled.collectAsState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isIdLang) "Panggil Rio dengan suara" else "Wake Rio by voice",
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            ObsidianToggle(
                checked = wakeWordOn,
                onCheckedChange = { on ->
                    // First time on: record the driver's own voice right away
                    if (on && WakeWordSignals.voices.value.isEmpty()) WakeWordSignals.startEnrollment(context)
                    else WakeWordSignals.setEnabled(context, on)
                }
            )
        }
        if (wakeWordOn) {
            val voices by WakeWordSignals.voices.collectAsState()
            val enrollment by WakeWordSignals.enrollment.collectAsState()
            val phrase by WakeWordSignals.phrase.collectAsState()
            var editPhrase by remember { mutableStateOf(false) }
            var confirmDelete by remember { mutableStateOf<Int?>(null) }
            val voiceLabel: (Int) -> String = { if (isIdLang) "Suara $it" else "Voice $it" }

            // The one wake phrase everybody records
            WakeVoiceRow(
                text = (if (isIdLang) "Kata panggil: " else "Wake phrase: ") + "\"$phrase\"",
                textColor = ObsidianColors.MutedSilver
            ) {
                ObsidianTextAction(
                    text = if (isIdLang) "Ubah" else "Change",
                    onClick = { editPhrase = true },
                    color = ObsidianColors.MutedSilver
                )
            }
            // One row per recorded person: re-record / delete
            voices.forEach { voice ->
                WakeVoiceRow(text = voiceLabel(voice), textColor = ObsidianColors.MutedSilver) {
                    ObsidianTextAction(
                        text = if (isIdLang) "Rekam ulang" else "Re-record",
                        onClick = { WakeWordSignals.startEnrollment(context, voice) },
                        color = ObsidianColors.MutedSilver
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    ObsidianTextAction(
                        text = if (isIdLang) "Hapus" else "Delete",
                        onClick = { confirmDelete = voice },
                        color = ObsidianColors.CrimsonAlert
                    )
                }
            }
            when {
                voices.isEmpty() -> WakeVoiceRow(
                    text = if (isIdLang) "Rekam suaramu agar Rio mengenali" else "Record your voice so Rio knows it",
                    textColor = ObsidianColors.AmberCaution
                ) {
                    ObsidianTextAction(
                        text = if (isIdLang) "Rekam" else "Record",
                        onClick = { WakeWordSignals.startEnrollment(context) },
                        color = permissionActionColor(false)
                    )
                }
                voices.size < WakeTemplateMatcher.MAX_VOICES -> WakeVoiceRow(
                    text = if (isIdLang) "Orang lain juga bisa memanggil" else "Let someone else call Rio too",
                    textColor = ObsidianColors.DimSilver
                ) {
                    ObsidianTextAction(
                        text = if (isIdLang) "Tambah suara" else "Add voice",
                        onClick = { WakeWordSignals.startEnrollment(context) }
                    )
                }
            }

            enrollment?.let { e ->
                VoiceEnrollDialog(
                    enrollment = e,
                    phrase = phrase,
                    isIdLang = isIdLang,
                    onCancel = { WakeWordSignals.cancelEnrollment(context) },
                    onFinished = { WakeWordSignals.finishEnrollment() }
                )
            }
            confirmDelete?.let { voice ->
                AlertDialog(
                    onDismissRequest = { confirmDelete = null },
                    containerColor = ObsidianColors.ObsidianPanel,
                    title = {
                        Text(
                            text = if (isIdLang) "Hapus \"${voiceLabel(voice)}\"?" else "Delete \"${voiceLabel(voice)}\"?",
                            color = ObsidianColors.PureSilver,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    text = {
                        Text(
                            text = if (isIdLang) "Rio tidak akan merespons panggilan dari suara ini lagi."
                            else "Rio will no longer respond to this voice.",
                            color = ObsidianColors.MutedSilver,
                            fontSize = 12.sp
                        )
                    },
                    confirmButton = {
                        ObsidianTextAction(
                            text = if (isIdLang) "Hapus" else "Delete",
                            onClick = {
                                WakeWordSignals.deleteVoice(context, voice)
                                confirmDelete = null
                            },
                            color = ObsidianColors.CrimsonAlert
                        )
                    },
                    dismissButton = {
                        ObsidianTextAction(
                            text = if (isIdLang) "Batal" else "Cancel",
                            onClick = { confirmDelete = null },
                            color = ObsidianColors.MutedSilver
                        )
                    }
                )
            }
            if (editPhrase) {
                WakePhraseDialog(
                    current = phrase,
                    hasVoices = voices.isNotEmpty(),
                    isIdLang = isIdLang,
                    onDismiss = { editPhrase = false },
                    onSave = {
                        editPhrase = false
                        WakeWordSignals.setPhrase(context, it)
                    }
                )
            }
        }
        SettingsHairlineDivider()

        // 4. Voice Button Style (flat row: Top Bar [default] | Floating AssistiveTouch Glass)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = s.voiceButtonStyleLabel,
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 2
            )
            Spacer(modifier = Modifier.width(8.dp))
            ObsidianSegmentedRow {
                listOf(
                    VoiceButtonStyle.TOP_BAR to s.voiceButtonTopBar,
                    VoiceButtonStyle.FLOATING to s.voiceButtonFloating
                ).forEach { (style, label) ->
                    val selected = telemetry.voiceButtonStyle == style
                    ObsidianSegment(
                        text = label,
                        selected = selected,
                        onClick = { onVoiceButtonStyleChange(style) }
                    )
                }
            }
        }
        SettingsHairlineDivider()

        // 5. Trip History GPS Recording Toggle (flat row: On | Off)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = s.tripRecordingLabel,
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 2
            )
            Spacer(modifier = Modifier.width(8.dp))
            val effectiveTripRecording = telemetry.tripRecordingEnabled && hasLocationPermission
            ObsidianToggle(
                checked = effectiveTripRecording,
                onCheckedChange = { onTripRecordingEnabledChange(it) }
            )
        }
        SettingsHairlineDivider()

        // 6. Road Motion Effect Toggle (flat row: On | Off)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = s.roadEffectLabel,
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 2
            )
            Spacer(modifier = Modifier.width(8.dp))
            ObsidianToggle(
                checked = telemetry.roadEffectEnabled,
                onCheckedChange = { onRoadEffectEnabledChange(it) }
            )
        }
        SettingsHairlineDivider()

        // 7. Top Bar Brand Logo Selector (flat row: RioSense | Kia Classic | Kia Modern)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = s.brandLogoLabel,
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 2
            )
            Spacer(modifier = Modifier.width(8.dp))
            ObsidianSegmentedRow {
                TopBarBrandLogo.entries.forEach { logo ->
                    val selected = telemetry.topBarBrandLogo == logo
                    ObsidianSegmentBox(
                        selected = selected,
                        onClick = { onTopBarBrandLogoChange(logo) }
                    ) {
                        when (logo) {
                            // Single-colour tint so the silver wordmark stays readable on the silver "selected" pill
                            TopBarBrandLogo.RIOSENSE -> Image(
                                painter = painterResource(id = R.drawable.riosense_wordmark),
                                contentDescription = "RioSense",
                                contentScale = ContentScale.Fit,
                                colorFilter = ColorFilter.tint(obsidianSegmentTextColor(selected)),
                                modifier = Modifier.height(10.dp)
                            )

                            TopBarBrandLogo.KIA_CLASSIC -> Image(
                                painter = painterResource(id = R.drawable.ic_kia_classic),
                                contentDescription = "Kia Classic",
                                contentScale = ContentScale.Fit,
                                alpha = if (selected) 1f else 0.55f,
                                modifier = Modifier.height(14.dp)
                            )

                            TopBarBrandLogo.KIA_MODERN -> Image(
                                painter = painterResource(id = R.drawable.ic_kia_modern),
                                contentDescription = "Kia Modern",
                                contentScale = ContentScale.Fit,
                                alpha = if (selected) 1f else 0.55f,
                                modifier = Modifier.height(10.dp)
                            )
                        }
                    }
                }
            }
        }
        SettingsHairlineDivider()

        // 7b. RioSense logo splash on wake (smart: skipped after a full HU boot)
        val splashOn by SplashPolicy.enabled.collectAsState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isIdLang) "Logo saat menyala" else "Logo on wake",
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            ObsidianToggle(
                checked = splashOn,
                onCheckedChange = { SplashPolicy.setEnabled(context, it) }
            )
        }
        SettingsHairlineDivider()

        // 6. Voice Command Offline Pack (flat row: inline status left + Download / Delete pill right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (isIdLang) "Perintah suara offline" else "Offline voice pack",
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = offlinePackStatus,
                    color = if (offlinePackReady) ObsidianColors.EmeraldNominal else ObsidianColors.DimSilver,
                    fontSize = 10.sp,
                    maxLines = 2
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (offlinePackReady) {
                ObsidianTextAction(
                    text = s.voiceSttDeleteBtn,
                    color = ObsidianColors.CrimsonAlert,
                    onClick = { showDeleteConfirm = true }
                )
            } else {
                ObsidianTextAction(
                    text = s.voiceSttDownloadBtn,
                    onClick = {
                        triggerOrOpenOfflineSpeechPacks(
                            context = context,
                            isId = isIdLang,
                            onStatusUpdate = { statusText, allReady ->
                                offlinePackStatus = statusText
                                offlinePackReady = allReady
                            }
                        )
                    }
                )
            }
        }

        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                containerColor = Color(0xFF14171F),
                titleContentColor = ObsidianColors.PureSilver,
                textContentColor = ObsidianColors.MutedSilver,
                title = {
                    Text(
                        text = s.voiceSttDeleteConfirmTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Text(
                        text = s.voiceSttDeleteConfirmBody,
                        fontSize = 12.sp
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDeleteConfirm = false
                            openOfflineSpeechPackSettings(context)
                        }
                    ) {
                        Text(
                            text = s.voiceSttDeleteBtn,
                            color = ObsidianColors.CrimsonAlert,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) {
                        Text(
                            text = s.cancel,
                            color = ObsidianColors.DimSilver
                        )
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Grouped Launcher & Global Dock Container
        val isDefaultHome = rememberIsDefaultLauncher()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { dockSectionY = it.positionInParent().y.roundToInt() }
                .tourTarget(AppTourTarget.SETTINGS_DOCK)
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianColors.ObsidianPanel)
                .border(1.dp, ObsidianColors.ObsidianBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            Text(
                text = s.launcherSectionTitle,
                color = ObsidianColors.DimSilver,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.7.sp,
                modifier = Modifier.padding(bottom = 4.dp)
            )

            // 1. Global Dock On / Off
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.globalDockLabel,
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                ObsidianToggle(
                    // Dock only really shows with overlay permission, so the switch reflects that
                    checked = launcherSettings.dockEnabled && hasOverlayPermission,
                    onCheckedChange = { onDockEnabledChange(it) }
                )
            }

            if (launcherSettings.dockEnabled && hasOverlayPermission) {
                SettingsHairlineDivider()

                // 2. Display Mode: Always | Edge Swipe (4 sides)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.dockModeLabel,
                        color = ObsidianColors.PureSilver,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    ObsidianSegmentedRow {
                        listOf(
                            DockDisplayMode.ALWAYS_VISIBLE to s.dockModeAlways,
                            DockDisplayMode.AUTO_HIDE_SWIPE to s.dockModeAutoHide
                        ).forEach { (mode, label) ->
                            val selected = launcherSettings.dockDisplayMode == mode
                            ObsidianSegment(
                                text = label,
                                selected = selected,
                                onClick = { onDockDisplayModeChange(mode) }
                            )
                        }
                    }
                }

                SettingsHairlineDivider()

                // 3. Position selector (when Always) or 4-edge hint (when Auto-Hide)
                if (launcherSettings.dockDisplayMode == DockDisplayMode.ALWAYS_VISIBLE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.dockPositionLabel,
                            color = ObsidianColors.PureSilver,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        ObsidianSegmentedRow {
                            listOf(
                                DockPosition.BOTTOM to s.dockPosBottom,
                                DockPosition.TOP to s.dockPosTop,
                                DockPosition.LEFT to s.dockPosLeft,
                                DockPosition.RIGHT to s.dockPosRight
                            ).forEach { (pos, label) ->
                                val selected = launcherSettings.dockPosition == pos
                                ObsidianSegment(
                                    text = label,
                                    selected = selected,
                                    onClick = { onDockPositionChange(pos) }
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = s.dockSwipeAnyEdgeHint,
                        color = ObsidianColors.MutedSilver,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(vertical = 9.dp)
                    )
                }

                SettingsHairlineDivider()

                // 3b. Dock Size (Small | Medium | Large)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.dockSizeLabel,
                        color = ObsidianColors.PureSilver,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    ObsidianSegmentedRow {
                        listOf(
                            DockSize.SMALL to s.iconSizeSmall,
                            DockSize.MEDIUM to s.iconSizeMedium,
                            DockSize.LARGE to s.iconSizeLarge
                        ).forEach { (size, label) ->
                            val selected = launcherSettings.dockSize == size
                            ObsidianSegment(
                                text = label,
                                selected = selected,
                                onClick = { onDockSizeChange(size) }
                            )
                        }
                    }
                }

                SettingsHairlineDivider()

                // 4. Global Overlay Permission Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = s.overlayPermissionLabel,
                            color = ObsidianColors.PureSilver,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    ObsidianTextAction(
                        text = if (hasOverlayPermission) s.defaultLauncherChange else s.overlayPermissionAction,
                        color = permissionActionColor(hasOverlayPermission),
                        onClick = { onRequestOverlayPermission() }
                    )
                }
            }

            SettingsHairlineDivider()

            // 4b. Smart Island: Usage access lets the Dynamic Island hide an activity while its own app
            //     (Maps, Spotify, YouTube Music, ...) is on screen
            val hasUsageAccess = rememberStatusOnResume { ForegroundAppTracker.hasUsageAccess(it) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Smart Island",
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                )
                ObsidianTextAction(
                    text = if (hasUsageAccess) s.defaultLauncherChange else s.overlayPermissionAction,
                    color = permissionActionColor(hasUsageAccess),
                    onClick = { ForegroundAppTracker.openUsageAccessSettings(context) }
                )
            }

            SettingsHairlineDivider()

            // 5. App Drawer Icon Size (Small | Medium | Large)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.appIconSizeLabel,
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                ObsidianSegmentedRow {
                    listOf(
                        AppIconSize.SMALL to s.iconSizeSmall,
                        AppIconSize.MEDIUM to s.iconSizeMedium,
                        AppIconSize.LARGE to s.iconSizeLarge
                    ).forEach { (size, label) ->
                        val selected = launcherSettings.appIconSize == size
                        ObsidianSegment(
                            text = label,
                            selected = selected,
                            onClick = { onAppIconSizeChange(size) }
                        )
                    }
                }
            }

            SettingsHairlineDivider()

            // 5b. Icon style: Original | Obsidian | Mono | Icon Pack (pack option only when one is installed)
            val iconStyle by IconStyler.style.collectAsState()
            val selectedPack by IconStyler.iconPack.collectAsState()
            val installedPacks by produceState(initialValue = emptyList<IconPackInfo>()) {
                value = withContext(Dispatchers.IO) { IconPackManager.installedPacks(context) }
            }
            var showPackPicker by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isIdLang) "Gaya ikon" else "Icon style",
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                // Visual picker: each option previews real app icons in that style (instead of a text label)
                val previewPx = with(LocalDensity.current) { 22.dp.roundToPx() }
                val previews by produceState<Map<IconStyle, List<ImageBitmap>>>(initialValue = emptyMap(), selectedPack) {
                    value = withContext(Dispatchers.IO) {
                        IconStyler.previewSet(context, previewPx).mapValues { (_, icons) -> icons.map { it.asImageBitmap() } }
                    }
                }
                ObsidianSegmentedRow {
                    val styles = buildList {
                        add(IconStyle.ORIGINAL); add(IconStyle.OBSIDIAN); add(IconStyle.MONO)
                        if (installedPacks.isNotEmpty()) add(IconStyle.ICON_PACK)
                    }
                    styles.forEach { style ->
                        ObsidianSegmentBox(
                            selected = iconStyle == style,
                            onClick = {
                                if (style != IconStyle.ICON_PACK) {
                                    IconStyler.setStyle(context, style)
                                } else {
                                    val current = selectedPack?.takeIf { sel -> installedPacks.any { it.packageName == sel } }
                                    when {
                                        installedPacks.size == 1 -> IconStyler.setIconPack(context, installedPacks.first().packageName)
                                        current != null -> IconStyler.setIconPack(context, current)
                                        else -> showPackPicker = true
                                    }
                                }
                            }
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                val icons = previews[style].orEmpty()
                                if (icons.isEmpty()) {
                                    // Still loading: keep the segment's size stable
                                    Spacer(modifier = Modifier.size(width = 48.dp, height = 22.dp))
                                } else {
                                    icons.forEach { icon ->
                                        Image(
                                            bitmap = icon,
                                            contentDescription = when (style) {
                                                IconStyle.OBSIDIAN -> "Obsidian"
                                                IconStyle.MONO -> "Mono"
                                                IconStyle.ICON_PACK -> "Icon pack"
                                                IconStyle.ORIGINAL -> if (isIdLang) "Asli" else "Original"
                                            },
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Chosen icon pack (only while the Icon Pack style is active)
            if (iconStyle == IconStyle.ICON_PACK && installedPacks.isNotEmpty()) {
                SettingsHairlineDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Icon pack",
                        color = ObsidianColors.PureSilver,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = installedPacks.firstOrNull { it.packageName == selectedPack }?.label ?: "—",
                        color = ObsidianColors.MutedSilver,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    if (installedPacks.size > 1) {
                        ObsidianTextAction(
                            text = s.defaultLauncherChange,
                            onClick = { showPackPicker = true }
                        )
                    }
                }
            }
            if (showPackPicker) {
                AlertDialog(
                    onDismissRequest = { showPackPicker = false },
                    containerColor = ObsidianColors.ObsidianPanel,
                    title = {
                        Text(
                            text = if (isIdLang) "Pilih icon pack" else "Choose icon pack",
                            color = ObsidianColors.PureSilver,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    text = {
                        Column {
                            installedPacks.forEach { pack ->
                                Text(
                                    text = pack.label,
                                    color = if (pack.packageName == selectedPack) ObsidianColors.EmeraldNominal else ObsidianColors.PureSilver,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            showPackPicker = false
                                            IconStyler.setIconPack(context, pack.packageName)
                                        }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                )
                            }
                        }
                    },
                    confirmButton = {
                        ObsidianTextAction(
                            text = s.cancel,
                            color = ObsidianColors.MutedSilver,
                            onClick = { showPackPicker = false }
                        )
                    }
                )
            }

            SettingsHairlineDivider()

            // 6. Background Row with Live Preview Swatch (opens slide-up selector over App List)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenBackgroundPicker() }
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.backgroundTitle,
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = appDrawerBackgroundLabel(launcherSettings.appDrawerBackground, s),
                        color = ObsidianColors.MutedSilver,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                    AppDrawerBackgroundCanvas(
                        preset = launcherSettings.appDrawerBackground,
                        isPreview = true,
                        modifier = Modifier
                            .size(width = 54.dp, height = 24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(0.8.dp, ObsidianColors.ObsidianSubBorder, RoundedCornerShape(6.dp))
                    )
                }
            }

            SettingsHairlineDivider()

            // 7. Default Android Home Launcher Shortcut
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = s.defaultLauncherLabel,
                        color = ObsidianColors.PureSilver,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                // Not default: "Set as Default". Default: "Change" to switch launcher anytime.
                ObsidianTextAction(
                    text = if (isDefaultHome) s.defaultLauncherChange else s.defaultLauncherAction,
                    color = permissionActionColor(isDefaultHome),
                    onClick = { onOpenHomeLauncherSettings() }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Grouped Alarm Thresholds Container (subtle low-contrast Obsidian border box)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianColors.ObsidianPanel)
                .border(1.dp, ObsidianColors.ObsidianBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Status & Reset Standard Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (telemetry.isCustomAlertSettings) {
                        s.customThresholdsActive
                    } else {
                        s.standardDefaultsActive
                    },
                    color = if (telemetry.isCustomAlertSettings) ObsidianColors.CobaltAccent else ObsidianColors.DimSilver,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
                ObsidianTextAction(
                    text = s.resetStandard,
                    enabled = telemetry.isCustomAlertSettings,
                    onClick = { onResetToStandard() }
                )
            }

            SettingsHairlineDivider()

            // Single-item threshold: Door Lock Speed
            ThresholdSliderItem(
                label = s.doorLockLabel,
                valueText = "${telemetry.speedLockAlarmThresholdKmh} km/h",
                standardText = "${s.stdPrefix}: ${VehicleTelemetry.DEFAULT_SPEED_LOCK_THRESHOLD_KMH} km/h",
                value = telemetry.speedLockAlarmThresholdKmh.toFloat(),
                valueRange = 10f..60f,
                onValueChange = { onSpeedLockThresholdChange(it.toInt()) },
                sliderColors = sliderColors
            )

            SettingsHairlineDivider()

            // Single-item threshold: Engine Coolant Overheat
            ThresholdSliderItem(
                label = s.coolantLabel,
                valueText = "${telemetry.coolantOverheatThresholdC} °C",
                standardText = "${s.stdPrefix}: ${VehicleTelemetry.DEFAULT_COOLANT_OVERHEAT_C} °C",
                value = telemetry.coolantOverheatThresholdC.toFloat(),
                valueRange = 92f..118f,
                onValueChange = { onCoolantOverheatChange(it.toInt()) },
                sliderColors = sliderColors
            )

            // Titled Multi-item Group: Tire TPMS Alarm (subtle Obsidian border box)
            SettingsGroupSection(title = s.tpmsSection) {
                ThresholdSliderItem(
                    label = s.tpmsLowLabel,
                    valueText = "${String.format("%.1f", telemetry.tpmsLowThresholdPsi)} PSI",
                    standardText = "${s.stdPrefix}: ${String.format("%.1f", VehicleTelemetry.DEFAULT_TPMS_LOW_PSI)} PSI",
                    value = telemetry.tpmsLowThresholdPsi,
                    valueRange = 18f..32f,
                    onValueChange = onTpmsLowPsiChange,
                    sliderColors = sliderColors
                )
                ThresholdSliderItem(
                    label = s.tpmsHighLabel,
                    valueText = "${String.format("%.1f", telemetry.tpmsHighThresholdPsi)} PSI",
                    standardText = "${s.stdPrefix}: ${String.format("%.1f", VehicleTelemetry.DEFAULT_TPMS_HIGH_PSI)} PSI",
                    value = telemetry.tpmsHighThresholdPsi,
                    valueRange = 34f..45f,
                    onValueChange = onTpmsHighPsiChange,
                    sliderColors = sliderColors
                )
                ThresholdSliderItem(
                    label = s.tpmsTempLabel,
                    valueText = "${telemetry.tpmsHighTempC} °C",
                    standardText = "${s.stdPrefix}: ${VehicleTelemetry.DEFAULT_TPMS_HIGH_TEMP_C} °C",
                    value = telemetry.tpmsHighTempC.toFloat(),
                    valueRange = 35f..65f,
                    onValueChange = { onTpmsHighTempChange(it.toInt()) },
                    sliderColors = sliderColors
                )
            }

            // Titled Multi-item Group: Battery Voltage Alarm (subtle Obsidian border box)
            SettingsGroupSection(title = s.batterySection) {
                ThresholdSliderItem(
                    label = s.batteryLowLabel,
                    valueText = "${String.format("%.1f", telemetry.batteryLowThresholdV)} V",
                    standardText = "${s.stdPrefix}: ${String.format("%.1f", VehicleTelemetry.DEFAULT_BATTERY_LOW_V)} V",
                    value = telemetry.batteryLowThresholdV,
                    valueRange = 10.5f..12.6f,
                    onValueChange = onBatteryLowChange,
                    sliderColors = sliderColors
                )
                ThresholdSliderItem(
                    label = s.batteryHighLabel,
                    valueText = "${String.format("%.1f", telemetry.batteryHighThresholdV)} V",
                    standardText = "${s.stdPrefix}: ${String.format("%.1f", VehicleTelemetry.DEFAULT_BATTERY_HIGH_V)} V",
                    value = telemetry.batteryHighThresholdV,
                    valueRange = 14.4f..16.0f,
                    onValueChange = onBatteryHighChange,
                    sliderColors = sliderColors
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Diagnostics: live RioSense RAM, head-unit free RAM and storage (refreshed every 5 s while open)
        var health by remember { mutableStateOf<SystemHealthSnapshot?>(null) }
        LaunchedEffect(Unit) {
            while (true) {
                health = withContext(Dispatchers.IO) { SystemHealth.snapshot(context) }
                delay(5_000L)
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianColors.ObsidianPanel)
                .border(1.dp, ObsidianColors.ObsidianBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = if (isIdLang) "DIAGNOSTIK" else "DIAGNOSTICS",
                color = ObsidianColors.DimSilver,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.7.sp,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            val h = health
            DiagnosticsRow(
                label = if (isIdLang) "RAM RioSense" else "RioSense RAM",
                value = h?.let { "${it.rioSenseRamMb} MB" } ?: "—"
            )
            SettingsHairlineDivider()
            DiagnosticsRow(
                label = if (isIdLang) "RAM HU tersedia" else "Head unit free RAM",
                value = h?.let {
                    "${SystemHealth.formatBytes(it.availableRamMb * 1024L * 1024L)} / ${SystemHealth.formatBytes(it.totalRamMb * 1024L * 1024L)}"
                } ?: "—",
                valueColor = if (h?.lowRam == true) ObsidianColors.AmberCaution else ObsidianColors.MutedSilver
            )
            SettingsHairlineDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isIdLang) "Penyimpanan tersedia" else "Free storage",
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = h?.let { "${SystemHealth.formatBytes(it.freeStorageBytes)} (${it.freeStoragePercent}%)" } ?: "—",
                    color = if (h?.isStorageLow == true) ObsidianColors.AmberCaution else ObsidianColors.MutedSilver,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
                // Orange "Manage" only when storage is low (same rule as missing permissions)
                if (h?.isStorageLow == true) {
                    ObsidianTextAction(
                        text = if (isIdLang) "Kelola" else "Manage",
                        color = permissionActionColor(false),
                        onClick = { SystemHealth.openStorageSettings(context) }
                    )
                }
            }
            SettingsHairlineDivider()
            // Auto RAM optimizer (closes long-unused background apps on early memory pressure)
            val ramOptimizeOn by BackgroundAppTrimmer.enabled.collectAsState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isIdLang) "Optimasi RAM otomatis" else "Auto RAM optimizer",
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                ObsidianToggle(
                    checked = ramOptimizeOn,
                    onCheckedChange = { BackgroundAppTrimmer.setEnabled(context, it) }
                )
            }
            val lastTrim by BackgroundAppTrimmer.lastRun.collectAsState()
            if (ramOptimizeOn) {
                SettingsHairlineDivider()
                DiagnosticsRow(
                    label = if (isIdLang) "Terakhir dioptimasi" else "Last optimized",
                    value = lastTrim?.let { run ->
                        val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(run.timeMs))
                        if (isIdLang) "$time · ${run.closedCount} app ditutup" else "$time · ${run.closedCount} apps closed"
                    } ?: if (isIdLang) "Belum perlu" else "Not needed yet"
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Replay App Tour (flat settings row: label left, text action right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isIdLang) "Panduan Pengaturan Awal" else "App Setup Tour",
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
            )
            ObsidianTextAction(
                text = if (isIdLang) "Ulangi" else "Replay",
                onClick = { onReplayAppTour() }
            )
        }
    }
}

/** Read-only settings row: label left, live value right. */
@Composable
private fun DiagnosticsRow(
    label: String,
    value: String,
    valueColor: Color = ObsidianColors.MutedSilver
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = ObsidianColors.PureSilver,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun SettingsHairlineDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(ObsidianColors.ObsidianHairline)
    )
}

@Composable
private fun SettingsGroupSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianColors.ObsidianSubPanel)
            .border(1.dp, ObsidianColors.ObsidianSubBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            color = ObsidianColors.DimSilver,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.7.sp
        )
        content()
    }
}

@Composable
private fun ThresholdSliderItem(
    label: String,
    valueText: String,
    standardText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    sliderColors: androidx.compose.material3.SliderColors
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = ObsidianColors.MutedSilver,
                fontSize = 10.5.sp,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = standardText,
                    color = ObsidianColors.DimSilver,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = valueText,
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = sliderColors,
            modifier = Modifier.height(30.dp)
        )
    }
}

/** Indented sub-row under the "Hai Rio" toggle: a recorded voice or the recording status, plus actions. */
@Composable
private fun WakeVoiceRow(
    text: String,
    textColor: androidx.compose.ui.graphics.Color,
    actions: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 2.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = text, color = textColor, fontSize = 10.sp, modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.width(8.dp))
        actions()
    }
}

/** Edit the single wake phrase; warns that existing voices must be recorded again. */
@Composable
private fun WakePhraseDialog(
    current: String,
    hasVoices: Boolean,
    isIdLang: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(current) }
    val changed = text.trim().isNotEmpty() && text.trim() != current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianColors.ObsidianPanel,
        title = {
            Text(
                text = if (isIdLang) "Kata panggil" else "Wake phrase",
                color = ObsidianColors.PureSilver,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(24) },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = ObsidianColors.PureSilver, fontSize = 14.sp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isIdLang) "Pakai 2–4 suku kata yang jarang diucapkan saat ngobrol, misal \"Hey Rio\"."
                    else "Use 2–4 syllables you rarely say in conversation, e.g. \"Hey Rio\".",
                    color = ObsidianColors.MutedSilver,
                    fontSize = 11.sp
                )
                if (hasVoices && changed) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isIdLang) "Semua suara perlu direkam ulang." else "All voices will need to be recorded again.",
                        color = ObsidianColors.AmberCaution,
                        fontSize = 11.sp
                    )
                }
            }
        },
        confirmButton = {
            ObsidianTextAction(
                text = if (isIdLang) "Simpan" else "Save",
                onClick = { onSave(text) },
                enabled = changed
            )
        },
        dismissButton = {
            ObsidianTextAction(
                text = if (isIdLang) "Batal" else "Cancel",
                onClick = onDismiss,
                color = ObsidianColors.MutedSilver
            )
        }
    )
}
