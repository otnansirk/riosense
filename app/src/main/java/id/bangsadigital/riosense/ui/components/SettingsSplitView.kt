package id.bangsadigital.riosense.ui.components

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.BuildConfig
import id.bangsadigital.riosense.R
import id.bangsadigital.riosense.audio.VoiceLanguageMode
import id.bangsadigital.riosense.audio.VoiceReplyPolicy
import id.bangsadigital.riosense.data.AppUpdateManager
import id.bangsadigital.riosense.data.BackgroundAppTrimmer
import id.bangsadigital.riosense.data.SystemHealth
import id.bangsadigital.riosense.data.SystemHealthSnapshot
import id.bangsadigital.riosense.data.UpdateState
import id.bangsadigital.riosense.launcher.ForegroundAppTracker
import id.bangsadigital.riosense.launcher.IconPackInfo
import id.bangsadigital.riosense.launcher.IconPackManager
import id.bangsadigital.riosense.launcher.IconStyle
import id.bangsadigital.riosense.launcher.IconStyler
import id.bangsadigital.riosense.launcher.InstalledAppsRepository
import id.bangsadigital.riosense.launcher.MediaSessionBridge
import id.bangsadigital.riosense.launcher.RioSenseSystemActionService
import id.bangsadigital.riosense.model.AppIconSize
import id.bangsadigital.riosense.model.DockDisplayMode
import id.bangsadigital.riosense.model.DockPosition
import id.bangsadigital.riosense.model.DockSize
import id.bangsadigital.riosense.model.HomeStageBackdropMode
import id.bangsadigital.riosense.model.LauncherSettings
import id.bangsadigital.riosense.model.MapPoiCategory
import id.bangsadigital.riosense.model.TopBarBrandLogo
import id.bangsadigital.riosense.model.VehicleTelemetry
import id.bangsadigital.riosense.model.VoiceButtonStyle
import id.bangsadigital.riosense.model.WelcomeSoundMode
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import id.bangsadigital.riosense.ui.i18n.appStrings
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import id.bangsadigital.riosense.usb.UsbHardwarePolicy
import id.bangsadigital.riosense.voice.MicCalibration
import id.bangsadigital.riosense.voice.MicCalibrationState
import id.bangsadigital.riosense.voice.MicSampleRecorder
import id.bangsadigital.riosense.voice.MicSampleState
import id.bangsadigital.riosense.voice.WakeWordSensitivity
import id.bangsadigital.riosense.voice.WakeWordSignals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal enum class SettingsCategory {
    GENERAL,
    DISPLAY,
    DOCK_ISLAND,
    VOICE_AUDIO,
    VEHICLE_ALERTS,
    PERMISSIONS,
    HEAD_UNIT,
    SYSTEM_DIAGNOSTICS
}

internal enum class SettingsSubPage {
    ICON_STYLE,
    WAKE_WORD,
    TPMS_ALARMS,
    BATTERY_ALARMS
}

private val SidebarBg = Color(0xFF0A0B0F)
private val DetailBg = Color(0xFF06070A)
private val InsetCardBg = Color(0xFF111319)
private val SidebarSelectedBg = Color(0xFF1D222D)

/**
 * Full-screen iPadOS-style Master-Detail Settings screen.
 * Left sidebar lists top-level categories with Apple-style squircle badges; right detail pane shows
 * borderless inset cards and pushes sub-pages cleanly instead of stacking everything in one long list.
 */
@Composable
internal fun IPadSettingsContainer(
    telemetry: VehicleTelemetry,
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
    hasLocationPermission: Boolean,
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
    onSpeedLockThresholdChange: (Int) -> Unit,
    onTpmsLowPsiChange: (Float) -> Unit,
    onTpmsHighPsiChange: (Float) -> Unit,
    onTpmsHighTempChange: (Int) -> Unit,
    onCoolantOverheatChange: (Int) -> Unit,
    onBatteryLowChange: (Float) -> Unit,
    onBatteryHighChange: (Float) -> Unit,
    onResetToStandard: () -> Unit,
    onReplayAppTour: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val context = LocalContext.current
    val isIdLang = currentLanguage == AppLanguage.ID
    val tourRegistry = LocalAppTourRegistry.current

    var selectedCategory by remember { mutableStateOf(SettingsCategory.GENERAL) }
    var activeSubPage by remember { mutableStateOf<SettingsSubPage?>(null) }
    var pendingGuide by remember { mutableStateOf<SystemPermissionGuide?>(null) }
    var enableDockOnOverlayConfirm by remember { mutableStateOf(false) }
    val updateState by AppUpdateManager.state.collectAsState()
    val hasMediaAccess = rememberHasMediaAccess()
    val hasUsageAccess = rememberStatusOnResume { ForegroundAppTracker.hasUsageAccess(it) }
    val hasAccessibilityAccess = rememberStatusOnResume { RioSenseSystemActionService.isEnabled(it) }
    val isDefaultHome = rememberIsDefaultLauncher()
    val missingPermissionsCount = listOf(
        hasMediaAccess,
        hasLocationPermission,
        hasMicPermission,
        hasOverlayPermission,
        hasUsageAccess,
        hasAccessibilityAccess,
        isDefaultHome
    ).count { !it }

    fun navigateBackFromSubPage() {
        activeSubPage = null
    }

    BackHandler(enabled = activeSubPage != null) {
        navigateBackFromSubPage()
    }

    LaunchedEffect(tourRegistry?.activeStep) {
        if (tourRegistry?.activeStep == AppTourStep.SETTINGS_DOCK) {
            selectedCategory = SettingsCategory.DOCK_ISLAND
            activeSubPage = null
            delay(50L)
            tourRegistry.refreshTarget(AppTourTarget.SETTINGS_DOCK)
        }
    }

    var healthSnapshot by remember { mutableStateOf<SystemHealthSnapshot?>(null) }
    LaunchedEffect(selectedCategory) {
        if (selectedCategory == SettingsCategory.SYSTEM_DIAGNOSTICS) {
            while (true) {
                healthSnapshot = withContext(Dispatchers.IO) { SystemHealth.snapshot(context) }
                delay(5_000L)
            }
        }
    }

    val sliderColors = SliderDefaults.colors(
        thumbColor = ObsidianSelectedColor,
        activeTrackColor = ObsidianSelectedColor,
        inactiveTrackColor = ObsidianTrackColor
    )

    fun categoryTitle(cat: SettingsCategory): String = when (cat) {
        SettingsCategory.GENERAL -> if (isIdLang) "Umum" else "General"
        SettingsCategory.DISPLAY -> if (isIdLang) "Tampilan & Launcher" else "Display & Launcher"
        SettingsCategory.DOCK_ISLAND -> "Dock & Dynamic Island"
        SettingsCategory.VOICE_AUDIO -> if (isIdLang) "Suara & Audio" else "Voice & Audio"
        SettingsCategory.VEHICLE_ALERTS -> if (isIdLang) "Alarm Kendaraan" else "Vehicle Alerts"
        SettingsCategory.PERMISSIONS -> if (isIdLang) "Izin & Akses" else "Permissions"
        SettingsCategory.HEAD_UNIT -> "Head Unit"
        SettingsCategory.SYSTEM_DIAGNOSTICS -> if (isIdLang) "Sistem & Diagnostik" else "System & Diagnostics"
    }

    fun subPageTitle(page: SettingsSubPage): String = when (page) {
        SettingsSubPage.ICON_STYLE -> if (isIdLang) "Ikon Aplikasi" else "App Icons"
        SettingsSubPage.WAKE_WORD -> if (isIdLang) "Panggil Rio dengan Suara" else "Wake by Voice"
        SettingsSubPage.TPMS_ALARMS -> s.tpmsSection
        SettingsSubPage.BATTERY_ALARMS -> s.batterySection
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(DetailBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        // Left Master Sidebar (iPadOS category list with Apple-style squircle icons)
        Column(
            modifier = Modifier
                .weight(0.32f)
                .fillMaxHeight()
                .background(SidebarBg)
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF171A22))
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    BackArrowVector(modifier = Modifier.size(14.dp))
                }
                Text(
                    text = s.settingsTitle,
                    color = ObsidianColors.PureSilver,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SettingsCategory.entries.forEach { cat ->
                    val isSelected = selectedCategory == cat
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) SidebarSelectedBg else Color.Transparent)
                            .clickable {
                                if (cat == SettingsCategory.HEAD_UNIT) {
                                    InstalledAppsRepository.openHeadUnitSettings(context)
                                } else {
                                    selectedCategory = cat
                                    activeSubPage = null
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        AppleStyleSettingIcon(category = cat)
                        Text(
                            text = categoryTitle(cat),
                            color = if (isSelected) ObsidianColors.PureSilver else ObsidianColors.MutedSilver,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (cat == SettingsCategory.VEHICLE_ALERTS && telemetry.isCustomAlertSettings) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianColors.CobaltAccent)
                            )
                        }
                        if (cat == SettingsCategory.PERMISSIONS && missingPermissionsCount > 0) {
                            Text(
                                text = "$missingPermissionsCount",
                                color = ObsidianColors.AmberCaution,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (cat == SettingsCategory.SYSTEM_DIAGNOSTICS && AppUpdateManager.hasUpdate(updateState)) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianColors.EmeraldNominal)
                            )
                        }
                    }
                }
            }
        }

        // Hairline vertical divider between sidebar and detail pane
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(Color(0xFF181C24))
        )

        // Right Detail Pane
        Column(
            modifier = Modifier
                .weight(0.68f)
                .fillMaxHeight()
                .background(DetailBg)
                .padding(horizontal = 22.dp, vertical = 16.dp)
        ) {
            // Detail Top Header (Category Title OR Breadcrumb Back + Sub-page Title)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (activeSubPage != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val backParentLabel = categoryTitle(selectedCategory)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { navigateBackFromSubPage() }
                                .padding(end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ChevronVector(
                                tint = ObsidianColors.ChampagneAccent,
                                pointLeft = true,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = backParentLabel,
                                color = ObsidianColors.ChampagneAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = subPageTitle(activeSubPage!!),
                            color = ObsidianColors.PureSilver,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = categoryTitle(selectedCategory),
                        color = ObsidianColors.PureSilver,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (selectedCategory == SettingsCategory.VEHICLE_ALERTS) {
                        ObsidianTextAction(
                            text = s.resetStandard,
                            enabled = telemetry.isCustomAlertSettings,
                            onClick = { onResetToStandard() }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                key(selectedCategory, activeSubPage) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when {
                            activeSubPage == SettingsSubPage.ICON_STYLE -> IconStyleSubPage(
                                isIdLang = isIdLang,
                                appIconSize = launcherSettings.appIconSize,
                                onAppIconSizeChange = onAppIconSizeChange
                            )
                            activeSubPage == SettingsSubPage.WAKE_WORD -> WakeWordSubPage(
                                isIdLang = isIdLang,
                                hasMicPermission = hasMicPermission,
                                onRequestMicPermission = onRequestMicPermission
                            )
                            activeSubPage == SettingsSubPage.TPMS_ALARMS -> TpmsAlarmsSubPage(
                                telemetry = telemetry,
                                onTpmsLowPsiChange = onTpmsLowPsiChange,
                                onTpmsHighPsiChange = onTpmsHighPsiChange,
                                onTpmsHighTempChange = onTpmsHighTempChange,
                                sliderColors = sliderColors
                            )
                            activeSubPage == SettingsSubPage.BATTERY_ALARMS -> BatteryAlarmsSubPage(
                                telemetry = telemetry,
                                onBatteryLowChange = onBatteryLowChange,
                                onBatteryHighChange = onBatteryHighChange,
                                sliderColors = sliderColors
                            )
                            selectedCategory == SettingsCategory.GENERAL -> GeneralSettingsPane(
                                currentLanguage = currentLanguage,
                                onLanguageChange = onLanguageChange,
                                tripRecordingEnabled = telemetry.tripRecordingEnabled,
                                hasLocationPermission = hasLocationPermission,
                                onTripRecordingEnabledChange = onTripRecordingEnabledChange,
                                onOpenHomeLauncherSettings = onOpenHomeLauncherSettings,
                                onReplayAppTour = onReplayAppTour
                            )
                            selectedCategory == SettingsCategory.DISPLAY -> DisplaySettingsPane(
                                telemetry = telemetry,
                                launcherSettings = launcherSettings,
                                isIdLang = isIdLang,
                                onRoadEffectEnabledChange = onRoadEffectEnabledChange,
                                onHomeStageBackdropModeChange = onHomeStageBackdropModeChange,
                                onToggleLiveMapPoiCategory = onToggleLiveMapPoiCategory,
                                onTopBarBrandLogoChange = onTopBarBrandLogoChange,
                                onOpenIconSubPage = { activeSubPage = SettingsSubPage.ICON_STYLE },
                                onOpenBackgroundPicker = onOpenBackgroundPicker
                            )
                            selectedCategory == SettingsCategory.DOCK_ISLAND -> DockIslandSettingsPane(
                                isIdLang = isIdLang,
                                launcherSettings = launcherSettings,
                                hasOverlayPermission = hasOverlayPermission,
                                hasMediaAccess = hasMediaAccess,
                                hasUsageAccess = hasUsageAccess,
                                onDockEnabledChange = onDockEnabledChange,
                                onRequestEnableDockWithGuide = {
                                    enableDockOnOverlayConfirm = true
                                    pendingGuide = SystemPermissionGuide.OVERLAY
                                },
                                onDockDisplayModeChange = onDockDisplayModeChange,
                                onDockPositionChange = onDockPositionChange,
                                onDockSizeChange = onDockSizeChange,
                                onShowPermissionGuide = {
                                    enableDockOnOverlayConfirm = false
                                    pendingGuide = it
                                }
                            )
                            selectedCategory == SettingsCategory.VOICE_AUDIO -> VoiceAudioSettingsPane(
                                telemetry = telemetry,
                                isIdLang = isIdLang,
                                hasOverlayPermission = hasOverlayPermission,
                                hasMicPermission = hasMicPermission,
                                onShowPermissionGuide = { pendingGuide = it },
                                onRequestMicPermission = onRequestMicPermission,
                                onWelcomeSoundModeChange = onWelcomeSoundModeChange,
                                onEngineOffVoiceReminderChange = onEngineOffVoiceReminderChange,
                                onVoiceButtonStyleChange = onVoiceButtonStyleChange,
                                onOpenWakeWordSubPage = { activeSubPage = SettingsSubPage.WAKE_WORD }
                            )
                            selectedCategory == SettingsCategory.VEHICLE_ALERTS -> VehicleAlertsSettingsPane(
                                telemetry = telemetry,
                                isIdLang = isIdLang,
                                sliderColors = sliderColors,
                                onSpeedLockThresholdChange = onSpeedLockThresholdChange,
                                onCoolantOverheatChange = onCoolantOverheatChange,
                                onOpenTpmsSubPage = { activeSubPage = SettingsSubPage.TPMS_ALARMS },
                                onOpenBatterySubPage = { activeSubPage = SettingsSubPage.BATTERY_ALARMS }
                            )
                            selectedCategory == SettingsCategory.PERMISSIONS -> PermissionsSettingsPane(
                                isIdLang = isIdLang,
                                hasMediaAccess = hasMediaAccess,
                                hasLocationPermission = hasLocationPermission,
                                hasMicPermission = hasMicPermission,
                                hasOverlayPermission = hasOverlayPermission,
                                hasUsageAccess = hasUsageAccess,
                                hasAccessibilityAccess = hasAccessibilityAccess,
                                isDefaultHome = isDefaultHome,
                                onRequestLocationPermission = onRequestLocationPermission,
                                onRequestMicPermission = onRequestMicPermission,
                                onOpenHomeLauncherSettings = onOpenHomeLauncherSettings,
                                onShowPermissionGuide = { pendingGuide = it }
                            )
                            selectedCategory == SettingsCategory.SYSTEM_DIAGNOSTICS -> SystemDiagnosticsPane(
                                healthSnapshot = healthSnapshot,
                                updateState = updateState,
                                isIdLang = isIdLang
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }
        }
    }

    pendingGuide?.let { guide ->
        PermissionGuideDialog(
            guide = guide,
            isIdLang = isIdLang,
            onConfirm = {
                val shouldEnableDock = guide == SystemPermissionGuide.OVERLAY && enableDockOnOverlayConfirm
                enableDockOnOverlayConfirm = false
                pendingGuide = null
                if (shouldEnableDock) {
                    onDockEnabledChange(true)
                }
                when (guide) {
                    SystemPermissionGuide.MEDIA_ACCESS ->
                        MediaSessionBridge.openNotificationListenerSettings(context)
                    SystemPermissionGuide.OVERLAY ->
                        onRequestOverlayPermission()
                    SystemPermissionGuide.USAGE_ACCESS ->
                        ForegroundAppTracker.openUsageAccessSettings(context)
                    SystemPermissionGuide.ACCESSIBILITY ->
                        RioSenseSystemActionService.openAccessibilitySettings(context)
                    SystemPermissionGuide.LOCATION_BLOCKED,
                    SystemPermissionGuide.MIC_BLOCKED -> {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:${context.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }
            },
            onDismiss = {
                enableDockOnOverlayConfirm = false
                pendingGuide = null
            }
        )
    }
}

@Composable
private fun GeneralSettingsPane(
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    tripRecordingEnabled: Boolean,
    hasLocationPermission: Boolean,
    onTripRecordingEnabledChange: (Boolean) -> Unit,
    onOpenHomeLauncherSettings: () -> Unit,
    onReplayAppTour: () -> Unit
) {
    val s = appStrings()
    val isIdLang = currentLanguage == AppLanguage.ID
    val isDefaultHome = rememberIsDefaultLauncher()

    SettingsSectionGroup(title = if (isIdLang) "PREFERENSI" else "PREFERENCES") {
        SettingsInsetCard {
            SettingsRowShell(label = s.languageLabel) {
                ObsidianSegmentedRow {
                    AppLanguage.entries.forEach { lang ->
                        ObsidianSegment(
                            text = lang.displayName,
                            selected = lang == currentLanguage,
                            onClick = { onLanguageChange(lang) }
                        )
                    }
                }
            }
            SettingsHairlineDivider()
            SettingsRowShell(label = s.tripRecordingLabel) {
                ObsidianToggle(
                    checked = tripRecordingEnabled && hasLocationPermission,
                    onCheckedChange = onTripRecordingEnabledChange
                )
            }
        }
    }

    SettingsSectionGroup(title = if (isIdLang) "SISTEM PELUNCUR" else "HOME LAUNCHER") {
        SettingsInsetCard {
            SettingsRowShell(label = s.defaultLauncherLabel) {
                ObsidianTextAction(
                    text = if (isDefaultHome) s.defaultLauncherChange else s.defaultLauncherAction,
                    color = permissionActionColor(isDefaultHome),
                    onClick = onOpenHomeLauncherSettings
                )
            }
            SettingsHairlineDivider()
            SettingsRowShell(
                label = if (isIdLang) "Panduan Pengaturan Awal" else "App Setup Tour"
            ) {
                ObsidianTextAction(
                    text = if (isIdLang) "Ulangi" else "Replay",
                    onClick = onReplayAppTour
                )
            }
        }
    }
}

@Composable
private fun DisplaySettingsPane(
    telemetry: VehicleTelemetry,
    launcherSettings: LauncherSettings,
    isIdLang: Boolean,
    onRoadEffectEnabledChange: (Boolean) -> Unit,
    onHomeStageBackdropModeChange: (HomeStageBackdropMode) -> Unit,
    onToggleLiveMapPoiCategory: (MapPoiCategory) -> Unit,
    onTopBarBrandLogoChange: (TopBarBrandLogo) -> Unit,
    onOpenIconSubPage: () -> Unit,
    onOpenBackgroundPicker: () -> Unit
) {
    val s = appStrings()
    val context = LocalContext.current
    val splashOn by SplashPolicy.enabled.collectAsState()
    val startupOpenHome by id.bangsadigital.riosense.receiver.StartupAutomation.openHome.collectAsState()
    val startupAutoPlay by id.bangsadigital.riosense.receiver.StartupAutomation.autoPlay.collectAsState()
    val iconStyle by IconStyler.style.collectAsState()

    val iconStyleLabel = when (iconStyle) {
        IconStyle.ORIGINAL -> if (isIdLang) "Asli" else "Original"
        IconStyle.OBSIDIAN -> "Obsidian"
        IconStyle.MONO -> "Mono"
        IconStyle.ICON_PACK -> "Icon Pack"
    }
    val iconSizeLabel = when (launcherSettings.appIconSize) {
        AppIconSize.SMALL -> s.iconSizeSmall
        AppIconSize.MEDIUM -> s.iconSizeMedium
        AppIconSize.LARGE -> s.iconSizeLarge
    }

    SettingsSectionGroup(title = "DASHBOARD") {
        SettingsInsetCard {
            SettingsRowShell(label = s.homeStageBackdropLabel) {
                ObsidianSegmentedRow {
                    listOf(
                        HomeStageBackdropMode.DEFAULT_STUDIO to s.homeStageBackdropDefault,
                        HomeStageBackdropMode.LIVE_MAP to s.homeStageBackdropMap
                    ).forEach { (mode, label) ->
                        val selected = telemetry.homeStageBackdropMode == mode
                        ObsidianSegmentBox(
                            selected = selected,
                            onClick = { onHomeStageBackdropModeChange(mode) }
                        ) {
                            Text(
                                text = label,
                                color = obsidianSegmentTextColor(selected),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
            if (telemetry.homeStageBackdropMode == HomeStageBackdropMode.LIVE_MAP) {
                SettingsHairlineDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = s.liveMapPoiLabel,
                        color = ObsidianColors.PureSilver,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    ObsidianSegmentedRow(
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        MapPoiCategory.entries.forEach { category ->
                            val enabled = category in telemetry.liveMapPoiCategories
                            val catLabel = when (category) {
                                MapPoiCategory.FUEL -> s.poiFuel
                                MapPoiCategory.MINIMARKET -> s.poiMinimarket
                                MapPoiCategory.MOSQUE -> s.poiMosque
                                MapPoiCategory.REST_AREA -> s.poiRestArea
                                MapPoiCategory.WORKSHOP -> s.poiWorkshop
                            }
                            ObsidianSegment(
                                text = catLabel,
                                selected = enabled,
                                onClick = { onToggleLiveMapPoiCategory(category) }
                            )
                        }
                    }
                }
            }
            SettingsHairlineDivider()
            SettingsRowShell(label = s.roadEffectLabel) {
                ObsidianToggle(
                    checked = telemetry.roadEffectEnabled,
                    onCheckedChange = onRoadEffectEnabledChange
                )
            }
            SettingsHairlineDivider()
            SettingsRowShell(label = s.brandLogoLabel) {
                ObsidianSegmentedRow {
                    TopBarBrandLogo.entries.forEach { logo ->
                        val selected = telemetry.topBarBrandLogo == logo
                        ObsidianSegmentBox(
                            selected = selected,
                            onClick = { onTopBarBrandLogoChange(logo) }
                        ) {
                            when (logo) {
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
            SettingsRowShell(label = if (isIdLang) "Logo splash saat menyala" else "Startup splash logo") {
                ObsidianToggle(
                    checked = splashOn,
                    onCheckedChange = { SplashPolicy.setEnabled(context, it) }
                )
            }
            SettingsHairlineDivider()
            SettingsRowShell(label = if (isIdLang) "Buka RioSense saat HU menyala" else "Open RioSense on startup") {
                ObsidianToggle(
                    checked = startupOpenHome,
                    onCheckedChange = { id.bangsadigital.riosense.receiver.StartupAutomation.setOpenHome(context, it) }
                )
            }
            SettingsHairlineDivider()
            SettingsRowShell(label = if (isIdLang) "Putar musik otomatis" else "Auto-play music on startup") {
                ObsidianToggle(
                    checked = startupAutoPlay,
                    onCheckedChange = { id.bangsadigital.riosense.receiver.StartupAutomation.setAutoPlay(context, it) }
                )
            }
        }
    }

    SettingsSectionGroup(title = if (isIdLang) "PERSONALISASI" else "PERSONALIZATION") {
        SettingsInsetCard {
            SettingsNavRow(
                label = if (isIdLang) "Ikon Aplikasi" else "App Icons",
                valueText = "$iconStyleLabel · $iconSizeLabel",
                onClick = onOpenIconSubPage
            )
            SettingsHairlineDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenBackgroundPicker() }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.backgroundTitle,
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.5.sp,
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
                        fontSize = 10.5.sp
                    )
                    AppDrawerBackgroundCanvas(
                        preset = launcherSettings.appDrawerBackground,
                        isPreview = true,
                        modifier = Modifier
                            .size(width = 50.dp, height = 22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(0.8.dp, ObsidianColors.ObsidianSubBorder, RoundedCornerShape(6.dp))
                    )
                    ChevronVector(
                        tint = ObsidianColors.DimSilver,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun IconStyleSubPage(
    isIdLang: Boolean,
    appIconSize: AppIconSize,
    onAppIconSizeChange: (AppIconSize) -> Unit
) {
    val s = appStrings()
    val context = LocalContext.current
    val iconStyle by IconStyler.style.collectAsState()
    val selectedPack by IconStyler.iconPack.collectAsState()
    val installedPacks by produceState(initialValue = emptyList<IconPackInfo>()) {
        value = withContext(Dispatchers.IO) { IconPackManager.installedPacks(context) }
    }
    val previewPx = with(LocalDensity.current) { 22.dp.roundToPx() }
    val previews by produceState<Map<IconStyle, List<ImageBitmap>>>(initialValue = emptyMap(), selectedPack) {
        value = withContext(Dispatchers.IO) {
            IconStyler.previewSet(context, previewPx).mapValues { (_, icons) -> icons.map { it.asImageBitmap() } }
        }
    }

    SettingsSectionGroup(title = if (isIdLang) "UKURAN & GAYA" else "SIZE & STYLE") {
        SettingsInsetCard {
            SettingsRowShell(label = s.appIconSizeLabel) {
                ObsidianSegmentedRow {
                    listOf(
                        AppIconSize.SMALL to s.iconSizeSmall,
                        AppIconSize.MEDIUM to s.iconSizeMedium,
                        AppIconSize.LARGE to s.iconSizeLarge
                    ).forEach { (size, label) ->
                        ObsidianSegment(
                            text = label,
                            selected = appIconSize == size,
                            onClick = { onAppIconSizeChange(size) }
                        )
                    }
                }
            }
            SettingsHairlineDivider()
            SettingsRowShell(label = if (isIdLang) "Gaya ikon" else "Icon style") {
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
                                    val targetPack = current ?: installedPacks.firstOrNull()?.packageName
                                    if (targetPack != null) IconStyler.setIconPack(context, targetPack)
                                }
                            }
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                val icons = previews[style].orEmpty()
                                if (icons.isEmpty()) {
                                    Spacer(modifier = Modifier.size(width = 48.dp, height = 22.dp))
                                } else {
                                    icons.forEach { icon ->
                                        Image(
                                            bitmap = icon,
                                            contentDescription = style.name,
                                            modifier = Modifier.size(22.dp)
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

    if (installedPacks.isNotEmpty() && iconStyle == IconStyle.ICON_PACK) {
        SettingsSectionGroup(title = if (isIdLang) "PILIH ICON PACK" else "CHOOSE ICON PACK") {
            SettingsInsetCard {
                installedPacks.forEachIndexed { idx, pack ->
                    if (idx > 0) SettingsHairlineDivider()
                    val isPicked = pack.packageName == selectedPack
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { IconStyler.setIconPack(context, pack.packageName) }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pack.label,
                            color = if (isPicked) ObsidianColors.EmeraldNominal else ObsidianColors.PureSilver,
                            fontSize = 11.5.sp,
                            fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Medium
                        )
                        if (isPicked) {
                            Text(
                                text = "✓",
                                color = ObsidianColors.EmeraldNominal,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockIslandSettingsPane(
    isIdLang: Boolean,
    launcherSettings: LauncherSettings,
    hasOverlayPermission: Boolean,
    hasMediaAccess: Boolean,
    hasUsageAccess: Boolean,
    onDockEnabledChange: (Boolean) -> Unit,
    onRequestEnableDockWithGuide: () -> Unit,
    onDockDisplayModeChange: (DockDisplayMode) -> Unit,
    onDockPositionChange: (DockPosition) -> Unit,
    onDockSizeChange: (DockSize) -> Unit,
    onShowPermissionGuide: (SystemPermissionGuide) -> Unit
) {
    val s = appStrings()

    SettingsSectionGroup(title = "GLOBAL DOCK") {
        SettingsInsetCard(
            modifier = Modifier.tourTarget(AppTourTarget.SETTINGS_DOCK)
        ) {
            SettingsRowShell(label = s.globalDockLabel) {
                ObsidianToggle(
                    checked = launcherSettings.dockEnabled && hasOverlayPermission,
                    onCheckedChange = { enabled ->
                        if (enabled && !hasOverlayPermission) {
                            onRequestEnableDockWithGuide()
                        } else {
                            onDockEnabledChange(enabled)
                        }
                    }
                )
            }

            if (launcherSettings.dockEnabled && hasOverlayPermission) {
                SettingsHairlineDivider()
                SettingsRowShell(label = s.dockModeLabel) {
                    ObsidianSegmentedRow {
                        listOf(
                            DockDisplayMode.ALWAYS_VISIBLE to s.dockModeAlways,
                            DockDisplayMode.AUTO_HIDE_SWIPE to s.dockModeAutoHide
                        ).forEach { (mode, label) ->
                            ObsidianSegment(
                                text = label,
                                selected = launcherSettings.dockDisplayMode == mode,
                                onClick = { onDockDisplayModeChange(mode) }
                            )
                        }
                    }
                }
                SettingsHairlineDivider()
                if (launcherSettings.dockDisplayMode == DockDisplayMode.ALWAYS_VISIBLE) {
                    SettingsRowShell(label = s.dockPositionLabel) {
                        ObsidianSegmentedRow {
                            listOf(
                                DockPosition.BOTTOM to s.dockPosBottom,
                                DockPosition.TOP to s.dockPosTop,
                                DockPosition.LEFT to s.dockPosLeft,
                                DockPosition.RIGHT to s.dockPosRight
                            ).forEach { (pos, label) ->
                                ObsidianSegment(
                                    text = label,
                                    selected = launcherSettings.dockPosition == pos,
                                    onClick = { onDockPositionChange(pos) }
                                )
                            }
                        }
                    }
                    Text(
                        text = s.dockAlwaysAutoCollapseHint,
                        color = ObsidianColors.MutedSilver,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                } else {
                    Text(
                        text = s.dockSwipeAnyEdgeHint,
                        color = ObsidianColors.MutedSilver,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                }
                SettingsHairlineDivider()
                SettingsRowShell(label = s.dockSizeLabel) {
                    ObsidianSegmentedRow {
                        listOf(
                            DockSize.SMALL to s.iconSizeSmall,
                            DockSize.MEDIUM to s.iconSizeMedium,
                            DockSize.LARGE to s.iconSizeLarge
                        ).forEach { (size, label) ->
                            ObsidianSegment(
                                text = label,
                                selected = launcherSettings.dockSize == size,
                                onClick = { onDockSizeChange(size) }
                            )
                        }
                    }
                }
            }
        }
    }

    SettingsSectionGroup(title = "DYNAMIC ISLAND") {
        SettingsInsetCard {
            SettingsRowShell(label = if (isIdLang) "Akses Media & Musik" else "Media & Music Access") {
                ObsidianTextAction(
                    text = if (hasMediaAccess) s.defaultLauncherChange else s.overlayPermissionAction,
                    color = permissionActionColor(hasMediaAccess),
                    onClick = { onShowPermissionGuide(SystemPermissionGuide.MEDIA_ACCESS) }
                )
            }
            SettingsHairlineDivider()
            SettingsRowShell(label = "Smart Island") {
                ObsidianTextAction(
                    text = if (hasUsageAccess) s.defaultLauncherChange else s.overlayPermissionAction,
                    color = permissionActionColor(hasUsageAccess),
                    onClick = { onShowPermissionGuide(SystemPermissionGuide.USAGE_ACCESS) }
                )
            }
        }
    }
}

@Composable
private fun VoiceAudioSettingsPane(
    telemetry: VehicleTelemetry,
    isIdLang: Boolean,
    hasOverlayPermission: Boolean,
    hasMicPermission: Boolean,
    onShowPermissionGuide: (SystemPermissionGuide) -> Unit,
    onRequestMicPermission: () -> Unit,
    onWelcomeSoundModeChange: (WelcomeSoundMode) -> Unit,
    onEngineOffVoiceReminderChange: (Boolean) -> Unit,
    onVoiceButtonStyleChange: (VoiceButtonStyle) -> Unit,
    onOpenWakeWordSubPage: () -> Unit
) {
    val s = appStrings()
    val context = LocalContext.current
    val voiceReplyOn by VoiceReplyPolicy.enabled.collectAsState()
    val voiceLangMode by VoiceReplyPolicy.languageMode.collectAsState()
    val wakeWordOn by WakeWordSignals.enabled.collectAsState()
    val wakeSensitivity by WakeWordSignals.sensitivity.collectAsState()

    val wakeSummary = if (wakeWordOn) {
        val sensLabel = when (wakeSensitivity) {
            WakeWordSensitivity.STRICT -> if (isIdLang) "Ketat" else "Strict"
            WakeWordSensitivity.BALANCED -> "Normal"
            WakeWordSensitivity.SENSITIVE -> if (isIdLang) "Peka" else "Sensitive"
        }
        val phrase = WakeWordSignals.PHRASE_LABEL
        if (isIdLang) "Aktif · $phrase · $sensLabel" else "On · $phrase · $sensLabel"
    } else {
        if (isIdLang) "Nonaktif" else "Off"
    }

    SettingsSectionGroup(title = if (isIdLang) "AUDIO & RESPON" else "AUDIO & REPLIES") {
        SettingsInsetCard {
            SettingsRowShell(label = s.welcomeSoundLabel) {
                ObsidianSegmentedRow {
                    listOf(
                        WelcomeSoundMode.OFF to s.offLabel,
                        WelcomeSoundMode.CHIME to s.chimeModeLabel,
                        WelcomeSoundMode.VOICE to s.voiceModeLabel
                    ).forEach { (mode, label) ->
                        ObsidianSegment(
                            text = label,
                            selected = telemetry.welcomeSoundMode == mode,
                            onClick = { onWelcomeSoundModeChange(mode) }
                        )
                    }
                }
            }
            SettingsHairlineDivider()
            SettingsRowShell(label = s.voiceReminderLabel) {
                ObsidianToggle(
                    checked = telemetry.engineOffVoiceReminderEnabled,
                    onCheckedChange = onEngineOffVoiceReminderChange
                )
            }
            SettingsHairlineDivider()
            SettingsRowShell(label = if (isIdLang) "Jawab dengan suara" else "Answer with voice") {
                ObsidianToggle(
                    checked = voiceReplyOn,
                    onCheckedChange = { VoiceReplyPolicy.setEnabled(context, it) }
                )
            }
            SettingsHairlineDivider()
            SettingsRowShell(label = if (isIdLang) "Bahasa suara" else "Voice language") {
                ObsidianSegmentedRow {
                    listOf(
                        VoiceLanguageMode.AUTO to (if (isIdLang) "Otomatis" else "Auto"),
                        VoiceLanguageMode.ID to "Indonesia",
                        VoiceLanguageMode.EN to "English"
                    ).forEach { (mode, label) ->
                        ObsidianSegment(
                            text = label,
                            selected = voiceLangMode == mode,
                            onClick = { VoiceReplyPolicy.setLanguageMode(context, mode) }
                        )
                    }
                }
            }
        }
    }

    SettingsSectionGroup(title = if (isIdLang) "PERINTAH SUARA" else "VOICE ASSISTANT") {
        SettingsInsetCard {
            SettingsNavRow(
                label = if (isIdLang) "Panggil Rio dengan suara" else "Wake Rio by voice",
                valueText = wakeSummary,
                onClick = onOpenWakeWordSubPage
            )
            SettingsHairlineDivider()
            SettingsRowShell(label = s.voiceButtonStyleLabel) {
                ObsidianSegmentedRow {
                    listOf(
                        VoiceButtonStyle.TOP_BAR to s.voiceButtonTopBar,
                        VoiceButtonStyle.FLOATING to s.voiceButtonFloating
                    ).forEach { (style, label) ->
                        ObsidianSegment(
                            text = label,
                            selected = telemetry.voiceButtonStyle == style,
                            onClick = { onVoiceButtonStyleChange(style) }
                        )
                    }
                }
            }
            if (telemetry.voiceButtonStyle == VoiceButtonStyle.FLOATING && !hasOverlayPermission) {
                SettingsHairlineDivider()
                SettingsRowShell(
                    label = if (isIdLang) {
                        "Izinkan Overlay agar tombol melayang tampil di aplikasi lain"
                    } else {
                        "Allow Overlay so the floating mic appears inside other apps"
                    }
                ) {
                    ObsidianTextAction(
                        text = if (isIdLang) "Izinkan" else "Allow",
                        onClick = { onShowPermissionGuide(SystemPermissionGuide.OVERLAY) },
                        color = permissionActionColor(false)
                    )
                }
            }
            if (!hasMicPermission) {
                SettingsHairlineDivider()
                SettingsRowShell(
                    label = if (isIdLang) "Izin Mikrofon belum aktif" else "Microphone permission off"
                ) {
                    ObsidianTextAction(
                        text = if (isIdLang) "Izinkan" else "Allow",
                        onClick = onRequestMicPermission,
                        color = permissionActionColor(false)
                    )
                }
            }
        }
    }
}

@Composable
private fun WakeWordSubPage(
    isIdLang: Boolean,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit
) {
    val context = LocalContext.current
    val wakeWordOn by WakeWordSignals.enabled.collectAsState()
    val wakeSensitivity by WakeWordSignals.sensitivity.collectAsState()
    val liveStatus by WakeWordSignals.liveStatus.collectAsState()
    val phrase = WakeWordSignals.PHRASE_LABEL

    SettingsInsetCard {
        SettingsRowShell(label = if (isIdLang) "Aktifkan panggil suara" else "Enable wake word") {
            ObsidianToggle(
                checked = wakeWordOn,
                onCheckedChange = { WakeWordSignals.setEnabled(context, it) }
            )
        }
        if (!hasMicPermission) {
            SettingsHairlineDivider()
            SettingsRowShell(
                label = if (isIdLang) "Izin Mikrofon" else "Microphone Permission"
            ) {
                ObsidianTextAction(
                    text = if (isIdLang) "Izinkan" else "Allow",
                    onClick = onRequestMicPermission,
                    color = permissionActionColor(false)
                )
            }
        }
    }

    if (WakeWordSignals.isLowRamHeadUnit(context)) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isIdLang) {
                "Perangkat RAM ≤ 2 GB — disarankan tetap nonaktif jika terasa berat."
            } else {
                "Low-RAM head unit (≤ 2 GB) — keep off if the interface feels sluggish."
            },
            color = ObsidianColors.MutedSilver,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }

    if (wakeWordOn && liveStatus.isNotEmpty()) {
        val statusText: String
        val statusColor: Color
        when {
            liveStatus == "listening" -> {
                statusText = if (isIdLang) "Aktif mendengarkan \"$phrase\"" else "Listening for \"$phrase\""
                statusColor = ObsidianColors.EmeraldNominal
            }
            liveStatus == "loading" -> {
                statusText = if (isIdLang) "Memuat model panggil suara..." else "Loading wake-word model..."
                statusColor = ObsidianColors.MutedSilver
            }
            liveStatus == "modelError" -> {
                statusText = if (isIdLang) "Gagal memuat model panggil suara" else "Failed to load wake-word model"
                statusColor = ObsidianColors.CrimsonAlert
            }
            liveStatus == "micError" -> {
                statusText = if (isIdLang) "Mikrofon tidak dapat dibuka" else "Microphone unavailable"
                statusColor = ObsidianColors.CrimsonAlert
            }
            liveStatus.startsWith("paused:") -> {
                val reason = liveStatus.removePrefix("paused:")
                statusText = if (isIdLang) "Dijeda sementara ($reason)" else "Paused ($reason)"
                statusColor = ObsidianColors.AmberCaution
            }
            else -> {
                statusText = ""
                statusColor = ObsidianColors.MutedSilver
            }
        }
        if (statusText.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = statusText,
                color = statusColor,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }

    if (wakeWordOn) {
        SettingsSectionGroup(title = if (isIdLang) "PENGATURAN DETEKSI" else "DETECTION SETTINGS") {
            SettingsInsetCard {
                SettingsRowShell(label = if (isIdLang) "Sensitivitas" else "Sensitivity") {
                    ObsidianSegmentedRow {
                        listOf(
                            WakeWordSensitivity.STRICT to (if (isIdLang) "Ketat" else "Strict"),
                            WakeWordSensitivity.BALANCED to "Normal",
                            WakeWordSensitivity.SENSITIVE to (if (isIdLang) "Peka" else "Sensitive")
                        ).forEach { (option, label) ->
                            ObsidianSegment(
                                text = label,
                                selected = wakeSensitivity == option,
                                onClick = { WakeWordSignals.setSensitivity(context, option) }
                            )
                        }
                    }
                }
            }
            Text(
                text = if (isIdLang) {
                    "Panggil dengan \"$phrase\"."
                } else {
                    "Say \"$phrase\"."
                },
                color = ObsidianColors.MutedSilver,
                fontSize = 10.5.sp,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp)
            )
        }
        MicCalibrationSection(isIdLang = isIdLang, phrase = phrase)
    }
}

/** Measures every mic source on this head unit and keeps the one that recognizes the wake phrase best. */
@Composable
private fun MicCalibrationSection(isIdLang: Boolean, phrase: String) {
    val context = LocalContext.current
    val calState by MicCalibration.state.collectAsState()
    val preferred by MicCalibration.preferredSource.collectAsState()
    val lastHits by MicCalibration.lastHits.collectAsState()
    val stale by MicCalibration.stale.collectAsState()
    val running = calState is MicCalibrationState.Measuring || calState is MicCalibrationState.SayPhrase

    val currentText = if (preferred >= 0) {
        val hits = if (lastHits.isNotEmpty()) " · $lastHits" else ""
        "${MicCalibration.sourceLabel(preferred)}$hits"
    } else {
        if (isIdLang) "Otomatis" else "Automatic"
    }

    SettingsSectionGroup(title = if (isIdLang) "MIKROFON" else "MICROPHONE") {
        SettingsInsetCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isIdLang) "Kalibrasi mic" else "Mic calibration",
                        color = ObsidianColors.PureSilver,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = currentText,
                        color = if (stale) ObsidianColors.AmberCaution else ObsidianColors.MutedSilver,
                        fontSize = 10.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (running) {
                    ObsidianTextAction(
                        text = if (isIdLang) "Batal" else "Cancel",
                        color = ObsidianColors.CrimsonAlert,
                        onClick = { MicCalibration.cancel() }
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (preferred >= 0) {
                            ObsidianTextAction(
                                text = if (isIdLang) "Otomatis" else "Auto",
                                color = ObsidianColors.MutedSilver,
                                onClick = {
                                    MicCalibration.resetToAuto(context)
                                    MicCalibration.dismiss()
                                }
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                        ObsidianTextAction(
                            text = if (preferred >= 0) {
                                if (isIdLang) "Ulang" else "Redo"
                            } else {
                                if (isIdLang) "Mulai" else "Start"
                            },
                            onClick = { MicCalibration.request() }
                        )
                    }
                }
            }
        }

        val (guide, guideColor) = when (val st = calState) {
            MicCalibrationState.Idle -> (
                if (stale) {
                    if (isIdLang) "Mic yang dipilih tidak lagi bersuara. Kalibrasi ulang disarankan." else "The chosen mic went silent. Please recalibrate."
                } else if (isIdLang) {
                    "Sekitar 30 detik: suara uji diputar lewat speaker, lalu ucapkan \"$phrase\" saat diminta. Mesin boleh menyala."
                } else {
                    "About 30 s: a test sound plays through the speakers, then say \"$phrase\" when asked. Engine may be running."
                }
                ) to if (stale) ObsidianColors.AmberCaution else ObsidianColors.MutedSilver
            is MicCalibrationState.Measuring -> (
                if (st.music) {
                    if (isIdLang) "Mic ${st.sourceIndex}/${st.sourceCount}: memutar suara uji… jangan bicara" else "Mic ${st.sourceIndex}/${st.sourceCount}: playing test sound… stay quiet"
                } else {
                    if (isIdLang) "Mic ${st.sourceIndex}/${st.sourceCount}: mengukur suasana kabin… jangan bicara" else "Mic ${st.sourceIndex}/${st.sourceCount}: measuring cabin noise… stay quiet"
                }
                ) to ObsidianColors.AmberCaution
            is MicCalibrationState.SayPhrase -> (
                if (isIdLang) {
                    "Mic ${st.sourceIndex}/${st.sourceCount}: ucapkan \"$phrase\" sekarang (${st.attempt}/${st.attempts})"
                } else {
                    "Mic ${st.sourceIndex}/${st.sourceCount}: say \"$phrase\" now (${st.attempt}/${st.attempts})"
                }
                ) to ObsidianColors.EmeraldNominal
            is MicCalibrationState.Done -> (
                if (isIdLang) {
                    "Selesai. Memakai ${MicCalibration.sourceLabel(st.source)} (${st.hits}/${st.attempts} dikenali)."
                } else {
                    "Done. Using ${MicCalibration.sourceLabel(st.source)} (${st.hits}/${st.attempts} recognized)."
                }
                ) to ObsidianColors.EmeraldNominal
            is MicCalibrationState.Failed -> (
                when (st.reason) {
                    MicCalibrationState.Reason.NOT_RECOGNIZED -> if (isIdLang) {
                        "\"$phrase\" tidak dikenali di mic mana pun. Coba bicara lebih dekat ke mic HU, lalu ulangi."
                    } else {
                        "\"$phrase\" wasn't recognized on any mic. Speak closer to the head unit mic and retry."
                    }
                    MicCalibrationState.Reason.MIC_UNAVAILABLE -> if (isIdLang) "Mikrofon tidak dapat dibuka." else "Microphone unavailable."
                    MicCalibrationState.Reason.CANCELLED -> if (isIdLang) "Kalibrasi dibatalkan." else "Calibration cancelled."
                }
                ) to ObsidianColors.CrimsonAlert
        }
        Text(
            text = guide,
            color = guideColor,
            fontSize = 10.5.sp,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp)
        )
    }
}

@Composable
private fun VehicleAlertsSettingsPane(
    telemetry: VehicleTelemetry,
    isIdLang: Boolean,
    sliderColors: androidx.compose.material3.SliderColors,
    onSpeedLockThresholdChange: (Int) -> Unit,
    onCoolantOverheatChange: (Int) -> Unit,
    onOpenTpmsSubPage: () -> Unit,
    onOpenBatterySubPage: () -> Unit
) {
    val s = appStrings()

    SettingsSectionGroup(title = if (isIdLang) "PINTU & SUHU MESIN" else "DOORS & ENGINE") {
        SettingsInsetCard {
            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                ThresholdSliderItem(
                    label = s.doorLockLabel,
                    valueText = "${telemetry.speedLockAlarmThresholdKmh} km/h",
                    standardText = "${s.stdPrefix}: ${VehicleTelemetry.DEFAULT_SPEED_LOCK_THRESHOLD_KMH} km/h",
                    value = telemetry.speedLockAlarmThresholdKmh.toFloat(),
                    valueRange = 10f..60f,
                    onValueChange = { onSpeedLockThresholdChange(it.toInt()) },
                    sliderColors = sliderColors
                )
            }
            SettingsHairlineDivider()
            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                ThresholdSliderItem(
                    label = s.coolantLabel,
                    valueText = "${telemetry.coolantOverheatThresholdC} °C",
                    standardText = "${s.stdPrefix}: ${VehicleTelemetry.DEFAULT_COOLANT_OVERHEAT_C} °C",
                    value = telemetry.coolantOverheatThresholdC.toFloat(),
                    valueRange = 92f..118f,
                    onValueChange = { onCoolantOverheatChange(it.toInt()) },
                    sliderColors = sliderColors
                )
            }
        }
    }

    val context = LocalContext.current
    val usbObdEnabled by UsbHardwarePolicy.obdEnabled.collectAsState()
    val usbTpmsEnabled by UsbHardwarePolicy.tpmsEnabled.collectAsState()
    val tpmsSummary = "${String.format("%.1f", telemetry.tpmsLowThresholdPsi)}–${String.format("%.1f", telemetry.tpmsHighThresholdPsi)} PSI · ${telemetry.tpmsHighTempC}°C"
    val batterySummary = "${String.format("%.1f", telemetry.batteryLowThresholdV)}–${String.format("%.1f", telemetry.batteryHighThresholdV)} V"

    SettingsSectionGroup(title = if (isIdLang) "SENSOR & KELISTRIKAN" else "SENSORS & ELECTRICAL") {
        SettingsInsetCard {
            SettingsNavRow(
                label = s.tpmsSection,
                valueText = tpmsSummary,
                onClick = onOpenTpmsSubPage
            )
            SettingsHairlineDivider()
            SettingsNavRow(
                label = s.batterySection,
                valueText = batterySummary,
                onClick = onOpenBatterySubPage
            )
            SettingsHairlineDivider()
            SettingsRowShell(label = "OBD-II USB") {
                ObsidianToggle(
                    checked = usbObdEnabled,
                    onCheckedChange = { UsbHardwarePolicy.setObdEnabled(context, it) }
                )
            }
            SettingsHairlineDivider()
            SettingsRowShell(label = "TPMS USB") {
                ObsidianToggle(
                    checked = usbTpmsEnabled,
                    onCheckedChange = { UsbHardwarePolicy.setTpmsEnabled(context, it) }
                )
            }
        }
    }
}

@Composable
private fun TpmsAlarmsSubPage(
    telemetry: VehicleTelemetry,
    onTpmsLowPsiChange: (Float) -> Unit,
    onTpmsHighPsiChange: (Float) -> Unit,
    onTpmsHighTempChange: (Int) -> Unit,
    sliderColors: androidx.compose.material3.SliderColors
) {
    val s = appStrings()
    SettingsInsetCard {
        Box(modifier = Modifier.padding(vertical = 8.dp)) {
            ThresholdSliderItem(
                label = s.tpmsLowLabel,
                valueText = "${String.format("%.1f", telemetry.tpmsLowThresholdPsi)} PSI",
                standardText = "${s.stdPrefix}: ${String.format("%.1f", VehicleTelemetry.DEFAULT_TPMS_LOW_PSI)} PSI",
                value = telemetry.tpmsLowThresholdPsi,
                valueRange = 18f..32f,
                onValueChange = onTpmsLowPsiChange,
                sliderColors = sliderColors
            )
        }
        SettingsHairlineDivider()
        Box(modifier = Modifier.padding(vertical = 8.dp)) {
            ThresholdSliderItem(
                label = s.tpmsHighLabel,
                valueText = "${String.format("%.1f", telemetry.tpmsHighThresholdPsi)} PSI",
                standardText = "${s.stdPrefix}: ${String.format("%.1f", VehicleTelemetry.DEFAULT_TPMS_HIGH_PSI)} PSI",
                value = telemetry.tpmsHighThresholdPsi,
                valueRange = 34f..45f,
                onValueChange = onTpmsHighPsiChange,
                sliderColors = sliderColors
            )
        }
        SettingsHairlineDivider()
        Box(modifier = Modifier.padding(vertical = 8.dp)) {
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
    }
}

@Composable
private fun BatteryAlarmsSubPage(
    telemetry: VehicleTelemetry,
    onBatteryLowChange: (Float) -> Unit,
    onBatteryHighChange: (Float) -> Unit,
    sliderColors: androidx.compose.material3.SliderColors
) {
    val s = appStrings()
    SettingsInsetCard {
        Box(modifier = Modifier.padding(vertical = 8.dp)) {
            ThresholdSliderItem(
                label = s.batteryLowLabel,
                valueText = "${String.format("%.1f", telemetry.batteryLowThresholdV)} V",
                standardText = "${s.stdPrefix}: ${String.format("%.1f", VehicleTelemetry.DEFAULT_BATTERY_LOW_V)} V",
                value = telemetry.batteryLowThresholdV,
                valueRange = 10.5f..12.6f,
                onValueChange = onBatteryLowChange,
                sliderColors = sliderColors
            )
        }
        SettingsHairlineDivider()
        Box(modifier = Modifier.padding(vertical = 8.dp)) {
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
}

@Composable
private fun SystemDiagnosticsPane(
    healthSnapshot: SystemHealthSnapshot?,
    updateState: UpdateState,
    isIdLang: Boolean
) {
    val context = LocalContext.current
    val h = healthSnapshot
    val ramOptimizeOn by BackgroundAppTrimmer.enabled.collectAsState()
    val lastTrim by BackgroundAppTrimmer.lastRun.collectAsState()

    SettingsSectionGroup(title = if (isIdLang) "TENTANG & PEMBARUAN" else "ABOUT & UPDATES") {
        SettingsInsetCard {
            DiagnosticsRow(
                label = if (isIdLang) "Versi RioSense" else "RioSense version",
                value = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
            )
            SettingsHairlineDivider()
            when (updateState) {
                is UpdateState.Idle,
                is UpdateState.UpToDate -> {
                    val subtitle = if (updateState is UpdateState.UpToDate) {
                        if (isIdLang) "Versi terbaru sudah terpasang" else "You're up to date"
                    } else {
                        if (isIdLang) "Cek pembaruan dari GitHub Releases" else "Check GitHub Releases for updates"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isIdLang) "Pembaruan aplikasi" else "App updates",
                                color = ObsidianColors.PureSilver,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = subtitle,
                                color = ObsidianColors.DimSilver,
                                fontSize = 10.sp
                            )
                        }
                        ObsidianTextAction(
                            text = if (isIdLang) "Periksa" else "Check",
                            onClick = { AppUpdateManager.checkForUpdates(context, force = true) }
                        )
                    }
                }
                is UpdateState.Checking -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isIdLang) "Memeriksa GitHub Releases..." else "Checking GitHub Releases...",
                            color = ObsidianColors.MutedSilver,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                is UpdateState.UpdateAvailable -> {
                    val rel = updateState.release
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (isIdLang) "Pembaruan tersedia · ${rel.tag}" else "Update available · ${rel.tag}",
                                    color = ObsidianColors.EmeraldNominal,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (rel.releaseNotes.isNotBlank()) {
                                    Text(
                                        text = rel.releaseNotes,
                                        color = ObsidianColors.MutedSilver,
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.sp,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            ObsidianTextAction(
                                text = if (isIdLang) "Unduh & Install" else "Download & Install",
                                color = ObsidianColors.CobaltAccent,
                                onClick = { AppUpdateManager.downloadAndInstall(context, rel) }
                            )
                        }
                    }
                }
                is UpdateState.Downloading -> {
                    val dlMb = String.format(Locale.US, "%.1f", updateState.downloadedBytes / (1024f * 1024f))
                    val progressText = if (updateState.totalBytes > 0L) {
                        val totMb = String.format(Locale.US, "%.1f", updateState.totalBytes / (1024f * 1024f))
                        val pct = ((updateState.downloadedBytes * 100L) / updateState.totalBytes).coerceIn(0L, 100L)
                        "$dlMb / $totMb MB · $pct%"
                    } else {
                        "$dlMb MB"
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (isIdLang) "Mengunduh ${updateState.release.tag}..." else "Downloading ${updateState.release.tag}...",
                                    color = ObsidianColors.PureSilver,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = progressText,
                                    color = ObsidianColors.DimSilver,
                                    fontSize = 10.sp
                                )
                            }
                            ObsidianTextAction(
                                text = if (isIdLang) "Batal" else "Cancel",
                                color = ObsidianColors.CrimsonAlert,
                                onClick = { AppUpdateManager.cancelDownload() }
                            )
                        }
                        if (updateState.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = {
                                    (updateState.downloadedBytes.toFloat() / updateState.totalBytes.toFloat()).coerceIn(0f, 1f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = ObsidianColors.CobaltAccent,
                                trackColor = Color(0xFF1F2430)
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = ObsidianColors.CobaltAccent,
                                trackColor = Color(0xFF1F2430)
                            )
                        }
                    }
                }
                is UpdateState.ReadyToInstall -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isIdLang) "Siap dipasang · ${updateState.release.tag}" else "Ready to install · ${updateState.release.tag}",
                                color = ObsidianColors.EmeraldNominal,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isIdLang) "Ketuk Install untuk memperbarui tanpa menghapus data" else "Tap Install to update without losing data",
                                color = ObsidianColors.MutedSilver,
                                fontSize = 10.sp
                            )
                        }
                        ObsidianTextAction(
                            text = if (isIdLang) "Install Sekarang" else "Install now",
                            color = ObsidianColors.EmeraldNominal,
                            onClick = { AppUpdateManager.triggerInstall(context, updateState.apkFile) }
                        )
                    }
                }
                is UpdateState.Error -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isIdLang) updateState.messageId else updateState.messageEn,
                            color = ObsidianColors.AmberCaution,
                            fontSize = 10.5.sp,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        )
                        ObsidianTextAction(
                            text = if (isIdLang) "Coba lagi" else "Retry",
                            onClick = { AppUpdateManager.checkForUpdates(context, force = true) }
                        )
                    }
                }
            }
            SettingsHairlineDivider()
            SettingsNavRow(
                label = "App Info",
                valueText = "",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            )
        }
    }

    MicSampleSection(isIdLang = isIdLang)

    SettingsSectionGroup(title = if (isIdLang) "KESEHATAN PERANGKAT" else "DEVICE HEALTH") {
        SettingsInsetCard {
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
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isIdLang) "Penyimpanan tersedia" else "Free storage",
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = h?.let { "${SystemHealth.formatBytes(it.freeStorageBytes)} (${it.freeStoragePercent}%)" } ?: "—",
                    color = if (h?.isStorageLow == true) ObsidianColors.AmberCaution else ObsidianColors.MutedSilver,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
                if (h?.isStorageLow == true) {
                    Spacer(modifier = Modifier.width(8.dp))
                    ObsidianTextAction(
                        text = if (isIdLang) "Kelola" else "Manage",
                        color = permissionActionColor(false),
                        onClick = { SystemHealth.openStorageSettings(context) }
                    )
                }
            }
        }
    }

    SettingsSectionGroup(title = if (isIdLang) "OPTIMASI OTOMATIS" else "AUTO OPTIMIZATION") {
        SettingsInsetCard {
            SettingsRowShell(label = if (isIdLang) "Optimasi RAM otomatis" else "Auto RAM optimizer") {
                ObsidianToggle(
                    checked = ramOptimizeOn,
                    onCheckedChange = { BackgroundAppTrimmer.setEnabled(context, it) }
                )
            }
            if (ramOptimizeOn) {
                SettingsHairlineDivider()
                DiagnosticsRow(
                    label = if (isIdLang) "Terakhir dioptimasi" else "Last optimized",
                    value = lastTrim?.let { run ->
                        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(run.timeMs))
                        if (isIdLang) "$time · ${run.closedCount} app ditutup" else "$time · ${run.closedCount} apps closed"
                    } ?: if (isIdLang) "Belum perlu" else "Not needed yet"
                )
            }
        }
    }
}

/**
 * Records 30 s of what the wake word engine hears (plus a log of each detection decision) so head-unit
 * wake word behaviour can be analysed and tuned offline. Needs the wake word on, since it taps its mic.
 */
@Composable
private fun MicSampleSection(isIdLang: Boolean) {
    val context = LocalContext.current
    val wakeWordOn by WakeWordSignals.enabled.collectAsState()
    val sampleState by MicSampleRecorder.state.collectAsState()
    val phrase = WakeWordSignals.PHRASE_LABEL

    SettingsSectionGroup(title = if (isIdLang) "DIAGNOSTIK SUARA" else "VOICE DIAGNOSTICS") {
        SettingsInsetCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isIdLang) "Rekam sampel mic (${MicSampleRecorder.DURATION_SEC} dtk)" else "Record mic sample (${MicSampleRecorder.DURATION_SEC} s)",
                        color = ObsidianColors.PureSilver,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    val status = when (val st = sampleState) {
                        MicSampleState.Idle -> null
                        MicSampleState.Waiting -> if (isIdLang) "Menunggu mikrofon…" else "Waiting for microphone…"
                        is MicSampleState.Recording -> if (isIdLang) {
                            "Merekam… ${st.elapsedSec}/${st.totalSec} dtk"
                        } else {
                            "Recording… ${st.elapsedSec}/${st.totalSec} s"
                        }
                        is MicSampleState.Done -> if (st.savedToDownloads) {
                            if (isIdLang) "Tersimpan di Download/RioSense · ${st.wav.name}" else "Saved to Download/RioSense · ${st.wav.name}"
                        } else {
                            if (isIdLang) "Selesai · ${st.wav.name}" else "Done · ${st.wav.name}"
                        }
                        is MicSampleState.Failed -> if (isIdLang) "Gagal: ${st.message}" else "Failed: ${st.message}"
                    }
                    if (status != null) {
                        Text(
                            text = status,
                            color = when (sampleState) {
                                is MicSampleState.Failed -> ObsidianColors.CrimsonAlert
                                is MicSampleState.Recording -> ObsidianColors.AmberCaution
                                is MicSampleState.Done -> ObsidianColors.EmeraldNominal
                                else -> ObsidianColors.MutedSilver
                            },
                            fontSize = 10.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                when (val st = sampleState) {
                    MicSampleState.Waiting, is MicSampleState.Recording -> ObsidianTextAction(
                        text = if (isIdLang) "Batal" else "Cancel",
                        color = ObsidianColors.CrimsonAlert,
                        onClick = { MicSampleRecorder.cancel() }
                    )
                    is MicSampleState.Done -> Row(verticalAlignment = Alignment.CenterVertically) {
                        ObsidianTextAction(
                            text = if (isIdLang) "Bagikan" else "Share",
                            onClick = {
                                runCatching { context.startActivity(MicSampleRecorder.shareIntent(context, st)) }
                            }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        ObsidianTextAction(
                            text = if (isIdLang) "Ulang" else "Again",
                            color = ObsidianColors.MutedSilver,
                            enabled = wakeWordOn,
                            onClick = { MicSampleRecorder.requestStart() }
                        )
                    }
                    else -> ObsidianTextAction(
                        text = if (isIdLang) "Rekam" else "Record",
                        enabled = wakeWordOn,
                        color = if (wakeWordOn) ObsidianColors.EmeraldNominal else ObsidianColors.DimSilver,
                        onClick = { MicSampleRecorder.requestStart() }
                    )
                }
            }
        }
        Text(
            text = if (!wakeWordOn) {
                if (isIdLang) "Aktifkan Panggil Suara dulu (Pengaturan Suara) untuk merekam sampel." else "Turn on the wake word first (Voice settings) to record a sample."
            } else if (isIdLang) {
                "Nyalakan mesin & AC, putar musik seperti biasa, lalu panggil \"$phrase\" 4–5 kali dan ngobrol biasa. Asisten tidak akan terbuka selama merekam."
            } else {
                "Run the engine & AC, play music as usual, then say \"$phrase\" 4–5 times and chat normally. The assistant won't open while recording."
            },
            color = ObsidianColors.MutedSilver,
            fontSize = 10.5.sp,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp)
        )
    }
}

@Composable
private fun SettingsSectionGroup(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            color = ObsidianColors.DimSilver,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.7.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        content()
    }
}

@Composable
private fun SettingsInsetCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(InsetCardBg)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        content = content
    )
}

@Composable
private fun SettingsRowShell(
    label: String,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = ObsidianColors.PureSilver,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            maxLines = 2
        )
        trailing()
    }
}

@Composable
private fun SettingsNavRow(
    label: String,
    valueText: String,
    onClick: () -> Unit,
    valueColor: Color = ObsidianColors.MutedSilver
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = ObsidianColors.PureSilver,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = valueText,
                color = valueColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            ChevronVector(
                tint = ObsidianColors.DimSilver,
                modifier = Modifier.size(11.dp)
            )
        }
    }
}

@Composable
private fun PermissionsSettingsPane(
    isIdLang: Boolean,
    hasMediaAccess: Boolean,
    hasLocationPermission: Boolean,
    hasMicPermission: Boolean,
    hasOverlayPermission: Boolean,
    hasUsageAccess: Boolean,
    hasAccessibilityAccess: Boolean,
    isDefaultHome: Boolean,
    onRequestLocationPermission: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenHomeLauncherSettings: () -> Unit,
    onShowPermissionGuide: (SystemPermissionGuide) -> Unit
) {
    val s = appStrings()

    fun actionText(granted: Boolean): String =
        if (granted) s.defaultLauncherChange else s.overlayPermissionAction

    SettingsSectionGroup(title = if (isIdLang) "FITUR UTAMA" else "CORE FEATURES") {
        SettingsInsetCard {
            PermissionItemRow(
                title = if (isIdLang) "Akses Media & Musik" else "Media & Music Access",
                subtitle = if (isIdLang) {
                    "Agar Dynamic Island mendeteksi lagu dari Spotify, YTM, dan player lain"
                } else {
                    "Lets Dynamic Island detect playback from Spotify, YTM, and music apps"
                },
                granted = hasMediaAccess,
                actionLabel = actionText(hasMediaAccess),
                onClick = { onShowPermissionGuide(SystemPermissionGuide.MEDIA_ACCESS) }
            )
            SettingsHairlineDivider()
            PermissionItemRow(
                title = if (isIdLang) "Lokasi & GPS" else "Location & GPS",
                subtitle = if (isIdLang) {
                    "Untuk Live Map, navigasi rute, cuaca, dan perekaman trip"
                } else {
                    "For Live Map, turn-by-turn routes, weather, and trip recording"
                },
                granted = hasLocationPermission,
                actionLabel = actionText(hasLocationPermission),
                onClick = {
                    if (!hasLocationPermission) {
                        onRequestLocationPermission()
                    } else {
                        onShowPermissionGuide(SystemPermissionGuide.LOCATION_BLOCKED)
                    }
                }
            )
            SettingsHairlineDivider()
            PermissionItemRow(
                title = if (isIdLang) "Mikrofon" else "Microphone",
                subtitle = if (isIdLang) {
                    "Untuk Voice Command dan panggilan suara \"Halo Rio\""
                } else {
                    "For Voice Commands and hands-free \"Halo Rio\" wake word"
                },
                granted = hasMicPermission,
                actionLabel = actionText(hasMicPermission),
                onClick = {
                    if (!hasMicPermission) {
                        onRequestMicPermission()
                    } else {
                        onShowPermissionGuide(SystemPermissionGuide.MIC_BLOCKED)
                    }
                }
            )
        }
    }

    SettingsSectionGroup(title = if (isIdLang) "OVERLAY & SISTEM" else "OVERLAY & SYSTEM") {
        SettingsInsetCard {
            PermissionItemRow(
                title = s.overlayPermissionLabel,
                subtitle = if (isIdLang) {
                    "Untuk Floating Dock, Dynamic Island global, dan layar gelap malam"
                } else {
                    "For Global Dock, Dynamic Island over other apps, and Night Blackout"
                },
                granted = hasOverlayPermission,
                actionLabel = actionText(hasOverlayPermission),
                onClick = { onShowPermissionGuide(SystemPermissionGuide.OVERLAY) }
            )
            SettingsHairlineDivider()
            PermissionItemRow(
                title = if (isIdLang) "Akses Aplikasi Aktif (Smart Island)" else "Usage Access (Smart Island)",
                subtitle = if (isIdLang) {
                    "Menyembunyikan pill musik/navigasi otomatis saat aplikasinya sedang dibuka"
                } else {
                    "Auto-hides music or nav pills while their source app is already open"
                },
                granted = hasUsageAccess,
                actionLabel = actionText(hasUsageAccess),
                onClick = { onShowPermissionGuide(SystemPermissionGuide.USAGE_ACCESS) }
            )
            SettingsHairlineDivider()
            PermissionItemRow(
                title = if (isIdLang) "Aksesibilitas (Recent Apps Dock)" else "Accessibility (Dock Recent Apps)",
                subtitle = if (isIdLang) {
                    "Untuk tombol Recent Apps di Global Dock agar bisa berpindah aplikasi"
                } else {
                    "Lets the Global Dock Recent Apps button open Android's app switcher"
                },
                granted = hasAccessibilityAccess,
                actionLabel = actionText(hasAccessibilityAccess),
                onClick = { onShowPermissionGuide(SystemPermissionGuide.ACCESSIBILITY) }
            )
            SettingsHairlineDivider()
            PermissionItemRow(
                title = s.defaultLauncherLabel,
                subtitle = if (isIdLang) {
                    "Jadikan RioSense sebagai layar utama saat tombol Home ditekan"
                } else {
                    "Set RioSense as the default Home screen on your Head Unit"
                },
                granted = isDefaultHome,
                actionLabel = if (isDefaultHome) s.defaultLauncherChange else s.defaultLauncherAction,
                onClick = onOpenHomeLauncherSettings
            )
        }
    }
}

@Composable
private fun PermissionItemRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = ObsidianColors.PureSilver,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = ObsidianColors.MutedSilver,
                fontSize = 10.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        ObsidianTextAction(
            text = actionLabel,
            color = permissionActionColor(granted),
            onClick = onClick
        )
    }
}

/** Apple-style rounded-square gradient badge with crisp vector icon for each sidebar category. */
@Composable
private fun AppleStyleSettingIcon(category: SettingsCategory) {
    val gradient = when (category) {
        SettingsCategory.GENERAL -> listOf(Color(0xFF5D6575), Color(0xFF3E4451))
        SettingsCategory.DISPLAY -> listOf(Color(0xFF3B82F6), Color(0xFF2257D6))
        SettingsCategory.DOCK_ISLAND -> listOf(Color(0xFF2EA9A9), Color(0xFF1C7A7A))
        SettingsCategory.VOICE_AUDIO -> listOf(Color(0xFFE5484D), Color(0xFFC1272D))
        SettingsCategory.VEHICLE_ALERTS -> listOf(Color(0xFFE68A2E), Color(0xFFBE6215))
        SettingsCategory.PERMISSIONS -> listOf(Color(0xFF6366F1), Color(0xFF4338CA))
        SettingsCategory.HEAD_UNIT -> listOf(Color(0xFF56637A), Color(0xFF343D4D))
        SettingsCategory.SYSTEM_DIAGNOSTICS -> listOf(Color(0xFF34B37A), Color(0xFF1F8256))
    }

    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(Brush.verticalGradient(gradient)),
        contentAlignment = Alignment.Center
    ) {
        val iconTint = Color.White
        Canvas(modifier = Modifier.size(14.dp)) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val stroke = 1.4.dp.toPx()

            when (category) {
                SettingsCategory.GENERAL -> {
                    drawMechanicalGearIcon(
                        tint = iconTint,
                        strokePx = 1.25.dp.toPx()
                    )
                }
                SettingsCategory.DISPLAY -> {
                    drawCircle(
                        color = iconTint,
                        radius = w * 0.19f,
                        center = Offset(cx, cy)
                    )
                    for (i in 0 until 8) {
                        val a = (i * 45f) * (PI / 180f)
                        val r0 = w * 0.33f
                        val r1 = w * 0.45f
                        drawLine(
                            color = iconTint,
                            start = Offset(cx + (r0 * cos(a)).toFloat(), cy + (r0 * sin(a)).toFloat()),
                            end = Offset(cx + (r1 * cos(a)).toFloat(), cy + (r1 * sin(a)).toFloat()),
                            strokeWidth = stroke * 0.95f,
                            cap = StrokeCap.Round
                        )
                    }
                }
                SettingsCategory.DOCK_ISLAND -> {
                    drawRoundRect(
                        color = iconTint,
                        topLeft = Offset(w * 0.12f, h * 0.16f),
                        size = Size(w * 0.76f, h * 0.68f),
                        cornerRadius = CornerRadius(w * 0.14f),
                        style = Stroke(width = stroke)
                    )
                    drawLine(
                        color = iconTint,
                        start = Offset(w * 0.30f, h * 0.30f),
                        end = Offset(w * 0.70f, h * 0.30f),
                        strokeWidth = stroke * 1.1f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = iconTint,
                        start = Offset(w * 0.26f, h * 0.68f),
                        end = Offset(w * 0.74f, h * 0.68f),
                        strokeWidth = stroke * 1.1f,
                        cap = StrokeCap.Round
                    )
                }
                SettingsCategory.VOICE_AUDIO -> {
                    drawRoundRect(
                        color = iconTint,
                        topLeft = Offset(w * 0.36f, h * 0.10f),
                        size = Size(w * 0.28f, h * 0.46f),
                        cornerRadius = CornerRadius(w * 0.14f)
                    )
                    drawArc(
                        color = iconTint,
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(w * 0.22f, h * 0.26f),
                        size = Size(w * 0.56f, h * 0.46f),
                        style = Stroke(width = stroke * 0.95f, cap = StrokeCap.Round)
                    )
                    drawLine(
                        color = iconTint,
                        start = Offset(cx, h * 0.72f),
                        end = Offset(cx, h * 0.88f),
                        strokeWidth = stroke * 0.95f,
                        cap = StrokeCap.Round
                    )
                }
                SettingsCategory.VEHICLE_ALERTS -> {
                    val tri = Path().apply {
                        moveTo(cx, h * 0.12f)
                        lineTo(w * 0.90f, h * 0.86f)
                        lineTo(w * 0.10f, h * 0.86f)
                        close()
                    }
                    drawPath(
                        path = tri,
                        color = iconTint,
                        style = Stroke(width = stroke, join = StrokeJoin.Round)
                    )
                    drawLine(
                        color = iconTint,
                        start = Offset(cx, h * 0.38f),
                        end = Offset(cx, h * 0.60f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = iconTint,
                        radius = w * 0.055f,
                        center = Offset(cx, h * 0.73f)
                    )
                }
                SettingsCategory.PERMISSIONS -> {
                    val shield = Path().apply {
                        moveTo(cx, h * 0.10f)
                        lineTo(w * 0.84f, h * 0.24f)
                        lineTo(w * 0.84f, h * 0.54f)
                        quadraticBezierTo(w * 0.84f, h * 0.78f, cx, h * 0.90f)
                        quadraticBezierTo(w * 0.16f, h * 0.78f, w * 0.16f, h * 0.54f)
                        lineTo(w * 0.16f, h * 0.24f)
                        close()
                    }
                    drawPath(
                        path = shield,
                        color = iconTint,
                        style = Stroke(width = stroke, join = StrokeJoin.Round)
                    )
                    val check = Path().apply {
                        moveTo(w * 0.34f, h * 0.50f)
                        lineTo(w * 0.46f, h * 0.62f)
                        lineTo(w * 0.67f, h * 0.39f)
                    }
                    drawPath(
                        path = check,
                        color = iconTint,
                        style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                SettingsCategory.HEAD_UNIT -> {
                    drawRoundRect(
                        color = iconTint,
                        topLeft = Offset(w * 0.08f, h * 0.14f),
                        size = Size(w * 0.84f, h * 0.60f),
                        cornerRadius = CornerRadius(w * 0.12f),
                        style = Stroke(width = stroke, join = StrokeJoin.Round)
                    )
                    drawCircle(
                        color = iconTint,
                        radius = w * 0.13f,
                        center = Offset(cx, h * 0.44f),
                        style = Stroke(width = stroke * 0.9f)
                    )
                    for (i in 0 until 6) {
                        val a = (i * 60f) * (PI / 180f)
                        val r0 = w * 0.14f
                        val r1 = w * 0.22f
                        drawLine(
                            color = iconTint,
                            start = Offset(cx + (r0 * cos(a)).toFloat(), h * 0.44f + (r0 * sin(a)).toFloat()),
                            end = Offset(cx + (r1 * cos(a)).toFloat(), h * 0.44f + (r1 * sin(a)).toFloat()),
                            strokeWidth = stroke * 0.9f,
                            cap = StrokeCap.Round
                        )
                    }
                    drawLine(
                        color = iconTint,
                        start = Offset(w * 0.32f, h * 0.86f),
                        end = Offset(w * 0.68f, h * 0.86f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
                SettingsCategory.SYSTEM_DIAGNOSTICS -> {
                    val wave = Path().apply {
                        moveTo(w * 0.08f, cy)
                        lineTo(w * 0.30f, cy)
                        lineTo(w * 0.42f, h * 0.20f)
                        lineTo(w * 0.58f, h * 0.80f)
                        lineTo(w * 0.70f, cy)
                        lineTo(w * 0.92f, cy)
                    }
                    drawPath(
                        path = wave,
                        color = iconTint,
                        style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChevronVector(
    tint: Color,
    pointLeft: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.5.dp.toPx()
        val path = Path().apply {
            if (pointLeft) {
                moveTo(w * 0.70f, h * 0.16f)
                lineTo(w * 0.28f, h * 0.50f)
                lineTo(w * 0.70f, h * 0.84f)
            } else {
                moveTo(w * 0.30f, h * 0.16f)
                lineTo(w * 0.72f, h * 0.50f)
                lineTo(w * 0.30f, h * 0.84f)
            }
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun PlayPauseVectorIcon(
    isPlaying: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (isPlaying) {
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.22f, h * 0.14f),
                size = Size(w * 0.20f, h * 0.72f),
                cornerRadius = CornerRadius(w * 0.06f)
            )
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.58f, h * 0.14f),
                size = Size(w * 0.20f, h * 0.72f),
                cornerRadius = CornerRadius(w * 0.06f)
            )
        } else {
            val play = Path().apply {
                moveTo(w * 0.24f, h * 0.14f)
                lineTo(w * 0.86f, h * 0.50f)
                lineTo(w * 0.24f, h * 0.86f)
                close()
            }
            drawPath(path = play, color = tint)
        }
    }
}

@Composable
private fun BackArrowVector(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cy = h * 0.5f
        val leftX = w * 0.16f
        val rightX = w * 0.84f
        val headX = w * 0.46f
        val stroke = 1.6.dp.toPx()
        drawLine(ObsidianColors.PureSilver, Offset(rightX, cy), Offset(leftX, cy), stroke, StrokeCap.Round)
        drawLine(ObsidianColors.PureSilver, Offset(headX, h * 0.22f), Offset(leftX, cy), stroke, StrokeCap.Round)
        drawLine(ObsidianColors.PureSilver, Offset(headX, h * 0.78f), Offset(leftX, cy), stroke, StrokeCap.Round)
    }
}
