package id.bangsadigital.riosense.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

enum class AppTourTarget {
    CONTROLS_BTN,
    SERVICE_ODO_ROW,
    SETTINGS_DOCK,
    HOME_VOICE_AREA,
    WIDGETS_ACTIONS,
    APPS_ACTIONS
}

enum class AppTourStep(val target: AppTourTarget?) {
    WELCOME(null),
    CONTROLS_MENU(AppTourTarget.CONTROLS_BTN),
    SERVICE_ODO(AppTourTarget.SERVICE_ODO_ROW),
    SETTINGS_DOCK(AppTourTarget.SETTINGS_DOCK),
    HOME_VOICE(AppTourTarget.HOME_VOICE_AREA),
    WIDGETS_PAGE(AppTourTarget.WIDGETS_ACTIONS),
    APPS_PAGE(AppTourTarget.APPS_ACTIONS),
    LAUNCHER_SETUP(null)
}

/**
 * Tracks real screen-space bounding boxes of UI controls highlighted during the onboarding tour.
 */
class AppTourRegistry {
    var rootCoords by mutableStateOf<LayoutCoordinates?>(null)
    var activeStep by mutableStateOf<AppTourStep?>(null)
    private val targetTokens = mutableMapOf<AppTourTarget, Any>()
    private val targetCoords = mutableStateMapOf<AppTourTarget, LayoutCoordinates>()
    val targets = mutableStateMapOf<AppTourTarget, Rect>()

    fun register(target: AppTourTarget, token: Any, coords: LayoutCoordinates) {
        targetTokens[target] = token
        targetCoords[target] = coords
        refreshTarget(target)
    }

    fun refreshTarget(target: AppTourTarget) {
        val root = rootCoords ?: return
        val coords = targetCoords[target] ?: return
        if (!root.isAttached || !coords.isAttached) {
            targets.remove(target)
            return
        }
        val box = runCatching { root.localBoundingBoxOf(coords, clipBounds = true) }.getOrNull()
        if (box == null || box.width <= 1f || box.height <= 1f) {
            targets.remove(target)
            return
        }
        val prev = targets[target]
        if (prev == null ||
            abs(prev.left - box.left) > 0.5f ||
            abs(prev.top - box.top) > 0.5f ||
            abs(prev.right - box.right) > 0.5f ||
            abs(prev.bottom - box.bottom) > 0.5f
        ) {
            targets[target] = box
        }
    }

    fun unregister(target: AppTourTarget, token: Any) {
        if (targetTokens[target] === token) {
            targetTokens.remove(target)
            targetCoords.remove(target)
            targets.remove(target)
        }
    }
}

val LocalAppTourRegistry = compositionLocalOf<AppTourRegistry?> { null }

@Composable
fun Modifier.tourTarget(target: AppTourTarget): Modifier {
    val registry = LocalAppTourRegistry.current ?: return this
    val token = remember(target) { Any() }
    DisposableEffect(registry, target, token) {
        onDispose {
            registry.unregister(target, token)
        }
    }
    return this.onGloballyPositioned { coords ->
        registry.register(target, token, coords)
    }
}

private data class TourStepCopy(
    val title: String,
    val description: String
)

private fun tourCopyFor(step: AppTourStep, isId: Boolean): TourStepCopy {
    return when (step) {
        AppTourStep.WELCOME -> TourStepCopy(
            title = if (isId) "Selamat Datang di RioSense" else "Welcome to RioSense",
            description = if (isId) {
                "Kenali 6 pengaturan utama dalam 20 detik agar dashboard, odometer, dan dock siap dipakai berkendara."
            } else {
                "Walk through 6 quick essentials in 20 seconds so your dashboard, odometer, and dock are road-ready."
            }
        )

        AppTourStep.CONTROLS_MENU -> TourStepCopy(
            title = if (isId) "Pusat Controls" else "Controls Hub",
            description = if (isId) {
                "Ketuk ikon ini untuk membuka pengingat Servis, Trip History, log OBD-II, dan seluruh pengaturan RioSense."
            } else {
                "Tap here anytime to open Service reminders, Trip History, OBD-II logs, and all RioSense settings."
            }
        )

        AppTourStep.SERVICE_ODO -> TourStepCopy(
            title = if (isId) "Sinkronisasi Odometer" else "Sync Odometer",
            description = if (isId) {
                "Isi odometer awal secara manual jika belum memakai OBD-II agar tracking GPS dan pengingat servis langsung aktif."
            } else {
                "Enter your starting odometer manually if OBD-II isn't connected yet so GPS tracking and service reminders activate."
            }
        )

        AppTourStep.SETTINGS_DOCK -> TourStepCopy(
            title = if (isId) "Pengaturan Dock & Launcher" else "Dock & Launcher Setup",
            description = if (isId) {
                "Aktifkan izin Overlay agar Dock melayang di atas Maps/Spotify, atur ukuran & posisi Dock, atau jadikan RioSense Launcher utama."
            } else {
                "Enable Overlay permission for a floating Dock over Maps/Spotify, adjust Dock size & position, or set RioSense as your Launcher."
            }
        )

        AppTourStep.HOME_VOICE -> TourStepCopy(
            title = if (isId) "Perintah Suara" else "Voice Command",
            description = if (isId) {
                "Ketuk ikon mikrofon ini untuk mengontrol RioSense dengan perintah suara saat berkendara. Gaya tombol mic juga bisa diubah ke mode Floating di Settings."
            } else {
                "Tap this microphone icon to control RioSense hands-free while driving. You can also switch the mic button to Floating style in Settings."
            }
        )

        AppTourStep.WIDGETS_PAGE -> TourStepCopy(
            title = if (isId) "Halaman Widgets" else "Widgets Page",
            description = if (isId) {
                "Geser ke kiri dari Home untuk Widget. Ketuk + untuk menambah widget, atau tahan lama widget untuk geser & ubah ukuran."
            } else {
                "Swipe left from Home for Widgets. Tap + to add widgets, or long-press a widget to move & resize across pages."
            }
        )

        AppTourStep.APPS_PAGE -> TourStepCopy(
            title = if (isId) "All Apps & Pin ke Dock" else "All Apps & Pin to Dock",
            description = if (isId) {
                "Geser ke kanan dari Home untuk semua aplikasi. Gunakan cari cepat di atas, atau tahan lama ikon untuk membuat folder & pin ke Dock."
            } else {
                "Swipe right from Home for all apps. Use quick search above, or long-press an app icon to make folders & pin to the Dock."
            }
        )

        AppTourStep.LAUNCHER_SETUP -> TourStepCopy(
            title = if (isId) "Jadikan Launcher Utama" else "Set as Default Launcher",
            description = if (isId) {
                "Agar RioSense otomatis tampil setiap head unit menyala, jadikan sebagai launcher utama. Pada dialog sistem pilih RioSense lalu \"Selalu\". Bisa diubah lagi kapan saja di Settings."
            } else {
                "Make RioSense open automatically every time the head unit boots by setting it as the default launcher. On the system dialog choose RioSense then \"Always\". You can change this anytime in Settings."
            }
        )
    }
}

@Composable
fun AppTourOverlay(
    activeStep: AppTourStep,
    registry: AppTourRegistry,
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    onOpenHomeLauncherSettings: () -> Unit = {},
    isDefaultLauncher: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isId = currentLanguage == AppLanguage.ID
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        val screenWPx = with(density) { maxWidth.toPx() }
        val screenHPx = with(density) { maxHeight.toPx() }
        var showLauncherConfirm by remember(activeStep) { mutableStateOf(false) }

        val isLauncherStep = activeStep == AppTourStep.LAUNCHER_SETUP
        if (activeStep == AppTourStep.WELCOME || isLauncherStep) {
            val copy = tourCopyFor(activeStep, isId)
            val cardShape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .widthIn(max = 410.dp)
                        .fillMaxWidth()
                        .shadow(28.dp, cardShape, ambientColor = Color.Black, spotColor = Color.Black)
                        .clip(cardShape)
                        .background(Color(0xF711141C))
                        .border(1.dp, ObsidianColors.ObsidianBorder, cardShape)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = copy.title,
                        color = ObsidianColors.PureSilver,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Text(
                        text = copy.description,
                        color = ObsidianColors.MutedSilver,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )

                    if (isLauncherStep && isDefaultLauncher) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianColors.EmeraldNominal)
                            )
                            Text(
                                text = if (isId) {
                                    "RioSense sudah menjadi launcher utama"
                                } else {
                                    "RioSense is already your default launcher"
                                },
                                color = ObsidianColors.EmeraldNominal,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(ObsidianColors.ObsidianHairline)
                    )

                    if (!isLauncherStep) {
                        // Inline flat language row matching Controls -> Settings style
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isId) "Bahasa" else "Language",
                                color = ObsidianColors.MutedSilver,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0A0C10))
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AppLanguage.entries.forEach { lang ->
                                    val selected = currentLanguage == lang
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (selected) Color(0xFF212836) else Color.Transparent)
                                            .clickable { onLanguageChange(lang) }
                                            .padding(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = lang.displayName,
                                            color = if (selected) ObsidianColors.PureSilver else ObsidianColors.DimSilver,
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { if (isLauncherStep) onFinish() else onSkip() }
                                .padding(horizontal = 8.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = when {
                                    isLauncherStep && isId -> "Nanti saja"
                                    isLauncherStep -> "Not now"
                                    isId -> "Lewati"
                                    else -> "Skip"
                                },
                                color = ObsidianColors.DimSilver,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ObsidianColors.PureSilver)
                                .clickable {
                                    when {
                                        isLauncherStep && isDefaultLauncher -> onFinish()
                                        isLauncherStep -> showLauncherConfirm = true
                                        else -> onNext()
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = when {
                                    isLauncherStep && isDefaultLauncher && isId -> "Selesai"
                                    isLauncherStep && isDefaultLauncher -> "Done"
                                    isLauncherStep && isId -> "Jadikan Launcher"
                                    isLauncherStep -> "Set Launcher"
                                    isId -> "Mulai"
                                    else -> "Start"
                                },
                                color = ObsidianColors.DeepObsidian,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (showLauncherConfirm && isLauncherStep) {
                    val confirmShape = RoundedCornerShape(16.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {},
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(24.dp)
                                .widthIn(max = 320.dp)
                                .fillMaxWidth()
                                .shadow(28.dp, confirmShape, ambientColor = Color.Black, spotColor = Color.Black)
                                .clip(confirmShape)
                                .background(Color(0xF711141C))
                                .border(1.dp, ObsidianColors.ObsidianBorder, confirmShape)
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (isId) "Jadikan Launcher Utama?" else "Set as Default Launcher?",
                                color = ObsidianColors.PureSilver,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isId) {
                                    "RioSense akan membuka pengaturan sistem. Pilih RioSense lalu \"Selalu\" agar otomatis tampil setiap head unit menyala."
                                } else {
                                    "RioSense will open the system settings. Choose RioSense then \"Always\" so it opens automatically whenever the head unit boots."
                                },
                                color = ObsidianColors.MutedSilver,
                                fontSize = 11.sp,
                                lineHeight = 15.5.sp
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showLauncherConfirm = false }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = if (isId) "Tolak" else "Deny",
                                        color = ObsidianColors.MutedSilver,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(ObsidianColors.PureSilver)
                                        .clickable {
                                            showLauncherConfirm = false
                                            onOpenHomeLauncherSettings()
                                            onFinish()
                                        }
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = if (isId) "Izinkan" else "Allow",
                                        color = ObsidianColors.DeepObsidian,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
            return@BoxWithConstraints
        }

        LaunchedEffect(activeStep) {
            val target = activeStep.target ?: return@LaunchedEffect
            while (true) {
                registry.refreshTarget(target)
                delay(24L)
            }
        }

        val spotlightSteps = AppTourStep.entries.filter {
            it != AppTourStep.WELCOME && it != AppTourStep.LAUNCHER_SETUP
        }
        val stepIndex = (spotlightSteps.indexOf(activeStep).coerceAtLeast(0)) + 1
        val totalSteps = spotlightSteps.size

        val compactPadPx = with(density) { 8.dp.toPx() }
        val largePadPx = with(density) { 4.dp.toPx() }
        val largeWidthThresholdPx = with(density) { 200.dp.toPx() }
        val largeHeightThresholdPx = with(density) { 120.dp.toPx() }
        val rawTargetRect = activeStep.target?.let { registry.targets[it] }
        val paddedRect = rawTargetRect?.let { rect ->
            val padPx = if (rect.width > largeWidthThresholdPx || rect.height > largeHeightThresholdPx) {
                largePadPx
            } else {
                compactPadPx
            }
            Rect(
                left = (rect.left - padPx).coerceIn(0f, screenWPx),
                top = (rect.top - padPx).coerceIn(0f, screenHPx),
                right = (rect.right + padPx).coerceIn(0f, screenWPx),
                bottom = (rect.bottom + padPx).coerceIn(0f, screenHPx)
            )
        }?.takeIf { it.width > 4f && it.height > 4f }

        var lastValidRect by remember { mutableStateOf<Rect?>(null) }
        LaunchedEffect(paddedRect) {
            if (paddedRect != null) {
                lastValidRect = paddedRect
            }
        }

        val spotlightAlpha by animateFloatAsState(
            targetValue = if (paddedRect != null) 1f else 0f,
            animationSpec = tween(durationMillis = 200),
            label = "tourSpotlightAlpha"
        )

        val fallbackRect = remember(screenWPx, screenHPx) {
            Rect(screenWPx * 0.45f, screenHPx * 0.45f, screenWPx * 0.55f, screenHPx * 0.55f)
        }
        val activeBounds = paddedRect ?: lastValidRect ?: fallbackRect
        val boundsSpring = spring<Float>(stiffness = 340f, dampingRatio = 0.86f)
        val animLeft by animateFloatAsState(activeBounds.left, boundsSpring, label = "spotLeft")
        val animTop by animateFloatAsState(activeBounds.top, boundsSpring, label = "spotTop")
        val animRight by animateFloatAsState(activeBounds.right, boundsSpring, label = "spotRight")
        val animBottom by animateFloatAsState(activeBounds.bottom, boundsSpring, label = "spotBottom")

        val pulseTransition = rememberInfiniteTransition(label = "tourPulse")
        val pulseAlpha by pulseTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 0.82f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200),
                repeatMode = RepeatMode.Reverse
            ),
            label = "tourPulseAlpha"
        )

        // Full-screen dimmed backdrop with transparent rounded cutout and single crisp hairline rim
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.78f))

            if (spotlightAlpha > 0.02f && animRight > animLeft + 4f && animBottom > animTop + 4f) {
                val cornerPx = 12.dp.toPx()
                val holeTopLeft = Offset(animLeft, animTop)
                val holeSize = Size(animRight - animLeft, animBottom - animTop)
                val radius = CornerRadius(cornerPx, cornerPx)

                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = holeTopLeft,
                    size = holeSize,
                    cornerRadius = radius,
                    blendMode = BlendMode.Clear
                )
                drawRoundRect(
                    color = ObsidianColors.ChampagneAccent.copy(alpha = spotlightAlpha * pulseAlpha),
                    topLeft = holeTopLeft,
                    size = holeSize,
                    cornerRadius = radius,
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }
        }

        // Compute non-overlapping tooltip card coordinates in screen space
        val cardWidthDp = (maxWidth * 0.35f).coerceIn(220.dp, 296.dp)
        val cardWPx = with(density) { cardWidthDp.toPx() }
        val estCardHPx = with(density) { 180.dp.toPx() }
        val marginPx = with(density) { 16.dp.toPx() }
        val gapPx = with(density) { 14.dp.toPx() }
        val tallPanelThresholdPx = with(density) { 200.dp.toPx() }
        val maxCardX = (screenWPx - cardWPx - marginPx).coerceAtLeast(marginPx)
        val maxCardY = (screenHPx - estCardHPx - marginPx).coerceAtLeast(marginPx)

        val targetOffset = remember(paddedRect, screenWPx, screenHPx, cardWPx) {
            if (paddedRect == null) {
                IntOffset(
                    ((screenWPx - cardWPx) * 0.5f).coerceIn(marginPx, maxCardX).roundToInt(),
                    ((screenHPx - estCardHPx) * 0.5f).coerceIn(marginPx, maxCardY).roundToInt()
                )
            } else {
                val spaceLeft = paddedRect.left - marginPx
                val spaceRight = screenWPx - paddedRect.right - marginPx
                val spaceBottom = screenHPx - paddedRect.bottom - marginPx
                val spaceTop = paddedRect.top - marginPx
                val sideAlignY = if (paddedRect.height > tallPanelThresholdPx) {
                    ((screenHPx - estCardHPx) * 0.5f).coerceIn(marginPx, maxCardY)
                } else {
                    ((paddedRect.top + paddedRect.bottom) * 0.5f - estCardHPx * 0.5f)
                        .coerceIn(marginPx, maxCardY)
                }
                val centerX = ((paddedRect.left + paddedRect.right) * 0.5f - cardWPx * 0.5f)
                    .coerceIn(marginPx, maxCardX)

                when {
                    paddedRect.center.x > screenWPx * 0.40f && spaceLeft >= cardWPx + gapPx -> {
                        IntOffset(
                            (paddedRect.left - cardWPx - gapPx).coerceIn(marginPx, maxCardX).roundToInt(),
                            sideAlignY.roundToInt()
                        )
                    }

                    paddedRect.center.x <= screenWPx * 0.58f && spaceRight >= cardWPx + gapPx -> {
                        IntOffset(
                            (paddedRect.right + gapPx).coerceIn(marginPx, maxCardX).roundToInt(),
                            sideAlignY.roundToInt()
                        )
                    }

                    spaceBottom >= estCardHPx + gapPx -> {
                        IntOffset(
                            centerX.roundToInt(),
                            (paddedRect.bottom + gapPx).coerceIn(marginPx, maxCardY).roundToInt()
                        )
                    }

                    spaceTop >= estCardHPx + gapPx -> {
                        IntOffset(
                            centerX.roundToInt(),
                            (paddedRect.top - estCardHPx - gapPx).coerceIn(marginPx, maxCardY).roundToInt()
                        )
                    }

                    spaceLeft >= cardWPx + gapPx -> {
                        IntOffset(
                            (paddedRect.left - cardWPx - gapPx).coerceIn(marginPx, maxCardX).roundToInt(),
                            sideAlignY.roundToInt()
                        )
                    }

                    spaceRight >= cardWPx + gapPx -> {
                        IntOffset(
                            (paddedRect.right + gapPx).coerceIn(marginPx, maxCardX).roundToInt(),
                            sideAlignY.roundToInt()
                        )
                    }

                    else -> {
                        IntOffset(
                            ((screenWPx - cardWPx) * 0.5f).coerceIn(marginPx, maxCardX).roundToInt(),
                            ((screenHPx - estCardHPx) * 0.5f).coerceIn(marginPx, maxCardY).roundToInt()
                        )
                    }
                }
            }
        }

        val animatedCardOffset by animateIntOffsetAsState(
            targetValue = targetOffset,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
            label = "tourCardOffset"
        )

        val tooltipShape = RoundedCornerShape(16.dp)
        Column(
            modifier = Modifier
                .offset { animatedCardOffset }
                .width(cardWidthDp)
                .shadow(24.dp, tooltipShape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(tooltipShape)
                .background(Color(0xF711141C))
                .border(1.dp, ObsidianColors.ObsidianBorder, tooltipShape)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Minimalist step counter + thin hairline segment bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$stepIndex / $totalSteps",
                    color = ObsidianColors.DimSilver,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    spotlightSteps.forEachIndexed { idx, _ ->
                        val activeOrDone = idx < stepIndex
                        Box(
                            modifier = Modifier
                                .width(14.dp)
                                .height(2.dp)
                                .background(
                                    if (activeOrDone) ObsidianColors.PureSilver
                                    else ObsidianColors.ObsidianBorder
                                )
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = activeStep,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "tourStepCopy"
            ) { step ->
                val copy = tourCopyFor(step, isId)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = copy.title,
                        color = ObsidianColors.PureSilver,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = copy.description,
                        color = ObsidianColors.MutedSilver,
                        fontSize = 11.sp,
                        lineHeight = 15.5.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .clickable { onSkip() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isId) "Lewati" else "Skip",
                        color = ObsidianColors.DimSilver,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF181B22))
                            .clickable { onBack() }
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = if (isId) "Kembali" else "Back",
                            color = ObsidianColors.MutedSilver,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianColors.PureSilver)
                            .clickable { onNext() }
                            .padding(horizontal = 13.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = if (isId) "Lanjut" else "Next",
                            color = ObsidianColors.DeepObsidian,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
