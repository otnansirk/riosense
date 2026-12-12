package id.bangsadigital.riosense.ui.components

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
import id.bangsadigital.riosense.voice.WakeTemplateMatcher
import id.bangsadigital.riosense.voice.WakeWordSignals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    SYSTEM_DIAGNOSTICS
}

internal enum class SettingsSubPage {
    ICON_STYLE,
    WAKE_WORD,
    WAKE_WORD_ENROLL,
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
    val wakeEnrollment by WakeWordSignals.enrollment.collectAsState()
    val updateState by AppUpdateManager.state.collectAsState()

    DisposableEffect(Unit) {
        onDispose { WakeWordSignals.cancelEnrollment(context) }
    }

    LaunchedEffect(wakeEnrollment != null) {
        if (wakeEnrollment != null) {
            selectedCategory = SettingsCategory.VOICE_AUDIO
            activeSubPage = SettingsSubPage.WAKE_WORD_ENROLL
        } else if (activeSubPage == SettingsSubPage.WAKE_WORD_ENROLL) {
            activeSubPage = SettingsSubPage.WAKE_WORD
        }
    }

    fun navigateBackFromSubPage() {
        if (activeSubPage == SettingsSubPage.WAKE_WORD_ENROLL) {
            WakeWordSignals.cancelEnrollment(context)
            activeSubPage = SettingsSubPage.WAKE_WORD
        } else {
            activeSubPage = null
        }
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

    var offlinePackStatus by remember {
        mutableStateOf(
            if (isIdLang) "Memeriksa paket offline..." else "Checking offline packs..."
        )
    }
    var offlinePackReady by remember { mutableStateOf(false) }
    var offlinePackCanDownload by remember { mutableStateOf(false) }
    LaunchedEffect(currentLanguage, selectedCategory) {
        checkOnDeviceOfflinePacks(context, isIdLang) { statusText, installedReady, canDownload ->
            offlinePackStatus = statusText
            offlinePackReady = installedReady
            offlinePackCanDownload = canDownload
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
        SettingsCategory.SYSTEM_DIAGNOSTICS -> if (isIdLang) "Sistem & Diagnostik" else "System & Diagnostics"
    }

    fun subPageTitle(page: SettingsSubPage): String = when (page) {
        SettingsSubPage.ICON_STYLE -> if (isIdLang) "Ikon Aplikasi" else "App Icons"
        SettingsSubPage.WAKE_WORD -> if (isIdLang) "Panggil Rio dengan Suara" else "Wake by Voice"
        SettingsSubPage.WAKE_WORD_ENROLL -> if (isIdLang) "Rekam Suara" else "Record Voice"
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
                        .clickable {
                            WakeWordSignals.cancelEnrollment(context)
                            onBack()
                        },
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
                                if (activeSubPage == SettingsSubPage.WAKE_WORD_ENROLL) {
                                    WakeWordSignals.cancelEnrollment(context)
                                }
                                selectedCategory = cat
                                activeSubPage = null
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
                        val backParentLabel = if (activeSubPage == SettingsSubPage.WAKE_WORD_ENROLL) {
                            subPageTitle(SettingsSubPage.WAKE_WORD)
                        } else {
                            categoryTitle(selectedCategory)
                        }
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
                if (activeSubPage == SettingsSubPage.WAKE_WORD_ENROLL) {
                    WakeWordEnrollSubPage(
                        isIdLang = isIdLang,
                        onBackToWakeWord = { activeSubPage = SettingsSubPage.WAKE_WORD }
                    )
                } else {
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
                                activeSubPage == SettingsSubPage.WAKE_WORD -> WakeWordSubPage(isIdLang = isIdLang)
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
                                    launcherSettings = launcherSettings,
                                    hasOverlayPermission = hasOverlayPermission,
                                    onDockEnabledChange = onDockEnabledChange,
                                    onDockDisplayModeChange = onDockDisplayModeChange,
                                    onDockPositionChange = onDockPositionChange,
                                    onDockSizeChange = onDockSizeChange,
                                    onRequestOverlayPermission = onRequestOverlayPermission
                                )
                                selectedCategory == SettingsCategory.VOICE_AUDIO -> VoiceAudioSettingsPane(
                                    telemetry = telemetry,
                                    isIdLang = isIdLang,
                                    hasOverlayPermission = hasOverlayPermission,
                                    onRequestOverlayPermission = onRequestOverlayPermission,
                                    offlinePackStatus = offlinePackStatus,
                                    offlinePackReady = offlinePackReady,
                                    offlinePackCanDownload = offlinePackCanDownload,
                                    onOfflinePackUpdate = { statusText, installedReady, canDownload ->
                                        offlinePackStatus = statusText
                                        offlinePackReady = installedReady
                                        offlinePackCanDownload = canDownload
                                    },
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
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = s.liveMapPoiLabel,
                        color = ObsidianColors.PureSilver,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MapPoiCategory.entries.forEach { category ->
                            val enabled = category in telemetry.liveMapPoiCategories
                            val accent = poiAccentColor(category)
                            val catLabel = when (category) {
                                MapPoiCategory.FUEL -> s.poiFuel
                                MapPoiCategory.MINIMARKET -> s.poiMinimarket
                                MapPoiCategory.MOSQUE -> s.poiMosque
                                MapPoiCategory.REST_AREA -> s.poiRestArea
                                MapPoiCategory.WORKSHOP -> s.poiWorkshop
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (enabled) accent.copy(alpha = 0.16f)
                                        else Color(0xFF161922)
                                    )
                                    .border(
                                        width = 0.8.dp,
                                        color = if (enabled) accent.copy(alpha = 0.55f) else Color(0xFF242834),
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                    .clickable { onToggleLiveMapPoiCategory(category) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (enabled) accent else Color(0xFF565F73))
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = catLabel,
                                    color = if (enabled) ObsidianColors.PureSilver else Color(0xFF7D8596),
                                    fontSize = 11.sp,
                                    fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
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
            SettingsRowShell(label = if (isIdLang) "Logo saat menyala" else "Logo on wake") {
                ObsidianToggle(
                    checked = splashOn,
                    onCheckedChange = { SplashPolicy.setEnabled(context, it) }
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
    launcherSettings: LauncherSettings,
    hasOverlayPermission: Boolean,
    onDockEnabledChange: (Boolean) -> Unit,
    onDockDisplayModeChange: (DockDisplayMode) -> Unit,
    onDockPositionChange: (DockPosition) -> Unit,
    onDockSizeChange: (DockSize) -> Unit,
    onRequestOverlayPermission: () -> Unit
) {
    val s = appStrings()
    val context = LocalContext.current
    val hasUsageAccess = rememberStatusOnResume { ForegroundAppTracker.hasUsageAccess(it) }

    SettingsSectionGroup(title = "GLOBAL DOCK") {
        SettingsInsetCard(
            modifier = Modifier.tourTarget(AppTourTarget.SETTINGS_DOCK)
        ) {
            SettingsRowShell(label = s.globalDockLabel) {
                ObsidianToggle(
                    checked = launcherSettings.dockEnabled && hasOverlayPermission,
                    onCheckedChange = onDockEnabledChange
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
                SettingsHairlineDivider()
                SettingsRowShell(label = s.overlayPermissionLabel) {
                    ObsidianTextAction(
                        text = if (hasOverlayPermission) s.defaultLauncherChange else s.overlayPermissionAction,
                        color = permissionActionColor(hasOverlayPermission),
                        onClick = onRequestOverlayPermission
                    )
                }
            }
        }
    }

    SettingsSectionGroup(title = "DYNAMIC ISLAND") {
        SettingsInsetCard {
            SettingsRowShell(label = "Smart Island") {
                ObsidianTextAction(
                    text = if (hasUsageAccess) s.defaultLauncherChange else s.overlayPermissionAction,
                    color = permissionActionColor(hasUsageAccess),
                    onClick = { ForegroundAppTracker.openUsageAccessSettings(context) }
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
    onRequestOverlayPermission: () -> Unit,
    offlinePackStatus: String,
    offlinePackReady: Boolean,
    offlinePackCanDownload: Boolean,
    onOfflinePackUpdate: (statusText: String, installedReady: Boolean, canDownload: Boolean) -> Unit,
    onWelcomeSoundModeChange: (WelcomeSoundMode) -> Unit,
    onEngineOffVoiceReminderChange: (Boolean) -> Unit,
    onVoiceButtonStyleChange: (VoiceButtonStyle) -> Unit,
    onOpenWakeWordSubPage: () -> Unit
) {
    val s = appStrings()
    val context = LocalContext.current
    val voiceReplyOn by VoiceReplyPolicy.enabled.collectAsState()
    val wakeWordOn by WakeWordSignals.enabled.collectAsState()
    val voices by WakeWordSignals.voices.collectAsState()
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val wakeSummary = if (wakeWordOn) {
        if (isIdLang) "Aktif · ${voices.size} suara" else "On · ${voices.size} voices"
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
                        onClick = onRequestOverlayPermission,
                        color = permissionActionColor(false)
                    )
                }
            }
            SettingsHairlineDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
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
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = offlinePackStatus,
                        color = if (offlinePackReady) ObsidianColors.EmeraldNominal else ObsidianColors.DimSilver,
                        fontSize = 10.sp,
                        maxLines = 2
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                if (offlinePackReady) {
                    ObsidianTextAction(
                        text = s.voiceSttDeleteBtn,
                        color = ObsidianColors.CrimsonAlert,
                        onClick = { showDeleteConfirm = true }
                    )
                } else if (offlinePackCanDownload) {
                    ObsidianTextAction(
                        text = s.voiceSttDownloadBtn,
                        onClick = {
                            triggerOrOpenOfflineSpeechPacks(
                                context = context,
                                isId = isIdLang,
                                onStatusUpdate = onOfflinePackUpdate
                            )
                        }
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = Color(0xFF14171F),
            titleContentColor = ObsidianColors.PureSilver,
            textContentColor = ObsidianColors.MutedSilver,
            title = {
                Text(text = s.voiceSttDeleteConfirmTitle, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            },
            text = {
                Text(text = s.voiceSttDeleteConfirmBody, fontSize = 12.sp)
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
                    Text(text = s.cancel, color = ObsidianColors.DimSilver)
                }
            }
        )
    }
}

@Composable
private fun WakeWordSubPage(isIdLang: Boolean) {
    val context = LocalContext.current
    val wakeWordOn by WakeWordSignals.enabled.collectAsState()
    val voices by WakeWordSignals.voices.collectAsState()
    val liveStatus by WakeWordSignals.liveStatus.collectAsState()
    var confirmDelete by remember { mutableStateOf<Int?>(null) }

    val previewScope = rememberCoroutineScope()
    var playingVoice by remember { mutableStateOf<Int?>(null) }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        playingVoice = null
    }
    DisposableEffect(Unit) { onDispose { stopPreview() } }
    val voiceLabel: (Int) -> String = { if (isIdLang) "Suara $it" else "Voice $it" }

    SettingsInsetCard {
        SettingsRowShell(label = if (isIdLang) "Panggil Rio dengan suara" else "Wake Rio by voice") {
            ObsidianToggle(
                checked = wakeWordOn,
                onCheckedChange = { on ->
                    if (!on) stopPreview()
                    if (on && WakeWordSignals.voices.value.isEmpty()) WakeWordSignals.startEnrollment(context)
                    else WakeWordSignals.setEnabled(context, on)
                }
            )
        }
    }

    if (wakeWordOn && voices.isNotEmpty() && liveStatus.isNotEmpty()) {
        val statusText: String
        val statusColor: Color
        when {
            liveStatus == "listening" -> {
                statusText = if (isIdLang) "Aktif mendengarkan \"Hai Rio\"" else "Actively listening for \"Hey Rio\""
                statusColor = ObsidianColors.EmeraldNominal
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
        SettingsSectionGroup(title = if (isIdLang) "PROFIL SUARA TERDAFTAR" else "ENROLLED VOICES") {
            SettingsInsetCard {
                voices.forEachIndexed { idx, voice ->
                    if (idx > 0) SettingsHairlineDivider()
                    val isPlaying = playingVoice == voice
                    WakeVoiceRow(text = voiceLabel(voice), textColor = ObsidianColors.PureSilver) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (isPlaying) {
                                        stopPreview()
                                    } else {
                                        stopPreview()
                                        playingVoice = voice
                                        previewJob = previewScope.launch {
                                            try {
                                                WakeTemplateMatcher.playPreview(context, voice)
                                            } finally {
                                                if (playingVoice == voice) playingVoice = null
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            PlayPauseVectorIcon(
                                isPlaying = isPlaying,
                                tint = if (isPlaying) ObsidianColors.EmeraldNominal else ObsidianColors.ChampagneAccent,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        ObsidianTextAction(
                            text = if (isIdLang) "Rekam ulang" else "Re-record",
                            onClick = {
                                stopPreview()
                                WakeWordSignals.startEnrollment(context, voice)
                            },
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
                if (voices.isEmpty()) {
                    WakeVoiceRow(
                        text = if (isIdLang) "Rekam suaramu agar Rio mengenali" else "Record your voice so Rio knows it",
                        textColor = ObsidianColors.AmberCaution
                    ) {
                        ObsidianTextAction(
                            text = if (isIdLang) "Rekam" else "Record",
                            onClick = { WakeWordSignals.startEnrollment(context) },
                            color = permissionActionColor(false)
                        )
                    }
                } else if (voices.size < WakeTemplateMatcher.MAX_VOICES) {
                    SettingsHairlineDivider()
                    WakeVoiceRow(
                        text = if (isIdLang) "Orang lain juga bisa memanggil" else "Let someone else call Rio too",
                        textColor = ObsidianColors.DimSilver
                    ) {
                        ObsidianTextAction(
                            text = if (isIdLang) "Tambah suara" else "Add voice",
                            onClick = {
                                stopPreview()
                                WakeWordSignals.startEnrollment(context)
                            }
                        )
                    }
                }
            }
        }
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
                        stopPreview()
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
}

@Composable
private fun WakeWordEnrollSubPage(
    isIdLang: Boolean,
    onBackToWakeWord: () -> Unit
) {
    val context = LocalContext.current
    val enrollment by WakeWordSignals.enrollment.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center
    ) {
        val current = enrollment
        if (current != null) {
            Box(
                modifier = Modifier
                    .widthIn(min = 260.dp, max = 330.dp)
                    .wrapContentHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(InsetCardBg)
            ) {
                VoiceEnrollContent(
                    enrollment = current,
                    isIdLang = isIdLang,
                    compact = true,
                    onCancel = {
                        WakeWordSignals.cancelEnrollment(context)
                        onBackToWakeWord()
                    },
                    onFinished = {
                        WakeWordSignals.finishEnrollment()
                        onBackToWakeWord()
                    }
                )
            }
        }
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
        }
    }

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
    onClick: () -> Unit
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
                color = ObsidianColors.MutedSilver,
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

/** Apple-style rounded-square gradient badge with crisp vector icon for each sidebar category. */
@Composable
private fun AppleStyleSettingIcon(category: SettingsCategory) {
    val gradient = when (category) {
        SettingsCategory.GENERAL -> listOf(Color(0xFF5D6575), Color(0xFF3E4451))
        SettingsCategory.DISPLAY -> listOf(Color(0xFF3B82F6), Color(0xFF2257D6))
        SettingsCategory.DOCK_ISLAND -> listOf(Color(0xFF2EA9A9), Color(0xFF1C7A7A))
        SettingsCategory.VOICE_AUDIO -> listOf(Color(0xFFE5484D), Color(0xFFC1272D))
        SettingsCategory.VEHICLE_ALERTS -> listOf(Color(0xFFE68A2E), Color(0xFFBE6215))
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
                    drawCircle(
                        color = iconTint,
                        radius = w * 0.24f,
                        center = Offset(cx, cy),
                        style = Stroke(width = stroke)
                    )
                    for (i in 0 until 8) {
                        val a = (i * 45f) * (PI / 180f)
                        val r0 = w * 0.30f
                        val r1 = w * 0.43f
                        drawLine(
                            color = iconTint,
                            start = Offset(cx + (r0 * cos(a)).toFloat(), cy + (r0 * sin(a)).toFloat()),
                            end = Offset(cx + (r1 * cos(a)).toFloat(), cy + (r1 * sin(a)).toFloat()),
                            strokeWidth = stroke * 1.15f,
                            cap = StrokeCap.Round
                        )
                    }
                }
                SettingsCategory.DISPLAY -> {
                    drawCircle(
                        color = iconTint,
                        radius = w * 0.21f,
                        center = Offset(cx, cy),
                        style = Stroke(width = stroke)
                    )
                    for (i in 0 until 8) {
                        val a = (i * 45f) * (PI / 180f)
                        val r0 = w * 0.32f
                        val r1 = w * 0.44f
                        drawLine(
                            color = iconTint,
                            start = Offset(cx + (r0 * cos(a)).toFloat(), cy + (r0 * sin(a)).toFloat()),
                            end = Offset(cx + (r1 * cos(a)).toFloat(), cy + (r1 * sin(a)).toFloat()),
                            strokeWidth = stroke * 0.9f,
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
