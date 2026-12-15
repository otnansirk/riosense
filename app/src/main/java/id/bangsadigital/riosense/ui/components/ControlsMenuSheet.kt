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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.model.ActiveTripState
import id.bangsadigital.riosense.model.AppIconSize
import id.bangsadigital.riosense.model.MapPoiCategory
import id.bangsadigital.riosense.model.DockDisplayMode
import id.bangsadigital.riosense.model.DockPosition
import id.bangsadigital.riosense.model.DockSize
import id.bangsadigital.riosense.model.HomeStageBackdropMode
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    onHomeStageBackdropModeChange: (HomeStageBackdropMode) -> Unit,
    onToggleLiveMapPoiCategory: (MapPoiCategory) -> Unit,
    onRoadEffectEnabledChange: (Boolean) -> Unit,
    launcherSettings: LauncherSettings,
    hasOverlayPermission: Boolean,
    hasLocationPermission: Boolean = true,
    hasMicPermission: Boolean = false,
    onDockEnabledChange: (Boolean) -> Unit,
    onDockDisplayModeChange: (DockDisplayMode) -> Unit,
    onDockPositionChange: (DockPosition) -> Unit,
    onDockSizeChange: (DockSize) -> Unit,
    onAppIconSizeChange: (AppIconSize) -> Unit,
    onOpenBackgroundPicker: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestLocationPermission: () -> Unit = {},
    onRequestMicPermission: () -> Unit = {},
    onOpenHomeLauncherSettings: () -> Unit,
    initialTab: ControlsTab? = null,
    autoEditOdometerTrigger: Long = 0L,
    tripHistory: List<TripRecord>,
    activeTrip: ActiveTripState?,
    onDeleteTrip: (String) -> Unit,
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

    if (activeSection == ControlsTab.SETTINGS) {
        IPadSettingsContainer(
            telemetry = telemetry,
            currentLanguage = currentLanguage,
            onLanguageChange = onLanguageChange,
            onWelcomeSoundModeChange = onWelcomeSoundModeChange,
            onEngineOffVoiceReminderChange = onEngineOffVoiceReminderChange,
            onVoiceButtonStyleChange = onVoiceButtonStyleChange,
            onTripRecordingEnabledChange = onTripRecordingEnabledChange,
            onTopBarBrandLogoChange = onTopBarBrandLogoChange,
            onHomeStageBackdropModeChange = onHomeStageBackdropModeChange,
            onToggleLiveMapPoiCategory = onToggleLiveMapPoiCategory,
            onRoadEffectEnabledChange = onRoadEffectEnabledChange,
            launcherSettings = launcherSettings,
            hasOverlayPermission = hasOverlayPermission,
            hasLocationPermission = hasLocationPermission,
            hasMicPermission = hasMicPermission,
            onDockEnabledChange = onDockEnabledChange,
            onDockDisplayModeChange = onDockDisplayModeChange,
            onDockPositionChange = onDockPositionChange,
            onDockSizeChange = onDockSizeChange,
            onAppIconSizeChange = onAppIconSizeChange,
            onOpenBackgroundPicker = onOpenBackgroundPicker,
            onRequestOverlayPermission = onRequestOverlayPermission,
            onRequestLocationPermission = onRequestLocationPermission,
            onRequestMicPermission = onRequestMicPermission,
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
            onBack = { navigateBackOneLevel() },
            modifier = modifier.fillMaxSize()
        )
        return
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

            ControlsTab.SETTINGS -> Unit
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
internal fun checkOnDeviceOfflinePacks(
    context: Context,
    isId: Boolean,
    onResult: (statusText: String, installedReady: Boolean, canDownload: Boolean) -> Unit
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    ) {
        onResult(
            if (isId) "Paket offline tidak tersedia di perangkat ini"
            else "Offline packs unavailable on this device",
            false,
            false
        )
        return
    }
    val recognizer = runCatching {
        SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext)
    }.getOrNull() ?: run {
        onResult(
            if (isId) "Tidak dapat memeriksa paket offline" else "Unable to check offline packs",
            false,
            false
        )
        return
    }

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
                    val pendingEn = pending.any { it.startsWith("en") }
                    val supportsId = supported.any { it.startsWith("id") } || hasId || pendingId
                    val supportsEn = supported.any { it.startsWith("en") } || hasEn || pendingEn

                    val activeInstalled = if (isId) hasId else hasEn
                    val activePending = if (isId) pendingId else pendingEn
                    val activeSupported = if (isId) supportsId else supportsEn
                    val canDownload = !activeInstalled && !activePending && activeSupported

                    val statusText = when {
                        activeInstalled -> {
                            if (isId) {
                                buildString {
                                    append("ID: Terpasang ✓")
                                    if (hasEn) append("  ·  EN: Terpasang ✓")
                                }
                            } else {
                                buildString {
                                    append("EN: Installed ✓")
                                    if (hasId) append("  ·  ID: Installed ✓")
                                }
                            }
                        }
                        activePending -> {
                            if (isId) "ID: Mengunduh..." else "EN: Downloading..."
                        }
                        activeSupported -> {
                            if (isId) "ID: Belum diunduh" else "EN: Not downloaded"
                        }
                        else -> {
                            if (isId) "ID: Tidak didukung offline di ROM ini"
                            else "EN: Unsupported offline on this ROM"
                        }
                    }

                    onResult(statusText, activeInstalled, canDownload)
                    runCatching { recognizer.destroy() }
                }

                override fun onError(error: Int) {
                    onResult(
                        if (isId) "Tidak dapat memeriksa paket offline"
                        else "Unable to check offline packs",
                        false,
                        false
                    )
                    runCatching { recognizer.destroy() }
                }
            }
        )
    }.onFailure {
        onResult(
            if (isId) "Tidak dapat memeriksa paket offline"
            else "Unable to check offline packs",
            false,
            false
        )
        runCatching { recognizer.destroy() }
    }
}

/**
 * Triggers Android 13/14+ official On-Device Speech Model download for Indonesian (`id-ID`)
 * and English (`en-US`) directly without requiring the user to hunt through Settings.
 * Falls back to Android Voice Input settings on Android 12 and below.
 */
internal fun triggerOrOpenOfflineSpeechPacks(
    context: Context,
    isId: Boolean,
    onStatusUpdate: (statusText: String, installedReady: Boolean, canDownload: Boolean) -> Unit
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
                false,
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
                                    true,
                                    false
                                )
                                runCatching { recognizer.destroy() }
                                return
                            }

                            val exactMatch = supported.firstOrNull { it.startsWith(prefix) }
                            if (exactMatch == null) {
                                onStatusUpdate(
                                    if (isId) "ROM HP ini tidak menyediakan paket offline Bahasa Indonesia via API Android. Gunakan mode Otomatis."
                                    else "This device ROM does not offer an offline pack for $targetLocale. Use Auto mode.",
                                    false,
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
                                    false,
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
                                                false,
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
                                                false,
                                                false
                                            )
                                            runCatching { recognizer.destroy() }
                                        }

                                        override fun onError(error: Int) {
                                            onStatusUpdate(
                                                if (isId) "Gagal mengunduh (kode $error). Pastikan internet aktif."
                                                else "Download failed (code $error). Ensure internet is active.",
                                                false,
                                                true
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
                                    false,
                                    false
                                )
                                runCatching { recognizer.destroy() }
                            }
                        }

                        override fun onError(error: Int) {
                            onStatusUpdate(
                                if (isId) "Tidak dapat memeriksa paket offline (kode $error). Gunakan mode Otomatis."
                                else "Unable to check offline packs (code $error). Use Auto mode.",
                                false,
                                false
                            )
                            runCatching { recognizer.destroy() }
                        }
                    }
                )
            }.onFailure {
                runCatching { recognizer.destroy() }
                onStatusUpdate(
                    if (isId) "Paket offline tidak tersedia di perangkat ini"
                    else "Offline packs unavailable on this device",
                    false,
                    false
                )
                openOfflineSpeechPackSettings(context)
            }
            return
        }
    }

    onStatusUpdate(
        if (isId) "Paket offline tidak tersedia di perangkat ini"
        else "Offline packs unavailable on this device",
        false,
        false
    )
    openOfflineSpeechPackSettings(context)
}

/**
 * Fallback for Android < 13: opens Android's Voice Input / Speech settings.
 */
internal fun openOfflineSpeechPackSettings(context: Context) {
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

/** Read-only settings row: label left, live value right. */
@Composable
internal fun DiagnosticsRow(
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
internal fun SettingsHairlineDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(ObsidianColors.ObsidianHairline)
    )
}

@Composable
internal fun ThresholdSliderItem(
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
internal fun WakeVoiceRow(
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
