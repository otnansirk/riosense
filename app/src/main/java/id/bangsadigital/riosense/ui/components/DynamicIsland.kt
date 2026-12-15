package id.bangsadigital.riosense.ui.components

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import id.bangsadigital.riosense.model.MaintenanceItem
import id.bangsadigital.riosense.model.MaintenanceState
import id.bangsadigital.riosense.model.MaintenanceStatus
import id.bangsadigital.riosense.model.VehicleTelemetry
import id.bangsadigital.riosense.model.VoiceButtonStyle
import id.bangsadigital.riosense.voice.VoiceUiState
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import id.bangsadigital.riosense.ui.i18n.LocalAppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.launcher.CallBridge
import id.bangsadigital.riosense.launcher.CallPhase
import id.bangsadigital.riosense.launcher.CallState
import id.bangsadigital.riosense.launcher.ForegroundAppTracker
import id.bangsadigital.riosense.launcher.MediaSessionBridge
import id.bangsadigital.riosense.launcher.NavigationBridge
import id.bangsadigital.riosense.launcher.NavigationState
import id.bangsadigital.riosense.launcher.NowPlayingState
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val AUTO_COLLAPSE_MS = 6_000L
private const val TRACK_PEEK_MS = 3_500L
private const val ALERT_PEEK_MS = 4_000L
private const val STATUS_VISIBLE_MS = 3_000L
/** An idle island (paused music, service reminder) flies up by itself after this long without use. */
private const val IDLE_AUTO_HIDE_MS = 60_000L
private val IslandBlack = Color(0xFF000000)
private val IslandAlertRed = Color(0xFF3A161A)

/** What the island can show. Lower ordinal = higher priority. */
enum class IslandActivity { CALL, VOICE, ALERT, STATUS, NAVIGATION, MUSIC, SERVICE }

enum class DeviceStatusType { OBD_CONNECTED, OBD_DISCONNECTED, TPMS_ACTIVE, TIRE_SIGNAL_LOST, TIRE_NOT_DETECTED, ODO_SYNCED, STORAGE_LOW, RESTART_SUGGESTED, RAM_OPTIMIZED }

/** A short-lived hardware status notice (shown ~3 s). [detail]: tire count, tire code or odometer km. */
data class DeviceStatusEvent(
    val type: DeviceStatusType,
    val detail: String = "",
    val timeMs: Long = System.currentTimeMillis()
) {
    val isWarning: Boolean
        get() = type == DeviceStatusType.OBD_DISCONNECTED || type == DeviceStatusType.TIRE_SIGNAL_LOST ||
            type == DeviceStatusType.TIRE_NOT_DETECTED ||
            type == DeviceStatusType.STORAGE_LOW || type == DeviceStatusType.RESTART_SUGGESTED

    /** Advisory notices stay a bit longer so they can be read. */
    val visibleMs: Long
        get() = when (type) {
            DeviceStatusType.STORAGE_LOW, DeviceStatusType.RESTART_SUGGESTED -> 8_000L
            DeviceStatusType.TIRE_NOT_DETECTED -> 6_000L
            else -> 3_000L
        }

    fun text(isId: Boolean): String = when (type) {
        DeviceStatusType.OBD_CONNECTED -> if (isId) "OBD-II terhubung" else "OBD-II connected"
        DeviceStatusType.OBD_DISCONNECTED -> if (isId) "OBD-II terputus" else "OBD-II disconnected"
        DeviceStatusType.TPMS_ACTIVE -> if (isId) "TPMS aktif · $detail ban" else "TPMS active · $detail tires"
        DeviceStatusType.TIRE_SIGNAL_LOST -> {
            val pos = tirePositionName(detail, isId)
            if (isId) "Sensor ban $pos tidak terbaca"
            else "${pos.replaceFirstChar { it.uppercase() }} tire sensor not responding"
        }
        DeviceStatusType.TIRE_NOT_DETECTED -> {
            val where = detail.split(',').filter { it.isNotBlank() }.joinToString(", ") { tirePositionName(it, isId) }
            if (isId) "Sensor ban $where belum terbaca" else "$where tire sensor not detected"
        }
        DeviceStatusType.ODO_SYNCED -> {
            val km = detail.toIntOrNull()?.let {
                java.text.NumberFormat.getIntegerInstance(if (isId) java.util.Locale("in", "ID") else java.util.Locale.US).format(it)
            } ?: detail
            if (isId) "ODO disinkronkan · $km km" else "Odometer synced · $km km"
        }
        DeviceStatusType.RESTART_SUGGESTED ->
            if (isId) "HU belum restart $detail hari · restart untuk performa optimal" else "Head unit up $detail days · restart for best performance"
        DeviceStatusType.RAM_OPTIMIZED ->
            if (isId) "RAM dioptimasi · $detail app ditutup" else "RAM optimized · $detail apps closed"
        DeviceStatusType.STORAGE_LOW ->
            if (isId) "Penyimpanan HU tinggal $detail% · ketuk untuk kelola" else "Head unit storage $detail% free · tap to manage"
    }
}

private fun tirePositionName(code: String, isId: Boolean): String = when (code) {
    "FL" -> if (isId) "depan kiri" else "front left"
    "FR" -> if (isId) "depan kanan" else "front right"
    "RL" -> if (isId) "belakang kiri" else "rear left"
    "RR" -> if (isId) "belakang kanan" else "rear right"
    else -> code
}

/** Short, localized vehicle alert line for the island. [critical] alerts peek open automatically. */
data class IslandAlert(val key: String, val text: String, val critical: Boolean)

/** Process-wide data the island needs outside MainActivity (the global overlay lives in a Service). */
object IslandSignals {
    val telemetry = MutableStateFlow<VehicleTelemetry?>(null)
    val maintenance = MutableStateFlow<MaintenanceState?>(null)
    val voice = MutableStateFlow(VoiceUiState())
    val voiceSpeaking = MutableStateFlow(false)
    val deviceStatus = MutableStateFlow<DeviceStatusEvent?>(null)
    /** Set by MainActivity: toggle listening / stop listening / dismiss the result card. */
    var onToggleVoice: (() -> Unit)? = null
    var onStopVoice: (() -> Unit)? = null
    var onDismissVoice: (() -> Unit)? = null
    val voiceButtonStyle = MutableStateFlow(VoiceButtonStyle.TOP_BAR)
    val language = MutableStateFlow(AppLanguage.EN)

    /**
     * Idle items the driver swiped away (shared by the in-app and the global island). Paused music stays
     * hidden until it plays again or the track changes; service reminders until the due list changes.
     */
    val dismissedMusicKey = MutableStateFlow<String?>(null)
    val dismissedServiceKey = MutableStateFlow<String?>(null)
}

fun buildIslandAlerts(t: VehicleTelemetry, isId: Boolean): List<IslandAlert> = buildList {
    val moving = t.speedKmh > 5
    val d = t.doors
    listOf(
        Triple(d.frontLeftOpen, "FL", if (isId) "Pintu FL terbuka" else "FL door open"),
        Triple(d.frontRightOpen, "FR", if (isId) "Pintu FR terbuka" else "FR door open"),
        Triple(d.rearLeftOpen, "RL", if (isId) "Pintu RL terbuka" else "RL door open"),
        Triple(d.rearRightOpen, "RR", if (isId) "Pintu RR terbuka" else "RR door open"),
        Triple(d.trunkOpen, "TRUNK", if (isId) "Bagasi terbuka" else "Tailgate open")
    ).forEach { (open, code, label) ->
        if (open) add(IslandAlert("door_$code", if (moving) "$label · ${t.speedKmh} km/h" else label, critical = moving))
    }
    if (t.isSpeedUnlockAlarm) {
        add(IslandAlert("unlock", if (isId) "Pintu belum dikunci · ${t.speedKmh} km/h" else "Doors unlocked · ${t.speedKmh} km/h", true))
    }
    if (t.isCoolantOverheat) {
        add(IslandAlert("overheat", if (isId) "Mesin overheat ${t.coolantTempC}°C" else "Engine overheat ${t.coolantTempC}°C", true))
    }
    t.alertTires.forEach { tire ->
        val psi = String.format("%.1f", tire.pressurePsi)
        // Spell out the position so it's clear which tire (e.g. "Ban belakang kiri kempes 24.0 PSI")
        val pos = tirePositionName(tire.code, isId)
        val text = when {
            tire.pressurePsi < t.tpmsLowThresholdPsi -> if (isId) "Ban $pos kempes $psi PSI" else "$pos tire low $psi PSI"
            tire.pressurePsi > t.tpmsHighThresholdPsi -> if (isId) "Ban $pos terlalu keras $psi PSI" else "$pos tire high $psi PSI"
            else -> if (isId) "Ban $pos panas ${tire.tempC}°C" else "$pos tire hot ${tire.tempC}°C"
        }
        add(IslandAlert("tire_${tire.code}", text, true))
    }
    val volts = String.format("%.1f", t.batteryVoltage)
    if (t.isBatteryLow) add(IslandAlert("battery", if (isId) "Aki lemah ${volts}V" else "Low battery ${volts}V", false))
    else if (t.isBatteryHigh) add(IslandAlert("battery", if (isId) "Aki overcharge ${volts}V" else "Battery overcharge ${volts}V", false))
}.sortedByDescending { it.critical }

/**
 * iPhone-style "Dynamic Island" used inside RioSense and as the global overlay above other apps.
 *
 * Priority: phone CALL > VOICE command (user-initiated, like Siri) > vehicle ALERT > device STATUS (~3 s)
 * > NAVIGATION (Google Maps / Waze) > MUSIC > SERVICE reminder. With two or more active the
 * island splits like iPhone: the top one keeps the main pill, the next one shrinks into a small round
 * bubble on its right. Tap a part to expand it.
 * - Hidden completely when there is nothing to show.
 * - Critical alerts (and new music tracks) peek open briefly, then settle back.
 * - Expanded view auto-collapses after a few seconds without touch.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DynamicIsland(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Inside RioSense Home the bottom alert toast already shows alerts, so the island can skip them. */
    showAlerts: Boolean = true,
    /** Service reminders are not urgent: shown inside RioSense only, never on top of other apps. */
    showServiceReminders: Boolean = true,
    /** Opens RioSense Home from an expanded alert (global overlay only). */
    onOpenRioSense: (() -> Unit)? = null,
    /** Opens Controls -> Service from an expanded service reminder. */
    onOpenServiceReminders: (() -> Unit)? = null,
    /**
     * Overlay window mode: keep a constant window width and reserve the expanded height for the whole
     * expand/collapse animation, so the WindowManager window never resizes mid-animation.
     */
    reserveExpandedSpace: Boolean = false
) {
    val context = LocalContext.current
    val isId = LocalAppLanguage.current == AppLanguage.ID
    val nowPlaying by MediaSessionBridge.nowPlaying.collectAsState()
    val telemetry by IslandSignals.telemetry.collectAsState()
    val nav by NavigationBridge.state.collectAsState()
    val call by CallBridge.state.collectAsState()

    // Smart Island: hide an activity while its own app is on screen (Maps guidance inside Maps,
    // music inside Spotify / YouTube Music, ...). Needs Usage access; polled only while nav or music is active.
    val musicRunning = enabled && nowPlaying.hasActiveSession && nowPlaying.title.isNotBlank()
    val navRunning = enabled && nav.active && (nav.distance.isNotBlank() || nav.instruction.isNotBlank())
    val callRunning = enabled && call.phase != CallPhase.NONE
    var hasUsageAccess by remember { mutableStateOf(ForegroundAppTracker.hasUsageAccess(context)) }
    var foregroundPackage by remember { mutableStateOf<String?>(null) }
    val needsForegroundCheck = navRunning || musicRunning || callRunning
    LaunchedEffect(needsForegroundCheck) {
        while (needsForegroundCheck) {
            hasUsageAccess = ForegroundAppTracker.hasUsageAccess(context)
            foregroundPackage = withContext(Dispatchers.IO) { ForegroundAppTracker.currentForegroundPackage(context) }
            delay(1_500L)
        }
    }
    fun isSourceAppOnScreen(pkg: String?) = pkg != null && foregroundPackage == pkg
    val hasNav = navRunning && !isSourceAppOnScreen(nav.packageName)
    // A call stays visible unless its own call screen is open
    val hasCall = callRunning && !isSourceAppOnScreen(call.packageName)
    val isIncomingCall = hasCall && call.phase == CallPhase.INCOMING
    val alerts = remember(telemetry, isId, enabled, showAlerts) {
        val t = telemetry
        if (enabled && showAlerts && t != null) buildIslandAlerts(t, isId) else emptyList()
    }
    val hasAlert = alerts.isNotEmpty()
    val voice by IslandSignals.voice.collectAsState()
    val voiceSpeaking by IslandSignals.voiceSpeaking.collectAsState()
    val hasVoice = enabled && (voice.isListening || voice.feedbackCard != null)

    // Device status notices live for STATUS_VISIBLE_MS after they are emitted
    val statusEvent by IslandSignals.deviceStatus.collectAsState()
    var showStatus by remember { mutableStateOf(false) }
    LaunchedEffect(statusEvent) {
        val event = statusEvent
        val age = if (event != null) System.currentTimeMillis() - event.timeMs else Long.MAX_VALUE
        val visibleMs = event?.visibleMs ?: STATUS_VISIBLE_MS
        if (event != null && age < visibleMs) {
            showStatus = true
            delay(visibleMs - age)
        }
        showStatus = false
    }
    val hasStatus = enabled && showStatus && statusEvent != null
    val maintenance by IslandSignals.maintenance.collectAsState()
    val dueServices = remember(maintenance, enabled, showServiceReminders) {
        val m = maintenance
        if (enabled && showServiceReminders && m != null) m.dueOrOverdueItems(System.currentTimeMillis()) else emptyList()
    }
    val serviceKey = remember(dueServices) { dueServices.joinToString("|") { it.toString().hashCode().toString() } }
    val dismissedServiceKey by IslandSignals.dismissedServiceKey.collectAsState()
    val hasService = dueServices.isNotEmpty() && dismissedServiceKey != serviceKey
    val hasOverdueService = remember(dueServices, maintenance) {
        val m = maintenance
        m != null && dueServices.any {
            it.evaluateStatus(System.currentTimeMillis(), m.currentOdometerKm, m.remindDaysBefore, m.remindKmBefore) ==
                MaintenanceStatus.OVERDUE
        }
    }
    // Paused music is "idle": swiped away by hand or automatically (see IDLE_AUTO_HIDE_MS); playing again brings it back
    val trackKey = "${nowPlaying.packageName}|${nowPlaying.title}|${nowPlaying.artist}"
    val dismissedMusicKey by IslandSignals.dismissedMusicKey.collectAsState()
    LaunchedEffect(nowPlaying.isPlaying) {
        if (nowPlaying.isPlaying && IslandSignals.dismissedMusicKey.value != null) IslandSignals.dismissedMusicKey.value = null
    }
    val hasMusic = musicRunning && !isSourceAppOnScreen(nowPlaying.packageName) &&
        !(!nowPlaying.isPlaying && dismissedMusicKey == trackKey)

    // Active activities in priority order; iPhone-style: at most two visible (main pill + bubble)
    val activities = listOfNotNull(
        IslandActivity.CALL.takeIf { hasCall },
        IslandActivity.VOICE.takeIf { hasVoice },
        IslandActivity.ALERT.takeIf { hasAlert },
        IslandActivity.STATUS.takeIf { hasStatus },
        IslandActivity.NAVIGATION.takeIf { hasNav },
        IslandActivity.MUSIC.takeIf { hasMusic },
        IslandActivity.SERVICE.takeIf { hasService }
    )
    val primary: IslandActivity? = activities.firstOrNull()
    val secondary: IslandActivity? = activities.getOrNull(1)
    // Keep showing the last bubble content while it animates out (avoids a flash of the wrong bubble)
    var lastSecondary by remember { mutableStateOf<IslandActivity?>(null) }
    if (secondary != null) lastSecondary = secondary

    var expandedActivity by remember { mutableStateOf<IslandActivity?>(null) }
    var lastInteractionMs by remember { mutableLongStateOf(0L) }
    fun touch() { lastInteractionMs = SystemClock.elapsedRealtime() }
    fun peek(activity: IslandActivity, ms: Long) {
        expandedActivity = activity
        lastInteractionMs = SystemClock.elapsedRealtime() - (AUTO_COLLAPSE_MS - ms)
    }

    // Collapse if the expanded activity went away
    // Voice / an incoming call take over the island: close any expanded card
    LaunchedEffect(hasVoice, isIncomingCall) { if (hasVoice || isIncomingCall) expandedActivity = null }

    LaunchedEffect(hasCall, hasAlert, hasStatus, hasNav, hasMusic, hasService) {
        if (expandedActivity != null && expandedActivity !in activities) expandedActivity = null
    }

    // New critical alert -> peek open (alerts always win over music)
    var seenAlertKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(alerts) {
        val keys = alerts.map { it.key }.toSet()
        val newCritical = alerts.any { it.critical && it.key !in seenAlertKeys }
        if (newCritical && !hasVoice && !hasCall) peek(IslandActivity.ALERT, ALERT_PEEK_MS)
        seenAlertKeys = keys
    }

    // New track -> peek open, but never on top of an active alert
    var lastTrackKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(trackKey, hasMusic) {
        if (!hasMusic) return@LaunchedEffect
        // Only when music owns the main pill (never over an alert or active navigation)
        if (lastTrackKey != null && lastTrackKey != trackKey && expandedActivity == null && primary == IslandActivity.MUSIC) {
            peek(IslandActivity.MUSIC, TRACK_PEEK_MS)
        }
        lastTrackKey = trackKey
    }

    LaunchedEffect(expandedActivity, lastInteractionMs) {
        if (expandedActivity != null) {
            val remaining = AUTO_COLLAPSE_MS - (SystemClock.elapsedRealtime() - lastInteractionMs)
            delay(remaining.coerceAtLeast(0L))
            expandedActivity = null
        }
    }

    val isExpanded = expandedActivity != null && !hasVoice && !isIncomingCall
    // A voice status report renders as a tall card: reserve the expanded window height for it too
    val voiceReportShown = (hasVoice && !voice.isListening && voice.feedbackCard?.detailLines?.isNotEmpty() == true) ||
        isIncomingCall // the incoming-call card is tall too
    // What the main pill shows: the tapped/peeked activity when expanded, else the top-priority one
    val mainActivity = when {
        isIncomingCall -> IslandActivity.CALL
        hasVoice && !hasCall -> IslandActivity.VOICE
        else -> expandedActivity ?: primary
    }
    val isAlertFace = mainActivity == IslandActivity.ALERT

    val cornerRadius by animateDpAsState(
        targetValue = if (isExpanded || voiceReportShown) 26.dp else 17.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "islandCorner"
    )
    val islandColor by animateColorAsState(
        targetValue = if (isAlertFace) IslandAlertRed else IslandBlack,
        animationSpec = tween(260),
        label = "islandColor"
    )

    // Overlay sizing: constant width while visible; reserve expanded height while expanded/collapsing
    val visible = primary != null
    var reserveWidth by remember { mutableStateOf(false) }
    LaunchedEffect(visible, reserveExpandedSpace) {
        if (reserveExpandedSpace && visible) {
            reserveWidth = true
        } else {
            if (reserveWidth) delay(260L)
            reserveWidth = false
        }
    }
    var reserveHeight by remember { mutableStateOf(false) }
    LaunchedEffect(isExpanded, voiceReportShown, reserveExpandedSpace) {
        if (!reserveExpandedSpace) {
            reserveHeight = false
        } else if (isExpanded || voiceReportShown) {
            reserveHeight = true
        } else {
            delay(520L)
            reserveHeight = false
        }
    }

    // Swipe up / left / right to dismiss idle items (paused music, service reminder) or active Voice
    // (swiping away the Voice Island immediately stops spoken reply / listening).
    val isIdle = activities.isNotEmpty() && !isExpanded && activities.all {
        (it == IslandActivity.MUSIC && !nowPlaying.isPlaying) || it == IslandActivity.SERVICE
    }
    val isVoiceSwipeable = primary == IslandActivity.VOICE && !isExpanded
    val canSwipeDismiss = isIdle || isVoiceSwipeable
    // Plain float state (no coroutine per drag event): the pill follows the finger on the very same frame
    val swipeScope = rememberCoroutineScope()
    var swipeX by remember { mutableFloatStateOf(0f) }
    var swipeY by remember { mutableFloatStateOf(0f) }
    var swipeGone by remember { mutableStateOf(false) } // flown away; stays invisible until shown again
    var swipeAnimJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    LaunchedEffect(visible, primary) {
        if (visible) { swipeAnimJob?.cancel(); swipeX = 0f; swipeY = 0f; swipeGone = false }
    }
    LaunchedEffect(canSwipeDismiss) {
        if (!canSwipeDismiss && (swipeX != 0f || swipeY != 0f || swipeGone)) {
            swipeAnimJob?.cancel()
            swipeGone = false
            val fromX = swipeX
            val fromY = swipeY
            androidx.compose.animation.core.animate(
                1f, 0f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f)
            ) { v, _ -> swipeX = fromX * v; swipeY = fromY * v }
        }
    }
    fun dismissIdle() {
        if (IslandActivity.MUSIC in activities) IslandSignals.dismissedMusicKey.value = trackKey
        if (IslandActivity.SERVICE in activities) IslandSignals.dismissedServiceKey.value = serviceKey
    }
    // Idle for a minute (paused music, a service reminder; not touched): fly up by itself, like a swipe
    LaunchedEffect(isIdle, visible, trackKey, serviceKey, lastInteractionMs) {
        if (!isIdle || !visible || swipeGone) return@LaunchedEffect
        delay(IDLE_AUTO_HIDE_MS)
        val density = context.resources.displayMetrics.density
        val fromY = swipeY
        androidx.compose.animation.core.animate(0f, 1f, animationSpec = tween(320, easing = FastOutSlowInEasing)) { t, _ ->
            swipeY = fromY + (-90f * density - fromY) * t
        }
        swipeGone = true
        dismissIdle()
    }

    Box(
        modifier = modifier.then(
            when {
                reserveHeight -> Modifier.size(width = 360.dp, height = 210.dp)
                reserveWidth -> Modifier.width(360.dp)
                else -> Modifier
            }
        ),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.6f, animationSpec = spring(dampingRatio = 0.7f)),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.6f)
        ) {
            // No spacedBy: the gap belongs to the bubble so it shrinks away together with it
            val density = LocalDensity.current
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .graphicsLayer {
                        translationX = swipeX
                        translationY = swipeY
                        // Fade + shrink a little with the distance, fully gone well before the window edge
                        val fadeDistance = 130.dp.toPx()
                        val travel = maxOf(kotlin.math.abs(swipeX), -swipeY * 1.8f)
                        val progress = (travel / fadeDistance).coerceIn(0f, 1f)
                        alpha = if (swipeGone) 0f else 1f - progress
                        val scale = 1f - 0.12f * progress
                        scaleX = scale
                        scaleY = scale
                    }
                    .pointerInput(canSwipeDismiss, isVoiceSwipeable) {
                        if (!canSwipeDismiss) return@pointerInput
                        val dismissDistance = with(density) { 64.dp.toPx() }
                        val flingVelocity = with(density) { 700.dp.toPx() }
                        val flyDistance = with(density) { 150.dp.toPx() }
                        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        var horizontal: Boolean? = null // axis locked after the first movement

                        fun settleBack() {
                            swipeAnimJob?.cancel()
                            swipeAnimJob = swipeScope.launch {
                                val fromX = swipeX
                                val fromY = swipeY
                                androidx.compose.animation.core.animate(
                                    1f, 0f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f)
                                ) { v, _ -> swipeX = fromX * v; swipeY = fromY * v }
                            }
                        }

                        detectDragGestures(
                            onDragStart = {
                                swipeAnimJob?.cancel()
                                tracker.resetTracking()
                                horizontal = null
                            },
                            onDragEnd = {
                                val velocity = tracker.calculateVelocity()
                                val isHorizontal = horizontal ?: true
                                val toX: Float
                                val toY: Float
                                val dismiss = if (isHorizontal) {
                                    val dir = if (swipeX + velocity.x * 0.1f >= 0f) 1f else -1f
                                    toX = dir * flyDistance
                                    toY = swipeY
                                    kotlin.math.abs(swipeX) > dismissDistance || kotlin.math.abs(velocity.x) > flingVelocity
                                } else {
                                    toX = swipeX
                                    toY = -flyDistance * 0.6f
                                    -swipeY > dismissDistance * 0.5f || -velocity.y > flingVelocity
                                }
                                if (!dismiss) {
                                    settleBack()
                                } else {
                                    swipeAnimJob?.cancel()
                                    swipeAnimJob = swipeScope.launch {
                                        val fromX = swipeX
                                        val fromY = swipeY
                                        androidx.compose.animation.core.animate(
                                            0f, 1f, animationSpec = tween(200, easing = LinearOutSlowInEasing)
                                        ) { t, _ ->
                                            swipeX = fromX + (toX - fromX) * t
                                            swipeY = fromY + (toY - fromY) * t
                                        }
                                        swipeGone = true
                                        if (isVoiceSwipeable) {
                                            if (voice.isListening) IslandSignals.onStopVoice?.invoke()
                                            else IslandSignals.onDismissVoice?.invoke()
                                        } else {
                                            dismissIdle()
                                        }
                                    }
                                }
                            },
                            onDragCancel = { settleBack() }
                        ) { change, drag ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (horizontal == null) horizontal = kotlin.math.abs(drag.x) >= kotlin.math.abs(drag.y)
                            if (horizontal == true) {
                                swipeX += drag.x
                            } else {
                                // Only upwards (down would fight the notification shade)
                                swipeY = (swipeY + drag.y).coerceAtMost(0f)
                            }
                        }
                    }
            ) {
                AnimatedContent(
                    targetState = (mainActivity ?: IslandActivity.MUSIC) to (isExpanded || isIncomingCall),
                    transitionSpec = {
                        (fadeIn(tween(200, delayMillis = 90)) togetherWith fadeOut(tween(90)))
                            .using(SizeTransform(clip = true) { _, _ ->
                                spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                            })
                    },
                    label = "islandMorph",
                    modifier = Modifier
                        .shadow(18.dp, RoundedCornerShape(cornerRadius), ambientColor = Color.Black, spotColor = Color.Black)
                        .clip(RoundedCornerShape(cornerRadius))
                        .background(islandColor)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                touch()
                                when {
                                    // Incoming call: only its Answer / Decline buttons act
                                    mainActivity == IslandActivity.CALL && isIncomingCall -> Unit
                                    // Voice: tap stops listening, or closes the result
                                    mainActivity == IslandActivity.VOICE && voice.isListening -> IslandSignals.onStopVoice?.invoke()
                                    mainActivity == IslandActivity.VOICE -> IslandSignals.onDismissVoice?.invoke()
                                    mainActivity == IslandActivity.STATUS -> {
                                        if (statusEvent?.type == DeviceStatusType.STORAGE_LOW) {
                                            id.bangsadigital.riosense.data.SystemHealth.openStorageSettings(context)
                                        }
                                        showStatus = false
                                    }
                                    else -> expandedActivity = if (isExpanded) null else primary
                                }
                            },
                            onLongClick = {
                                when (mainActivity) {
                                    IslandActivity.MUSIC -> MediaSessionBridge.openMusicApp(context)
                                    IslandActivity.NAVIGATION -> NavigationBridge.openNavigationApp(context)
                                    IslandActivity.SERVICE -> onOpenServiceReminders?.invoke()
                                    IslandActivity.CALL -> CallBridge.openCallApp(context)
                                    else -> onOpenRioSense?.invoke()
                                }
                            }
                        )
                ) { (activity, expandedFace) ->
                    when {
                        activity == IslandActivity.CALL && isIncomingCall -> IncomingCallIsland(call = call, isId = isId)
                        activity == IslandActivity.CALL && expandedFace -> ExpandedCallIsland(
                            call = call,
                            isId = isId,
                            onOpenApp = { CallBridge.openCallApp(context) }
                        )
                        activity == IslandActivity.CALL -> CompactCallIsland(call = call)
                        activity == IslandActivity.VOICE -> VoiceIsland(voice = voice, isSpeaking = voiceSpeaking, isId = isId)
                        activity == IslandActivity.STATUS -> statusEvent?.let { StatusIsland(event = it, isId = isId) }
                        activity == IslandActivity.ALERT && expandedFace -> ExpandedAlertIsland(
                            alerts = alerts,
                            isId = isId,
                            onOpenRioSense = onOpenRioSense
                        )
                        activity == IslandActivity.ALERT -> CompactAlertIsland(alerts = alerts)
                        activity == IslandActivity.NAVIGATION && expandedFace -> ExpandedNavigationIsland(
                            nav = nav,
                            isId = isId,
                            onOpenApp = { NavigationBridge.openNavigationApp(context) },
                            // Offered right when it matters: lets the island hide itself inside Maps
                            onEnableSmartHide = if (hasUsageAccess) null else {
                                { ForegroundAppTracker.openUsageAccessSettings(context) }
                            }
                        )
                        activity == IslandActivity.NAVIGATION -> CompactNavigationIsland(nav = nav)
                        activity == IslandActivity.SERVICE && expandedFace -> ExpandedServiceIsland(
                            items = dueServices,
                            maintenance = maintenance,
                            overdue = hasOverdueService,
                            isId = isId,
                            onOpenServiceReminders = onOpenServiceReminders
                        )
                        activity == IslandActivity.SERVICE -> CompactServiceIsland(
                            items = dueServices,
                            maintenance = maintenance,
                            overdue = hasOverdueService,
                            isId = isId
                        )
                        expandedFace -> ExpandedIsland(
                            state = nowPlaying,
                            onInteract = { touch() },
                            onPrev = { touch(); MediaSessionBridge.skipPrevious(context) },
                            onPlayPause = { touch(); MediaSessionBridge.togglePlayPause(context) },
                            onNext = { touch(); MediaSessionBridge.skipNext(context) },
                            onOpenApp = { MediaSessionBridge.openMusicApp(context) }
                        )
                        else -> CompactIsland(state = nowPlaying)
                    }
                }

                // Split mode: secondary activity as a small round bubble (hidden while expanded, like iPhone)
                // Width animates with the same spring as the main pill's morph, so the centered group slides
                // smoothly instead of the main pill jumping when the bubble's space is released at once.
                AnimatedVisibility(
                    visible = secondary != null && !isExpanded && !isIncomingCall && !voiceReportShown,
                    enter = fadeIn(tween(200, delayMillis = 60)) +
                        expandHorizontally(
                            expandFrom = Alignment.Start,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                        ) +
                        scaleIn(initialScale = 0.4f, animationSpec = spring(dampingRatio = 0.65f)),
                    exit = fadeOut(tween(110)) +
                        shrinkHorizontally(
                            shrinkTowards = Alignment.Start,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                        ) +
                        scaleOut(targetScale = 0.4f)
                ) {
                    Box(modifier = Modifier.padding(start = 8.dp)) {
                    val bubbleClick = {
                        touch()
                        expandedActivity = secondary
                    }
                    when (lastSecondary) {
                        IslandActivity.NAVIGATION -> NavigationBubble(nav = nav, onClick = bubbleClick)
                        IslandActivity.SERVICE -> ServiceBubble(overdue = hasOverdueService, onClick = bubbleClick)
                        IslandActivity.ALERT -> AlertBubble(onClick = bubbleClick)
                        IslandActivity.STATUS -> StatusBubble(warning = statusEvent?.isWarning == true, onClick = { showStatus = false })
                        IslandActivity.VOICE -> VoiceBubble(
                            listening = voice.isListening,
                            onClick = {
                                if (voice.isListening) IslandSignals.onStopVoice?.invoke()
                                else IslandSignals.onDismissVoice?.invoke()
                            }
                        )
                        else -> MusicBubble(state = nowPlaying, onClick = bubbleClick)
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactAlertIsland(alerts: List<IslandAlert>) {
    val blink = rememberInfiniteTransition(label = "islandAlertBlink")
    val dotAlpha by blink.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "islandAlertDot"
    )
    val first = alerts.firstOrNull()
    Row(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 150.dp, max = 260.dp)
            .padding(start = 14.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .graphicsLayer { alpha = dotAlpha }
                    .clip(CircleShape)
                    .background(ObsidianColors.CrimsonAlert)
            )
            Text(
                text = first?.text.orEmpty(),
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (alerts.size > 1) {
            Spacer(modifier = Modifier.width(9.dp))
            Text(
                text = "+${alerts.size - 1}",
                color = ObsidianColors.ChampagneAccent,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ExpandedAlertIsland(
    alerts: List<IslandAlert>,
    isId: Boolean,
    onOpenRioSense: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .width(360.dp)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text(
            text = if (isId) "Peringatan Kendaraan" else "Vehicle Alert",
            color = ObsidianColors.CrimsonAlert,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp
        )
        alerts.take(4).forEach { alert ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (alert.critical) ObsidianColors.CrimsonAlert else ObsidianColors.AmberCaution)
                )
                Text(
                    text = alert.text,
                    color = ObsidianColors.PureSilver,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (alerts.size > 4) {
            Text(
                text = if (isId) "+${alerts.size - 4} peringatan lain" else "+${alerts.size - 4} more",
                color = ObsidianColors.MutedSilver,
                fontSize = 10.5.sp
            )
        }
        if (onOpenRioSense != null) {
            Text(
                text = if (isId) "Buka RioSense" else "Open RioSense",
                color = ObsidianColors.EmeraldNominal,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.End)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onOpenRioSense() }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun ManeuverIcon(nav: NavigationState, size: Dp) {
    val icon = nav.maneuverIcon
    if (icon != null && !icon.isRecycled) {
        val image = remember(icon) { icon.asImageBitmap() }
        Image(bitmap = image, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(size))
    } else {
        TurnArrowGlyph(modifier = Modifier.size(size))
    }
}

@Composable
private fun CompactNavigationIsland(nav: NavigationState) {
    Row(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 150.dp, max = 260.dp)
            .padding(start = 10.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ManeuverIcon(nav = nav, size = 20.dp)
        if (nav.distance.isNotBlank()) {
            Text(
                text = nav.distance,
                color = ObsidianColors.PureSilver,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
        Text(
            text = nav.instruction,
            color = ObsidianColors.ChampagneAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun ExpandedNavigationIsland(
    nav: NavigationState,
    isId: Boolean,
    onOpenApp: () -> Unit,
    onEnableSmartHide: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .width(360.dp)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ManeuverIcon(nav = nav, size = 46.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (nav.distance.isNotBlank()) {
                    Text(
                        text = nav.distance,
                        color = ObsidianColors.PureSilver,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Text(
                    text = nav.instruction,
                    color = ObsidianColors.ChampagneAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = nav.eta,
                color = ObsidianColors.MutedSilver,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (onEnableSmartHide != null) {
                Text(
                    text = if (isId) "Aktifkan Smart Island" else "Enable Smart Island",
                    color = ObsidianColors.EmeraldNominal,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onEnableSmartHide() }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
            Text(
                text = if (isId) "Buka Maps" else "Open Maps",
                color = ObsidianColors.EmeraldNominal,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onOpenApp() }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

/** Split-mode bubble for navigation: the maneuver arrow. */
@Composable
private fun NavigationBubble(nav: NavigationState, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .shadow(18.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape)
            .background(IslandBlack)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        ManeuverIcon(nav = nav, size = 20.dp)
    }
}

/** Fallback maneuver glyph (generic "go ahead / turn" arrow) when the app gives no icon. */
@Composable
private fun TurnArrowGlyph(modifier: Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.13f
        drawLine(ObsidianColors.PureSilver, Offset(w * 0.35f, h * 0.92f), Offset(w * 0.35f, h * 0.45f), stroke, StrokeCap.Round)
        drawLine(ObsidianColors.PureSilver, Offset(w * 0.35f, h * 0.45f), Offset(w * 0.78f, h * 0.45f), stroke, StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.95f, h * 0.45f)
            lineTo(w * 0.66f, h * 0.22f)
            lineTo(w * 0.66f, h * 0.68f)
            close()
        }
        drawPath(head, ObsidianColors.PureSilver)
    }
}

@Composable
private fun CompactServiceIsland(
    items: List<MaintenanceItem>,
    maintenance: MaintenanceState?,
    overdue: Boolean,
    isId: Boolean
) {
    val first = items.firstOrNull()
    Row(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 150.dp, max = 260.dp)
            .padding(start = 14.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (overdue) ObsidianColors.CrimsonAlert else ObsidianColors.AmberCaution)
            )
            Text(
                text = (if (isId) "Servis: " else "Service: ") + first?.name.orEmpty(),
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (items.size > 1) {
            Spacer(modifier = Modifier.width(9.dp))
            Text(
                text = "+${items.size - 1}",
                color = ObsidianColors.ChampagneAccent,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ExpandedServiceIsland(
    items: List<MaintenanceItem>,
    maintenance: MaintenanceState?,
    overdue: Boolean,
    isId: Boolean,
    onOpenServiceReminders: (() -> Unit)?
) {
    val nowMs = System.currentTimeMillis()
    val odo = maintenance?.currentOdometerKm ?: 0
    Column(
        modifier = Modifier
            .width(360.dp)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text(
            text = if (isId) "Pengingat Servis" else "Service Reminder",
            color = if (overdue) ObsidianColors.CrimsonAlert else ObsidianColors.AmberCaution,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp
        )
        items.take(4).forEach { item ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text(
                    text = item.name,
                    color = ObsidianColors.PureSilver,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = item.quickSummary(nowMs, odo),
                    color = ObsidianColors.MutedSilver,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }
        if (items.size > 4) {
            Text(
                text = if (isId) "+${items.size - 4} lainnya" else "+${items.size - 4} more",
                color = ObsidianColors.MutedSilver,
                fontSize = 10.5.sp
            )
        }
        if (onOpenServiceReminders != null) {
            Text(
                text = if (isId) "Buka Servis" else "Open Service",
                color = ObsidianColors.EmeraldNominal,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.End)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onOpenServiceReminders() }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

/** Split-mode bubble for a service reminder: amber (due soon) or red (overdue) dot. */
@Composable
private fun ServiceBubble(overdue: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .shadow(18.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape)
            .background(IslandBlack)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(if (overdue) ObsidianColors.CrimsonAlert else ObsidianColors.AmberCaution)
        )
    }
}

/**
 * Voice command face (replaces the old bottom visualizer):
 * - Listening: cobalt mic dot + live level bars + partial transcript. Tap to stop.
 * - Result: green check (or red for errors) + title/subtitle, auto-dismissed by the controller. Tap to close.
 */
@Composable
private fun VoiceIsland(voice: VoiceUiState, isSpeaking: Boolean, isId: Boolean) {
    val card = voice.feedbackCard
    if (!voice.isListening && card != null && card.detailLines.isNotEmpty()) {
        VoiceReportCard(card = card, isSpeaking = isSpeaking)
        return
    }
    Row(
        modifier = Modifier
            .height(40.dp)
            .widthIn(min = 220.dp, max = 330.dp)
            .padding(start = 14.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (voice.isListening) {
            VoiceLevelBars(level = voice.audioLevel)
            Text(
                text = voice.partialTranscript.ifBlank { if (isId) "Mendengarkan…" else "Listening…" },
                color = if (voice.partialTranscript.isBlank()) ObsidianColors.MutedSilver else ObsidianColors.PureSilver,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        } else if (card != null) {
            ResultGlyph(isError = card.isError)
            // Tight line heights: title and subtitle read as one compact block
            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = card.title,
                    color = if (card.isError) ObsidianColors.CrimsonAlert else ObsidianColors.EmeraldNominal,
                    fontSize = 11.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (card.subtitle.isNotBlank()) {
                    Text(
                        text = card.subtitle,
                        color = ObsidianColors.PureSilver,
                        fontSize = 10.5.sp,
                        lineHeight = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isSpeaking) {
                VoiceSpeakingBars()
            }
        }
    }
}

/** Voice status report (e.g. "cek ban"): title, subtitle and the data lines, island card style. */
@Composable
private fun VoiceReportCard(
    card: id.bangsadigital.riosense.voice.VoiceFeedbackCard,
    isSpeaking: Boolean
) {
    Column(
        modifier = Modifier
            .width(360.dp)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            ResultGlyph(isError = card.isError)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = card.title,
                    color = if (card.isError) ObsidianColors.CrimsonAlert else ObsidianColors.EmeraldNominal,
                    fontSize = 11.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (card.subtitle.isNotBlank()) {
                    Text(
                        text = card.subtitle,
                        color = ObsidianColors.PureSilver,
                        fontSize = 12.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isSpeaking) {
                VoiceSpeakingBars()
            }
        }
        card.detailLines.take(5).forEach { line ->
            Text(
                text = line,
                color = ObsidianColors.ChampagneAccent,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Three subtle emerald bars indicating TTS voice reply is still speaking. */
@Composable
private fun VoiceSpeakingBars() {
    val transition = rememberInfiniteTransition(label = "voiceSpeakBars")
    val bars = listOf(320, 440, 290).mapIndexed { i, ms ->
        transition.animateFloat(
            initialValue = 0.28f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(ms, delayMillis = i * 70, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "speakBar$i"
        )
    }
    Canvas(modifier = Modifier.size(width = 14.dp, height = 14.dp)) {
        val count = 3
        val gap = size.width * 0.16f
        val barW = (size.width - gap * (count - 1)) / count
        repeat(count) { i ->
            val h = size.height * bars[i].value.coerceIn(0.25f, 1f)
            drawRoundRect(
                color = ObsidianColors.EmeraldNominal,
                topLeft = Offset(i * (barW + gap), (size.height - h) / 2f),
                size = Size(barW, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2f)
            )
        }
    }
}

/** Five cobalt bars reacting to the microphone level. */
@Composable
private fun VoiceLevelBars(level: Float) {
    val smooth by animateFloatAsState(
        targetValue = level.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "voiceLevel"
    )
    val transition = rememberInfiniteTransition(label = "voiceBars")
    val wobble = listOf(380, 520, 300, 460, 340).mapIndexed { i, ms ->
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(ms, delayMillis = i * 60, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "voiceBar$i"
        )
    }
    val shape = listOf(0.55f, 0.8f, 1f, 0.8f, 0.55f)
    Canvas(modifier = Modifier.size(width = 26.dp, height = 20.dp)) {
        val count = 5
        val gap = size.width * 0.1f
        val barW = (size.width - gap * (count - 1)) / count
        repeat(count) { i ->
            val frac = (0.18f + (0.82f * smooth * shape[i] * wobble[i].value)).coerceIn(0.18f, 1f)
            val h = size.height * frac
            drawRoundRect(
                color = ObsidianColors.CobaltAccent,
                topLeft = Offset(i * (barW + gap), (size.height - h) / 2f),
                size = Size(barW, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2f)
            )
        }
    }
}

@Composable
private fun ResultGlyph(isError: Boolean) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val color = if (isError) ObsidianColors.CrimsonAlert else ObsidianColors.EmeraldNominal
        val stroke = size.width * 0.12f
        if (isError) {
            drawLine(color, Offset(size.width * 0.25f, size.height * 0.25f), Offset(size.width * 0.75f, size.height * 0.75f), stroke, StrokeCap.Round)
            drawLine(color, Offset(size.width * 0.75f, size.height * 0.25f), Offset(size.width * 0.25f, size.height * 0.75f), stroke, StrokeCap.Round)
        } else {
            drawLine(color, Offset(size.width * 0.18f, size.height * 0.52f), Offset(size.width * 0.42f, size.height * 0.76f), stroke, StrokeCap.Round)
            drawLine(color, Offset(size.width * 0.42f, size.height * 0.76f), Offset(size.width * 0.84f, size.height * 0.26f), stroke, StrokeCap.Round)
        }
    }
}

/** Split-mode bubble for an alert pushed aside by voice: blinking red dot. */
@Composable
private fun AlertBubble(onClick: () -> Unit) {
    val blink = rememberInfiniteTransition(label = "alertBubbleBlink")
    val alpha by blink.animateFloat(
        initialValue = 1f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "alertBubbleAlpha"
    )
    Box(
        modifier = Modifier
            .size(34.dp)
            .shadow(18.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape)
            .background(IslandAlertRed)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .graphicsLayer { this.alpha = alpha }
                .clip(CircleShape)
                .background(ObsidianColors.CrimsonAlert)
        )
    }
}

/** Brief hardware status: green check (connected / synced) or amber warning (disconnected / silent sensor). */
@Composable
private fun StatusIsland(event: DeviceStatusEvent, isId: Boolean) {
    Row(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 150.dp, max = 280.dp)
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        if (event.isWarning) WarningGlyph() else ResultGlyph(isError = false)
        Text(
            text = event.text(isId),
            color = ObsidianColors.PureSilver,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WarningGlyph() {
    Canvas(modifier = Modifier.size(18.dp)) {
        val tri = Path().apply {
            moveTo(size.width * 0.5f, size.height * 0.08f)
            lineTo(size.width * 0.95f, size.height * 0.9f)
            lineTo(size.width * 0.05f, size.height * 0.9f)
            close()
        }
        drawPath(tri, ObsidianColors.AmberCaution)
        drawLine(IslandBlack, Offset(size.width * 0.5f, size.height * 0.38f), Offset(size.width * 0.5f, size.height * 0.62f), size.width * 0.1f, StrokeCap.Round)
        drawCircle(IslandBlack, radius = size.width * 0.055f, center = Offset(size.width * 0.5f, size.height * 0.76f))
    }
}

@Composable
private fun StatusBubble(warning: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .shadow(18.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape)
            .background(IslandBlack)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (warning) WarningGlyph() else ResultGlyph(isError = false)
    }
}

@Composable
private fun VoiceBubble(listening: Boolean, onClick: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "voiceBubblePulse")
    val pulseAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "voiceBubbleAlpha"
    )
    Box(
        modifier = Modifier
            .size(34.dp)
            .shadow(18.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape)
            .background(IslandBlack)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .graphicsLayer { alpha = if (listening) pulseAlpha else 1f }
                .clip(CircleShape)
                .background(if (listening) ObsidianColors.CobaltAccent else ObsidianColors.PureSilver)
        )
    }
}

@Composable
private fun CallAvatar(call: CallState, size: Dp) {
    val avatar = call.avatar
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(ObsidianColors.DarkGreyButton),
        contentAlignment = Alignment.Center
    ) {
        if (avatar != null && !avatar.isRecycled) {
            val image = remember(avatar) { avatar.asImageBitmap() }
            Image(bitmap = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            Text(
                text = call.callerName.trim().firstOrNull()?.uppercase() ?: "?",
                color = ObsidianColors.PureSilver,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/** "01:23" since the call connected, ticking every second. */
@Composable
private fun callTimerText(call: CallState): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(call.connectedAtMs) {
        while (call.connectedAtMs > 0L) {
            now = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    if (call.connectedAtMs <= 0L) return ""
    return formatMs((now - call.connectedAtMs).coerceAtLeast(0L))
}

@Composable
private fun CompactCallIsland(call: CallState) {
    val timer = callTimerText(call)
    Row(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 150.dp, max = 260.dp)
            .padding(start = 10.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PhoneGlyph(color = ObsidianColors.EmeraldNominal, modifier = Modifier.size(16.dp))
            Text(
                text = call.callerName,
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (timer.isNotEmpty()) {
            Spacer(modifier = Modifier.width(9.dp))
            Text(
                text = timer,
                color = ObsidianColors.EmeraldNominal,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun IncomingCallIsland(call: CallState, isId: Boolean) {
    Row(
        modifier = Modifier
            .width(360.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CallAvatar(call = call, size = 46.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = if (isId) "Panggilan masuk" else "Incoming call",
                color = ObsidianColors.MutedSilver,
                fontSize = 10.5.sp,
                lineHeight = 12.sp
            )
            Text(
                text = call.callerName,
                color = ObsidianColors.PureSilver,
                fontSize = 15.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (CallBridge.canDecline) {
            CallButton(color = ObsidianColors.CrimsonAlert, onClick = { CallBridge.decline() }) {
                PhoneGlyph(color = ObsidianColors.PureSilver, hangUp = true, modifier = Modifier.size(20.dp))
            }
        }
        if (CallBridge.canAnswer) {
            CallButton(color = ObsidianColors.EmeraldNominal, onClick = { CallBridge.answer() }) {
                PhoneGlyph(color = IslandBlack, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun ExpandedCallIsland(call: CallState, isId: Boolean, onOpenApp: () -> Unit) {
    val timer = callTimerText(call)
    Row(
        modifier = Modifier
            .width(360.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.clickable { onOpenApp() }) {
            CallAvatar(call = call, size = 46.dp)
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = call.callerName,
                color = ObsidianColors.PureSilver,
                fontSize = 15.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = timer.ifEmpty { if (isId) "Sedang menelepon" else "On call" },
                color = ObsidianColors.EmeraldNominal,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontFamily = if (timer.isNotEmpty()) FontFamily.Monospace else FontFamily.Default
            )
        }
        if (CallBridge.canHangUp) {
            CallButton(color = ObsidianColors.CrimsonAlert, onClick = { CallBridge.hangUp() }) {
                PhoneGlyph(color = ObsidianColors.PureSilver, hangUp = true, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun CallButton(color: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(color)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { content() }
}

/** Handset glyph; [hangUp] tilts it down (end / decline). */
@Composable
private fun PhoneGlyph(color: Color, modifier: Modifier, hangUp: Boolean = false) {
    Canvas(modifier = modifier.graphicsLayer { rotationZ = if (hangUp) 135f else 0f }) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.08f)
            quadraticBezierTo(w * 0.05f, h * 0.12f, w * 0.08f, h * 0.32f)
            quadraticBezierTo(w * 0.22f, h * 0.72f, w * 0.68f, h * 0.92f)
            quadraticBezierTo(w * 0.88f, h * 0.95f, w * 0.92f, h * 0.78f)
            lineTo(w * 0.94f, h * 0.68f)
            lineTo(w * 0.72f, h * 0.56f)
            lineTo(w * 0.60f, h * 0.68f)
            quadraticBezierTo(w * 0.40f, h * 0.58f, w * 0.32f, h * 0.40f)
            lineTo(w * 0.44f, h * 0.28f)
            lineTo(w * 0.32f, h * 0.06f)
            close()
        }
        drawPath(path, color)
    }
}

/** Split-mode secondary bubble: album art with a tiny live equalizer badge. */
@Composable
private fun MusicBubble(state: NowPlayingState, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .shadow(18.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape)
            .background(IslandBlack)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        AlbumArt(state = state, size = 26.dp, corner = 13.dp)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 2.dp, bottom = 3.dp)
                .size(12.dp)
                .clip(CircleShape)
                .background(IslandBlack),
            contentAlignment = Alignment.Center
        ) {
            EqualizerBars(isPlaying = state.isPlaying, barHeight = 7.dp)
        }
    }
}

@Composable
private fun CompactIsland(state: NowPlayingState) {
    // Art + title hug the left edge, the equalizer hugs the right edge (no dead space when the title is short)
    Row(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 150.dp, max = 260.dp)
            .padding(start = 5.dp, end = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            AlbumArt(state = state, size = 24.dp, corner = 12.dp)
            Text(
                text = state.title,
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(9.dp))
        EqualizerBars(isPlaying = state.isPlaying, barHeight = 14.dp)
    }
}

@Composable
private fun ExpandedIsland(
    state: NowPlayingState,
    onInteract: () -> Unit,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpenApp: () -> Unit
) {
    // Live progress, extrapolated from the last playback update (no polling of the session)
    var progress by remember { mutableFloatStateOf(0f) }
    var positionMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state) {
        while (true) {
            val delta = if (state.isPlaying && state.lastPositionUpdateElapsedMs > 0L) {
                ((SystemClock.elapsedRealtime() - state.lastPositionUpdateElapsedMs) * state.playbackSpeed).toLong()
            } else 0L
            positionMs = if (state.durationMs > 0L) {
                (state.positionMs + delta).coerceIn(0L, state.durationMs)
            } else 0L
            progress = if (state.durationMs > 0L) positionMs.toFloat() / state.durationMs else 0f
            if (!state.isPlaying) break
            delay(500L)
        }
    }

    Column(
        modifier = Modifier
            .width(360.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.clickable { onOpenApp() }) {
                AlbumArt(state = state, size = 54.dp, corner = 12.dp)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = state.title,
                    color = ObsidianColors.PureSilver,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.artist.isNotBlank()) {
                    Text(
                        text = state.artist,
                        color = ObsidianColors.MutedSilver,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            EqualizerBars(isPlaying = state.isPlaying, barHeight = 18.dp)
        }

        if (state.durationMs > 0L) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = formatMs(positionMs),
                    color = ObsidianColors.DimSilver,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ObsidianColors.DarkGreyButton)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(ObsidianColors.ChampagneAccent)
                    )
                }
                Text(
                    text = "-" + formatMs((state.durationMs - positionMs).coerceAtLeast(0L)),
                    color = ObsidianColors.DimSilver,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IslandControl(onClick = onPrev, size = 40.dp) { SkipGlyph(forward = false) }
            IslandControl(onClick = onPlayPause, size = 48.dp) {
                if (state.isPlaying) PauseGlyph() else PlayGlyph()
            }
            IslandControl(onClick = onNext, size = 40.dp) { SkipGlyph(forward = true) }
        }

        ObsidianVolumeSlider(
            onInteract = onInteract,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun AlbumArt(state: NowPlayingState, size: Dp, corner: Dp) {
    val art = state.albumArt
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(ObsidianColors.DarkGreyButton),
        contentAlignment = Alignment.Center
    ) {
        if (art != null && !art.isRecycled) {
            val image = remember(art) { art.asImageBitmap() }
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
            )
        } else {
            NoteGlyph(modifier = Modifier.size(size * 0.5f))
        }
    }
}

/** Four bouncing bars while playing; flat and dim while paused. */
@Composable
private fun EqualizerBars(isPlaying: Boolean, barHeight: Dp) {
    val transition = rememberInfiniteTransition(label = "islandEq")
    val phases = listOf(420, 560, 360, 500)
    val heights = phases.mapIndexed { i, ms ->
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(ms, delayMillis = i * 70, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eqBar$i"
        )
    }
    Canvas(modifier = Modifier.size(width = barHeight * 1.1f, height = barHeight)) {
        val count = 4
        val gap = size.width * 0.12f
        val barW = (size.width - gap * (count - 1)) / count
        repeat(count) { i ->
            val frac = if (isPlaying) heights[i].value else 0.22f
            val h = size.height * frac
            drawRoundRect(
                color = if (isPlaying) ObsidianColors.EmeraldNominal else ObsidianColors.DimSilver,
                topLeft = Offset(i * (barW + gap), (size.height - h) / 2f),
                size = Size(barW, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2f)
            )
        }
    }
}

@Composable
private fun IslandControl(onClick: () -> Unit, size: Dp, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.size(size * 0.46f)) { content() }
    }
}

@Composable
private fun PlayGlyph() {
    Canvas(modifier = Modifier.size(22.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.18f, size.height * 0.08f)
            lineTo(size.width * 0.92f, size.height * 0.5f)
            lineTo(size.width * 0.18f, size.height * 0.92f)
            close()
        }
        drawPath(path, ObsidianColors.PureSilver)
    }
}

@Composable
private fun PauseGlyph() {
    Canvas(modifier = Modifier.size(22.dp)) {
        val barW = size.width * 0.28f
        val r = androidx.compose.ui.geometry.CornerRadius(barW * 0.3f)
        drawRoundRect(ObsidianColors.PureSilver, Offset(size.width * 0.12f, size.height * 0.08f), Size(barW, size.height * 0.84f), r)
        drawRoundRect(ObsidianColors.PureSilver, Offset(size.width * 0.60f, size.height * 0.08f), Size(barW, size.height * 0.84f), r)
    }
}

@Composable
private fun SkipGlyph(forward: Boolean) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        fun tri(x0: Float) = Path().apply {
            if (forward) {
                moveTo(x0, h * 0.12f); lineTo(x0 + w * 0.42f, h * 0.5f); lineTo(x0, h * 0.88f)
            } else {
                moveTo(x0 + w * 0.42f, h * 0.12f); lineTo(x0, h * 0.5f); lineTo(x0 + w * 0.42f, h * 0.88f)
            }
            close()
        }
        drawPath(tri(w * 0.04f), ObsidianColors.ChampagneAccent)
        drawPath(tri(w * 0.46f), ObsidianColors.ChampagneAccent)
    }
}

@Composable
private fun NoteGlyph(modifier: Modifier) {
    Canvas(modifier = modifier) {
        val stroke = size.width * 0.1f
        drawLine(ObsidianColors.MutedSilver, Offset(size.width * 0.62f, size.height * 0.12f), Offset(size.width * 0.62f, size.height * 0.72f), stroke, StrokeCap.Round)
        drawLine(ObsidianColors.MutedSilver, Offset(size.width * 0.62f, size.height * 0.12f), Offset(size.width * 0.9f, size.height * 0.24f), stroke, StrokeCap.Round)
        drawCircle(ObsidianColors.MutedSilver, radius = size.width * 0.17f, center = Offset(size.width * 0.44f, size.height * 0.74f))
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = ms / 1000
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}
