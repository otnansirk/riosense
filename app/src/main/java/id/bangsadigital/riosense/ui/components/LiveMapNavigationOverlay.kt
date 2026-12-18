package id.bangsadigital.riosense.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import id.bangsadigital.riosense.data.LiveMapNavState
import id.bangsadigital.riosense.data.LiveMapNavigationEngine
import id.bangsadigital.riosense.data.NavLatLng
import id.bangsadigital.riosense.data.NavManeuverType
import id.bangsadigital.riosense.data.NavPlaceDetails
import id.bangsadigital.riosense.data.NavRoutePreview
import id.bangsadigital.riosense.data.NavSearchPlace
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val PREVIEW_ROUTE_SOURCE_ID = "riosense-preview-route-source"
private const val PREVIEW_ROUTE_CASING_LAYER_ID = "riosense-preview-route-casing-layer"
private const val PREVIEW_ROUTE_LINE_LAYER_ID = "riosense-preview-route-line-layer"
private const val PREVIEW_ORIGIN_SOURCE_ID = "riosense-preview-origin-source"
private const val PREVIEW_ORIGIN_LAYER_ID = "riosense-preview-origin-layer"
private const val PREVIEW_IDLE_SOURCE_ID = "riosense-preview-idle-source"
private const val PREVIEW_IDLE_LAYER_ID = "riosense-preview-idle-layer"
private const val PREVIEW_SELECTED_SOURCE_ID = "riosense-preview-selected-source"
private const val PREVIEW_SELECTED_LAYER_ID = "riosense-preview-selected-layer"

private const val PREVIEW_ICON_ORIGIN = "riosense-preview-origin-icon"
private const val PREVIEW_ICON_IDLE = "riosense-preview-idle-icon"
private const val PREVIEW_ICON_SELECTED = "riosense-preview-selected-icon"
private val ROUTE_BLUE = Color(0xFF38BDF8)
private const val NAV_RECENT_PREFS = "riosense_persistent_state"
private const val NAV_RECENT_PLACES_KEY = "nav_recent_places_json"

private fun loadRecentNavPlaces(context: Context): List<NavSearchPlace> {
    val raw = context.applicationContext
        .getSharedPreferences(NAV_RECENT_PREFS, Context.MODE_PRIVATE)
        .getString(NAV_RECENT_PLACES_KEY, null)
        ?.takeIf { it.isNotBlank() } ?: return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        val list = ArrayList<NavSearchPlace>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            if (name.isBlank()) continue
            list.add(
                NavSearchPlace(
                    name = name,
                    subtitle = obj.optString("subtitle").trim(),
                    lat = obj.optDouble("lat"),
                    lng = obj.optDouble("lng"),
                    distanceMeters = obj.optInt("distanceMeters", -1).takeIf { it >= 0 },
                    osmType = obj.optString("osmType").trim().takeIf { it.isNotBlank() },
                    osmId = obj.optLong("osmId", -1L).takeIf { it > 0L },
                    category = obj.optString("category").trim().takeIf { it.isNotBlank() }
                )
            )
        }
        list
    }.getOrDefault(emptyList())
}

private fun saveRecentNavPlace(context: Context, place: NavSearchPlace): List<NavSearchPlace> {
    val existing = loadRecentNavPlaces(context).filterNot {
        it.name.equals(place.name, ignoreCase = true) &&
            abs(it.lat - place.lat) < 0.0008 &&
            abs(it.lng - place.lng) < 0.0008
    }
    val updated = (listOf(place) + existing).take(5)
    runCatching {
        val arr = JSONArray()
        updated.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("name", p.name)
                    put("subtitle", p.subtitle)
                    put("lat", p.lat)
                    put("lng", p.lng)
                    if (p.distanceMeters != null) put("distanceMeters", p.distanceMeters)
                    if (p.osmType != null) put("osmType", p.osmType)
                    if (p.osmId != null) put("osmId", p.osmId)
                    if (p.category != null) put("category", p.category)
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(NAV_RECENT_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(NAV_RECENT_PLACES_KEY, arr.toString())
            .apply()
    }
    return updated
}

private fun createOriginCarPinBitmap(): Bitmap {
    val size = 44
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val cx = size * 0.5f
    val cy = size * 0.5f
    val radius = size * 0.34f

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(120, 0, 0, 0)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy + 1f, radius + 3f, haloPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(245, 22, 27, 38)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, radius, fillPaint)

    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#CBD5E1")
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
    }
    canvas.drawCircle(cx, cy, radius - 1.2f, rimPaint)

    val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#E6ECF5")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, radius * 0.36f, innerPaint)
    return bmp
}

private fun createBlueTeardropPinBitmap(
    sizeW: Int,
    sizeH: Int,
    cx: Float,
    cy: Float,
    radius: Float,
    tipY: Float,
    withOuterGlow: Boolean,
    topColorHex: String,
    rimColorHex: String,
    innerCircleRadius: Float,
    centerDotRadius: Float,
    centerDotHex: String
): Bitmap {
    val bmp = Bitmap.createBitmap(sizeW, sizeH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val angleRad = Math.toRadians(34.0)
    val cosA = cos(angleRad).toFloat()
    val sinA = sin(angleRad).toFloat()
    val rx = cx + radius * cosA
    val ry = cy + radius * sinA
    val lx = cx - radius * cosA
    val ly = ry
    val t = radius * 0.55f

    val teardrop = AndroidPath().apply {
        arcTo(RectF(cx - radius, cy - radius, cx + radius, cy + radius), 34f, -248f, true)
        cubicTo(lx + t * sinA, ly + t * cosA, cx - radius * 0.22f, tipY - radius * 0.35f, cx, tipY)
        cubicTo(cx + radius * 0.22f, tipY - radius * 0.35f, rx - t * sinA, ry + t * cosA, rx, ry)
        close()
    }

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(145, 0, 0, 0)
        style = Paint.Style.FILL
    }
    canvas.drawOval(
        RectF(cx - radius * 0.45f, tipY - 2f, cx + radius * 0.45f, tipY + 4.5f),
        shadowPaint
    )

    if (withOuterGlow) {
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb(115, 56, 189, 248)
            style = Paint.Style.STROKE
            strokeWidth = 8f
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(teardrop, glowPaint)
    }

    val casingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#06070A")
        style = Paint.Style.STROKE
        strokeWidth = 3.8f
        strokeJoin = Paint.Join.ROUND
    }
    canvas.drawPath(teardrop, casingPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(
            cx,
            cy - radius,
            cx,
            tipY,
            intArrayOf(
                AndroidColor.parseColor(topColorHex),
                AndroidColor.parseColor("#38BDF8"),
                AndroidColor.parseColor("#0284C7")
            ),
            floatArrayOf(0.0f, 0.52f, 1.0f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawPath(teardrop, fillPaint)

    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor(rimColorHex)
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    canvas.drawPath(teardrop, rimPaint)

    val innerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#0F131B")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, innerCircleRadius, innerBgPaint)

    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor(centerDotHex)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, centerDotRadius, dotPaint)
    return bmp
}

private fun createCandidatePinBitmap(): Bitmap = createBlueTeardropPinBitmap(
    sizeW = 64,
    sizeH = 82,
    cx = 32f,
    cy = 28f,
    radius = 22f,
    tipY = 74f,
    withOuterGlow = false,
    topColorHex = "#7DD3FC",
    rimColorHex = "#BAE6FD",
    innerCircleRadius = 8.5f,
    centerDotRadius = 3.2f,
    centerDotHex = "#E0F2FE"
)

private fun createSelectedPinBitmap(): Bitmap = createBlueTeardropPinBitmap(
    sizeW = 78,
    sizeH = 100,
    cx = 39f,
    cy = 34f,
    radius = 27f,
    tipY = 91f,
    withOuterGlow = true,
    topColorHex = "#E0F2FE",
    rimColorHex = "#E0F2FE",
    innerCircleRadius = 12f,
    centerDotRadius = 5f,
    centerDotHex = "#F0F9FF"
)

private fun buildCandidatePinsGeoJson(
    results: List<NavSearchPlace>,
    selectedPlace: NavSearchPlace?
): FeatureCollection {
    if (results.isEmpty()) return FeatureCollection.fromFeatures(emptyArray())
    val features = results.mapIndexedNotNull { index, place ->
        val isSelected = selectedPlace != null &&
            place.name == selectedPlace.name &&
            place.lat == selectedPlace.lat &&
            place.lng == selectedPlace.lng
        if (isSelected) return@mapIndexedNotNull null
        Feature.fromGeometry(Point.fromLngLat(place.lng, place.lat)).apply {
            addStringProperty("index", index.toString())
            addStringProperty("label", place.name.take(20))
        }
    }
    return FeatureCollection.fromFeatures(features)
}

/**
 * Borderless monochrome Obsidian Live Map navigation HUD & bottom search trigger.
 * Placed cleanly above the center stage so taps work without interfering with car gestures.
 */
@Composable
fun BoxScope.LiveMapNavigationHudOverlay(
    navState: LiveMapNavState,
    isIdLang: Boolean,
    isSimulatorMode: Boolean,
    isSimPlaying: Boolean,
    onOpenSearch: () -> Unit,
    onStopNavigation: () -> Unit,
    onToggleSimDrive: () -> Unit,
    onOpenExternalMaps: () -> Unit,
    modifier: Modifier = Modifier,
    navIsIdLang: Boolean = isIdLang,
    hasLocationPermission: Boolean = true,
    onRequestLocationPermission: () -> Unit = {},
    speedKmh: Int = 0,
    isExpanded: Boolean = false,
    isUserExploring: Boolean = false,
    onToggleExpandMap: () -> Unit = {},
    onZoomIn: () -> Unit = {},
    onZoomOut: () -> Unit = {},
    onRecenter: () -> Unit = {}
) {
    if (!hasLocationPermission && !isSimulatorMode && !navState.isLoading && !navState.active) {
        Row(
            modifier = modifier
                .align(Alignment.TopCenter)
                .padding(top = 50.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.92f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onRequestLocationPermission
                )
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GpsTargetVectorIcon(
                tint = ObsidianColors.ChampagneAccent,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (isIdLang) "Izin lokasi GPS belum aktif" else "GPS location permission off",
                color = ObsidianColors.PureSilver,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(
                text = if (isIdLang) "Izinkan" else "Allow",
                color = ObsidianColors.ChampagneAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }

    when {
        navState.isLoading -> {
            Box(
                modifier = modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.90f))
                    .padding(start = 11.dp, end = 11.dp, top = 5.dp, bottom = 5.dp)
            ) {
                Text(
                    text = if (navIsIdLang) {
                        "Menghitung rute ke ${navState.destinationName}..."
                    } else {
                        "Calculating route to ${navState.destinationName}..."
                    },
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        navState.active -> {
            val activeStep = navState.steps.getOrNull(navState.currentStepIndex)
            val maneuver = if (navState.arrived) NavManeuverType.ARRIVE else (activeStep?.maneuver ?: NavManeuverType.STRAIGHT)
            val primaryDistText = if (navState.arrived) {
                if (navIsIdLang) "Sampai" else "Arrived"
            } else {
                LiveMapNavigationEngine.formatDistance(navState.nextTurnDistanceMeters, navIsIdLang)
            }
            val instructionText = when {
                navState.offRouteRerouting -> if (navIsIdLang) "Mencari ulang rute..." else "Rerouting..."
                navState.arrived -> if (navIsIdLang) "Anda telah tiba di tujuan" else "You have arrived"
                activeStep != null -> if (navIsIdLang) activeStep.instructionId else activeStep.instructionEn
                else -> navState.destinationName
            }
            val summaryText = if (navState.arrived) {
                navState.destinationName
            } else {
                val eta = LiveMapNavigationEngine.formatEta(navState.remainingDurationSec, navIsIdLang)
                val remDist = LiveMapNavigationEngine.formatDistance(navState.remainingDistanceMeters, navIsIdLang)
                "$eta · $remDist · ${navState.destinationName}"
            }

            val (maneuverBgTarget, maneuverTintTarget) = when (maneuver) {
                NavManeuverType.RIGHT,
                NavManeuverType.SLIGHT_RIGHT,
                NavManeuverType.SHARP_RIGHT -> Color(0xFF152B23) to Color(0xFFD6EFE3)
                NavManeuverType.LEFT,
                NavManeuverType.SLIGHT_LEFT,
                NavManeuverType.SHARP_LEFT -> Color(0xFF2E171B) to Color(0xFFF3D4D8)
                else -> ObsidianColors.DarkGreyButton to ObsidianColors.PureSilver
            }
            val maneuverBg by animateColorAsState(
                targetValue = maneuverBgTarget,
                animationSpec = tween(220),
                label = "navManeuverBg"
            )
            val maneuverTint by animateColorAsState(
                targetValue = maneuverTintTarget,
                animationSpec = tween(220),
                label = "navManeuverTint"
            )

            Row(
                modifier = modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp, start = 16.dp, end = 16.dp)
                    .fillMaxWidth(0.49f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.92f))
                    .padding(start = 9.dp, end = 7.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(maneuverBg),
                    contentAlignment = Alignment.Center
                ) {
                    NavManeuverVectorIcon(
                        maneuver = maneuver,
                        tint = maneuverTint,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = primaryDistText,
                            color = ObsidianColors.PureSilver,
                            fontSize = 13.5.sp,
                            lineHeight = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = instructionText,
                            color = ObsidianColors.ChampagneAccent,
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Text(
                        text = summaryText,
                        color = ObsidianColors.MutedSilver,
                        fontSize = 9.6.sp,
                        lineHeight = 11.5.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isSimulatorMode && !navState.arrived) {
                    HudIconActionBox(onClick = onToggleSimDrive, boxSize = 28.dp) {
                        SimPlayPauseVectorIcon(
                            isPlaying = isSimPlaying,
                            tint = ObsidianColors.PureSilver,
                            modifier = Modifier.size(11.5.dp)
                        )
                    }
                }

                HudIconActionBox(onClick = onToggleExpandMap, boxSize = 28.dp) {
                    if (isExpanded) {
                        CollapseMapVectorIcon(
                            tint = ObsidianColors.PureSilver,
                            modifier = Modifier.size(12.dp)
                        )
                    } else {
                        ExpandMapVectorIcon(
                            tint = ObsidianColors.PureSilver,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }

                HudIconActionBox(onClick = onOpenExternalMaps, boxSize = 28.dp) {
                    ExternalMapsVectorIcon(
                        tint = ObsidianColors.ChampagneAccent,
                        modifier = Modifier.size(12.5.dp)
                    )
                }

                HudIconActionBox(onClick = onStopNavigation, boxSize = 28.dp) {
                    CloseCrossVectorIcon(
                        tint = ObsidianColors.MutedSilver,
                        modifier = Modifier.size(10.5.dp)
                    )
                }
            }
        }

        else -> {
            Row(
                modifier = modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.88f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenSearch
                        )
                        .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    MagnifierVectorIcon(
                        tint = ObsidianColors.ChampagneAccent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (isIdLang) "Cari tujuan" else "Search destination",
                        color = ObsidianColors.PureSilver,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (!isExpanded) {
                    Box(
                        modifier = Modifier
                            .size(29.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.88f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onToggleExpandMap
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        ExpandMapVectorIcon(
                            tint = ObsidianColors.PureSilver,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }

    AnimatedVisibility(
        visible = isExpanded,
        modifier = Modifier.fillMaxSize(),
        enter = fadeIn(tween(durationMillis = 240, delayMillis = 120)),
        exit = fadeOut(tween(durationMillis = 160))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Top-right Collapse / Exit Full Map pill
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 14.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.90f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggleExpandMap
                    )
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CollapseMapVectorIcon(
                    tint = ObsidianColors.PureSilver,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (isIdLang) "Kembali" else "Exit",
                    color = ObsidianColors.PureSilver,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Right-center stacked + / - / Recenter controls for one-handed Head Unit operation
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.End
            ) {
                MapOverlayControlButton(onClick = onZoomIn, buttonSize = 36.dp) {
                    PlusVectorIcon(
                        tint = ObsidianColors.PureSilver,
                        modifier = Modifier.size(13.dp)
                    )
                }
                MapOverlayControlButton(onClick = onZoomOut, buttonSize = 36.dp) {
                    MinusVectorIcon(
                        tint = ObsidianColors.PureSilver,
                        modifier = Modifier.size(13.dp)
                    )
                }
                val routeBlue = Color(0xFF38BDF8)
                val showRecenterText = navState.active && isUserExploring
                val recenterBg = if (isUserExploring) routeBlue else Color(0xE610273B)
                val recenterContentColor = if (isUserExploring) ObsidianColors.DeepObsidian else routeBlue
                Box(
                    modifier = Modifier
                        .then(
                            if (showRecenterText) {
                                Modifier.height(36.dp)
                            } else {
                                Modifier.size(36.dp)
                            }
                        )
                        .clip(RoundedCornerShape(10.dp))
                        .background(recenterBg)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onRecenter
                        )
                        .then(
                            if (showRecenterText) {
                                Modifier.padding(horizontal = 12.dp)
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (showRecenterText) {
                        Text(
                            text = "Re-Center",
                            color = recenterContentColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    } else {
                        GpsTargetVectorIcon(
                            tint = recenterContentColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // Bottom-left minimalist km/h Speed Pill
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.90f))
                    .padding(horizontal = 13.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = speedKmh.toString(),
                    color = ObsidianColors.PureSilver,
                    fontSize = 22.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "km/h",
                    color = ObsidianColors.MutedSilver,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
    }
}

/**
 * Large Google Maps-style Split-Pane Obsidian Destination Search Modal:
 * - Left pane (70%): Interactive pinch/pan/zoom MapLibre preview showing all markers, selected pin,
 *   live OSRM preview route, `+`/`−`/`◎` controls, and prominent "Berangkat" / "Let's Go" CTA.
 * - Right pane (30%): Auto-loading search bar, Avoid Tolls switch, quick categories, selectable result list.
 */
@Composable
fun BoxScope.LiveMapSearchOverlay(
    visible: Boolean,
    originLat: Double,
    originLng: Double,
    isIdLang: Boolean,
    isRouting: Boolean,
    routeError: String?,
    prefilledQuery: String? = null,
    prefilledResults: List<NavSearchPlace> = emptyList(),
    prefilledAvoidTolls: Boolean = false,
    prefilledToken: Long = 0L,
    onStartFromPreview: (NavRoutePreview) -> Unit,
    onStartFromPlaceFallback: (NavSearchPlace, avoidTolls: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val overlayContext = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var query by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<NavSearchPlace>>(emptyList()) }
    var recentPlaces by remember { mutableStateOf<List<NavSearchPlace>>(emptyList()) }
    var searchHint by remember { mutableStateOf<String?>(null) }
    var avoidTolls by remember { mutableStateOf(false) }
    var selectedPlace by remember { mutableStateOf<NavSearchPlace?>(null) }
    var previewRoute by remember { mutableStateOf<NavRoutePreview?>(null) }
    var isLoadingPreview by remember { mutableStateOf(false) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var placeDetails by remember { mutableStateOf<NavPlaceDetails?>(null) }
    var isLoadingDetails by remember { mutableStateOf(false) }
    var fitRouteMode by remember { mutableStateOf(false) }
    var cameraFocusToken by remember { mutableIntStateOf(0) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    var lastSearchedQuery by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    fun executeSearch(q: String, hideKeyboard: Boolean = true) {
        val clean = q.trim()
        if (clean.isEmpty()) return
        if (hideKeyboard) keyboardController?.hide()
        searchJob?.cancel()
        lastSearchedQuery = clean
        searchJob = scope.launch {
            isSearching = true
            searchHint = null
            previewError = null
            val found = LiveMapNavigationEngine.searchPlaces(
                query = clean,
                nearLat = originLat,
                nearLng = originLng,
                limit = 8
            )
            results = found
            isSearching = false
            selectedPlace = null
            previewRoute = null
            placeDetails = null
            fitRouteMode = false
            cameraFocusToken++
            if (found.isEmpty()) {
                searchHint = if (isIdLang) {
                    "Lokasi tidak ditemukan. Coba kata kunci lebih spesifik."
                } else {
                    "No matching places found. Try a more specific name."
                }
            }
        }
    }

    LaunchedEffect(visible, prefilledToken) {
        if (visible) {
            recentPlaces = loadRecentNavPlaces(overlayContext)
        }
        if (visible && prefilledToken != 0L && prefilledResults.isNotEmpty()) {
            searchJob?.cancel()
            searchJob = null
            val cleanPrefilled = prefilledQuery?.trim().orEmpty()
            lastSearchedQuery = cleanPrefilled
            query = prefilledQuery.orEmpty()
            avoidTolls = prefilledAvoidTolls
            results = prefilledResults
            selectedPlace = if (prefilledResults.size == 1) prefilledResults.first() else null
            previewRoute = null
            placeDetails = null
            isSearching = false
            searchHint = null
            previewError = null
            fitRouteMode = false
            cameraFocusToken++
            delay(80L)
            keyboardController?.hide()
        } else if (visible) {
            delay(80L)
            runCatching { focusRequester.requestFocus() }
        } else {
            searchJob?.cancel()
            searchJob = null
            lastSearchedQuery = ""
            query = ""
            results = emptyList()
            selectedPlace = null
            previewRoute = null
            isLoadingPreview = false
            previewError = null
            placeDetails = null
            isLoadingDetails = false
            searchHint = null
            isSearching = false
            fitRouteMode = false
        }
    }

    // Debounced auto-search after user pauses typing
    LaunchedEffect(visible, query) {
        if (!visible) return@LaunchedEffect
        val clean = query.trim()
        if (clean.isEmpty()) {
            searchJob?.cancel()
            searchJob = null
            isSearching = false
            lastSearchedQuery = ""
            results = emptyList()
            selectedPlace = null
            previewRoute = null
            placeDetails = null
            isLoadingDetails = false
            searchHint = null
            previewError = null
            return@LaunchedEffect
        }
        if (clean.length < 3 || clean == lastSearchedQuery) return@LaunchedEffect
        delay(500L)
        executeSearch(clean, hideKeyboard = false)
    }

    // Fetch preview route whenever selectedPlace or avoidTolls changes while modal is open
    LaunchedEffect(visible, selectedPlace, avoidTolls, originLat, originLng) {
        if (!visible) return@LaunchedEffect
        val target = selectedPlace
        if (target == null) {
            previewRoute = null
            isLoadingPreview = false
            previewError = null
            return@LaunchedEffect
        }
        isLoadingPreview = true
        previewError = null
        val preview = LiveMapNavigationEngine.previewRoute(
            originLat = originLat,
            originLng = originLng,
            place = target,
            avoidTolls = avoidTolls
        )
        previewRoute = preview
        isLoadingPreview = false
        if (preview == null) {
            previewError = if (isIdLang) "Pratinjau rute tidak tersedia" else "Route preview unavailable"
        }
    }

    // Fetch OSM / Wikimedia place details (photo, overview, opening hours, address) on selection
    LaunchedEffect(visible, selectedPlace, isIdLang) {
        val target = selectedPlace
        if (!visible || target == null) {
            placeDetails = null
            isLoadingDetails = false
            return@LaunchedEffect
        }
        isLoadingDetails = true
        placeDetails = LiveMapNavigationEngine.fetchPlaceDetails(target, isIdLang)
        isLoadingDetails = false
    }

    if (visible) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.68f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(170)),
        exit = fadeOut(tween(130)),
        modifier = Modifier
            .align(Alignment.Center)
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.86f)
                .widthIn(max = 1040.dp)
                .heightIn(max = 580.dp)
                .shadow(
                    elevation = 32.dp,
                    shape = RoundedCornerShape(18.dp),
                    ambientColor = Color.Black,
                    spotColor = Color.Black
                )
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFA141821), Color(0xFA0C0F16))
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // LEFT PANE (70%): Interactive pinch/pan/zoom MapLibre preview + controls + "Berangkat" / "Let's Go" CTA
            Box(
                modifier = Modifier
                    .weight(0.70f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF06070A))
            ) {
                if (visible) {
                    PreviewInteractiveMapCanvas(
                        originLat = originLat,
                        originLng = originLng,
                        results = results,
                        selectedPlace = selectedPlace,
                        previewRoute = previewRoute,
                        fitRouteMode = fitRouteMode,
                        cameraFocusToken = cameraFocusToken,
                        onSelectPlaceFromPin = { picked ->
                            selectedPlace = picked
                            fitRouteMode = false
                            cameraFocusToken++
                            keyboardController?.hide()
                        },
                        onDismiss = onDismiss,
                        onToggleFitMode = {
                            if (previewRoute != null && selectedPlace != null) {
                                fitRouteMode = !fitRouteMode
                                cameraFocusToken++
                            } else {
                                cameraFocusToken++
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Bottom selected-place confirmation bar with "Berangkat" / "Let's Go" CTA
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.94f))
                        .padding(start = 13.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)
                ) {
                    val activePlace = selectedPlace
                    if (activePlace == null) {
                        Text(
                            text = if (isIdLang) {
                                "Pilih lokasi di kanan untuk memeriksa titik & jalur di peta"
                            } else {
                                "Select a place on the right to inspect its exact location on the map"
                            },
                            color = ObsidianColors.MutedSilver,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Normal,
                            modifier = Modifier.align(Alignment.CenterStart)
                        )
                    } else {
                        val routeSummary = when {
                            isLoadingPreview -> if (isIdLang) "Menghitung rute..." else "Calculating route..."
                            previewRoute != null -> {
                                val dist = LiveMapNavigationEngine.formatDistance(previewRoute!!.totalDistanceMeters, isIdLang)
                                val eta = LiveMapNavigationEngine.formatEta(previewRoute!!.totalDurationSec, isIdLang)
                                "$dist · $eta"
                            }
                            !previewError.isNullOrBlank() -> previewError!!
                            activePlace.distanceMeters != null -> LiveMapNavigationEngine.formatDistance(activePlace.distanceMeters, isIdLang)
                            else -> ""
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = activePlace.name,
                                    color = ObsidianColors.PureSilver,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val detailLine = listOfNotNull(
                                    routeSummary.takeIf { it.isNotBlank() },
                                    activePlace.subtitle.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                                if (detailLine.isNotBlank()) {
                                    Text(
                                        text = detailLine,
                                        color = if (previewRoute != null) ROUTE_BLUE else ObsidianColors.MutedSilver,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val readyPreview = previewRoute
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ROUTE_BLUE)
                                    .clickable(enabled = !isRouting) {
                                        recentPlaces = saveRecentNavPlace(overlayContext, activePlace)
                                        if (readyPreview != null && readyPreview.place == activePlace && readyPreview.avoidTolls == avoidTolls) {
                                            onStartFromPreview(readyPreview)
                                        } else {
                                            onStartFromPlaceFallback(activePlace, avoidTolls)
                                        }
                                    }
                                    .padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isRouting) {
                                    RouteBlueWaveDotsLoader(
                                        color = ObsidianColors.DeepObsidian,
                                        dotSize = 4.5.dp,
                                        waveHeight = 2.5.dp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                } else {
                                    NavGoArrowVectorIcon(
                                        tint = ObsidianColors.DeepObsidian,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (isIdLang) "Berangkat" else "Let's Go",
                                        color = ObsidianColors.DeepObsidian,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // RIGHT PANE (30%): Search input, Avoid Tolls, Quick categories, and Selectable Results List
            Column(
                modifier = Modifier
                    .weight(0.30f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isIdLang) "Cari Tujuan" else "Find Destination",
                        color = ObsidianColors.PureSilver,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = if (isIdLang) "Hindari Tol" else "Avoid Tolls",
                        color = if (avoidTolls) ObsidianColors.DeepObsidian else ObsidianColors.MutedSilver,
                        fontSize = 10.sp,
                        fontWeight = if (avoidTolls) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (avoidTolls) ROUTE_BLUE else ObsidianColors.DarkGreyButton
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { avoidTolls = !avoidTolls }
                            .padding(start = 9.dp, end = 9.dp, top = 5.dp, bottom = 5.dp)
                    )
                }

                // Search bar (auto-loads after typing without needing a separate Go button)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianColors.DarkGreyButton)
                        .padding(start = 11.dp, end = 9.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MagnifierVectorIcon(
                        tint = ObsidianColors.ChampagneAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = if (isIdLang) "Ketik tujuan atau alamat..." else "Search address or place...",
                                color = ObsidianColors.DimSilver,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = ObsidianColors.PureSilver,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(ObsidianColors.ChampagneAccent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { executeSearch(query, hideKeyboard = true) }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }
                    if (isSearching) {
                        RouteBlueWaveDotsLoader(
                            color = ROUTE_BLUE,
                            dotSize = 4.5.dp,
                            waveHeight = 2.8.dp,
                            modifier = Modifier.padding(end = 2.dp)
                        )
                    } else if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { query = "" },
                            contentAlignment = Alignment.Center
                        ) {
                            CloseCrossVectorIcon(
                                tint = ObsidianColors.MutedSilver,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }

                // Quick category presets with route-blue active state
                val quickPresets = remember(isIdLang) {
                    if (isIdLang) {
                        listOf("SPBU", "Indomaret", "Masjid", "Rest Area", "Bengkel")
                    } else {
                        listOf("Gas Station", "Minimarket", "Mosque", "Rest Area", "Workshop")
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    quickPresets.forEach { presetLabel ->
                        val isActivePreset = query.trim().equals(presetLabel, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isActivePreset) ROUTE_BLUE else ObsidianColors.DarkGreyButton)
                                .clickable {
                                    query = presetLabel
                                    executeSearch(presetLabel, hideKeyboard = true)
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = presetLabel,
                                color = if (isActivePreset) ObsidianColors.DeepObsidian else ObsidianColors.PureSilver,
                                fontSize = 9.8.sp,
                                fontWeight = if (isActivePreset) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }

                val activeDetailPlace = selectedPlace
                if (activeDetailPlace != null) {
                    PlaceDetailCardPane(
                        place = activeDetailPlace,
                        details = placeDetails,
                        isLoadingDetails = isLoadingDetails,
                        previewRoute = previewRoute,
                        isLoadingPreview = isLoadingPreview,
                        isIdLang = isIdLang,
                        onCloseToList = {
                            selectedPlace = null
                            previewRoute = null
                            fitRouteMode = false
                            cameraFocusToken++
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                } else if (isSearching) {
                    SearchResultsSkeletonList(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                } else if (results.isNotEmpty()) {
                    // Results list: tapping opens Detail card and lights up the route preview
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(results) { place ->
                            PlaceResultRowCard(
                                place = place,
                                isIdLang = isIdLang,
                                onClick = {
                                    selectedPlace = place
                                    fitRouteMode = false
                                    cameraFocusToken++
                                    keyboardController?.hide()
                                }
                            )
                        }
                    }
                } else {
                    val errorOrEmptyMsg = routeError?.takeIf { it.isNotBlank() }
                        ?: searchHint?.takeIf { it.isNotBlank() }
                    if (errorOrEmptyMsg != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.72f))
                                .padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MagnifierVectorIcon(
                                    tint = if (!routeError.isNullOrBlank()) ObsidianColors.AmberCaution else ROUTE_BLUE,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = errorOrEmptyMsg,
                                    color = if (!routeError.isNullOrBlank()) ObsidianColors.AmberCaution else ObsidianColors.MutedSilver,
                                    fontSize = 10.5.sp,
                                    lineHeight = 14.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    } else if (recentPlaces.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isIdLang) "TERAKHIR DIKUNJUNGI" else "RECENT DESTINATIONS",
                                color = ObsidianColors.MutedSilver,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp
                            )
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(vertical = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(recentPlaces) { recent ->
                                    PlaceResultRowCard(
                                        place = recent,
                                        isIdLang = isIdLang,
                                        onClick = {
                                            results = recentPlaces
                                            selectedPlace = recent
                                            fitRouteMode = false
                                            cameraFocusToken++
                                            keyboardController?.hide()
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        val idleSuggestions = remember(isIdLang) {
                            if (isIdLang) listOf("Bandara", "Rumah Sakit", "Hotel")
                            else listOf("Airport", "Hospital", "Hotel")
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.65f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                MagnifierVectorIcon(
                                    tint = ROUTE_BLUE,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isIdLang) "Siap mencari rute" else "Ready to navigate",
                                    color = ObsidianColors.PureSilver,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = if (isIdLang) {
                                    "Ketik tujuan di atas atau pilih saran cepat di bawah:"
                                } else {
                                    "Type a destination above or pick a quick place:"
                                },
                                color = ObsidianColors.MutedSilver,
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                idleSuggestions.forEach { suggestion ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(ObsidianColors.DarkGreyButton.copy(alpha = 0.72f))
                                            .clickable {
                                                query = suggestion
                                                executeSearch(suggestion, hideKeyboard = true)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = suggestion,
                                            color = ObsidianColors.PureSilver,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        MagnifierVectorIcon(
                                            tint = ROUTE_BLUE,
                                            modifier = Modifier.size(11.dp)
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
}

@Composable
private fun PlaceResultRowCard(
    place: NavSearchPlace,
    isIdLang: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianColors.DarkGreyButton.copy(alpha = 0.72f))
            .clickable(onClick = onClick)
            .padding(start = 11.dp, end = 11.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = place.name,
                color = ObsidianColors.PureSilver,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (place.subtitle.isNotBlank()) {
                Text(
                    text = place.subtitle,
                    color = ObsidianColors.MutedSilver,
                    fontSize = 9.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (place.distanceMeters != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = LiveMapNavigationEngine.formatDistance(place.distanceMeters, isIdLang),
                color = ROUTE_BLUE,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun RouteBlueWaveDotsLoader(
    color: Color = ROUTE_BLUE,
    dotSize: Dp = 5.5.dp,
    waveHeight: Dp = 4.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "routeBlueWaveDots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(dotSize * 0.75f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until 3) {
            val offsetAngle = phase - i * 0.95f
            val wave = sin(offsetAngle.toDouble()).toFloat()
            val normalized = (wave + 1f) * 0.5f
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer {
                        translationY = -wave * waveHeight.toPx()
                        alpha = 0.42f + 0.58f * normalized
                        val s = 0.86f + 0.22f * normalized
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun SearchResultsSkeletonList(
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "searchSkeletonShimmer")
    val shimmerAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 760, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeletonAlpha"
    )
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        repeat(4) { idx ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianColors.DarkGreyButton.copy(alpha = 0.45f * shimmerAlpha + 0.25f))
                    .padding(horizontal = 11.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (idx % 2 == 0) 0.70f else 0.58f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(ObsidianColors.PureSilver.copy(alpha = 0.16f * shimmerAlpha))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (idx % 2 == 0) 0.46f else 0.54f)
                            .height(7.5.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(ObsidianColors.MutedSilver.copy(alpha = 0.14f * shimmerAlpha))
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(9.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(ObsidianColors.MutedSilver.copy(alpha = 0.16f * shimmerAlpha))
                )
            }
        }
    }
}

@Composable
private fun PlaceDetailCardPane(
    place: NavSearchPlace,
    details: NavPlaceDetails?,
    isLoadingDetails: Boolean,
    previewRoute: NavRoutePreview?,
    isLoadingPreview: Boolean,
    isIdLang: Boolean,
    onCloseToList: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val imageUrl = details?.imageUrl
    val loadedPhoto by produceState<ImageBitmap?>(initialValue = null, imageUrl) {
        value = if (imageUrl.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    var conn: HttpURLConnection? = null
                    try {
                        conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                            requestMethod = "GET"
                            connectTimeout = 6_000
                            readTimeout = 8_000
                            setRequestProperty("User-Agent", "RioSense-Android-HU/1.0")
                        }
                        if (conn.responseCode !in 200..299) return@runCatching null
                        conn.inputStream.use { stream ->
                            BitmapFactory.decodeStream(stream)?.asImageBitmap()
                        }
                    } finally {
                        conn?.disconnect()
                    }
                }.getOrNull()
            }
        }
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.92f))
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header with place title + close (×) button back to list
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = place.name,
                    color = ObsidianColors.PureSilver,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val catText = details?.categoryLabel?.takeIf { it.isNotBlank() }
                val etaDistText = when {
                    isLoadingPreview -> if (isIdLang) "Menghitung rute..." else "Calculating route..."
                    previewRoute != null -> {
                        val d = LiveMapNavigationEngine.formatDistance(previewRoute.totalDistanceMeters, isIdLang)
                        val t = LiveMapNavigationEngine.formatEta(previewRoute.totalDurationSec, isIdLang)
                        "$d · $t"
                    }
                    place.distanceMeters != null -> LiveMapNavigationEngine.formatDistance(place.distanceMeters, isIdLang)
                    else -> null
                }
                val metaLine = listOfNotNull(catText, etaDistText).joinToString(" · ")
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        color = ROUTE_BLUE,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianColors.DarkGreyButton)
                    .clickable(onClick = onCloseToList),
                contentAlignment = Alignment.Center
            ) {
                CloseCrossVectorIcon(
                    tint = ObsidianColors.PureSilver,
                    modifier = Modifier.size(11.dp)
                )
            }
        }

        // Scrollable detail body (Photo, Overview, Opening Hours, Full Address, Phone)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            val photoBmp = loadedPhoto
            if (photoBmp != null) {
                Image(
                    bitmap = photoBmp,
                    contentDescription = place.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(102.dp)
                        .clip(RoundedCornerShape(9.dp))
                )
            }

            if (isLoadingDetails && details == null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RouteBlueWaveDotsLoader(
                        color = ROUTE_BLUE,
                        dotSize = 4.5.dp,
                        waveHeight = 2.5.dp
                    )
                    Text(
                        text = if (isIdLang) "Memuat detail lokasi..." else "Loading place details...",
                        color = ObsidianColors.MutedSilver,
                        fontSize = 10.sp
                    )
                }
            }

            val overview = details?.overview?.takeIf { it.isNotBlank() }
            if (overview != null) {
                Text(
                    text = overview,
                    color = ObsidianColors.PureSilver.copy(alpha = 0.88f),
                    fontSize = 10.5.sp,
                    lineHeight = 14.5.sp
                )
            }

            val hours = details?.openingHours?.takeIf { it.isNotBlank() }
            if (hours != null) {
                PlaceDetailFieldRow(
                    label = if (isIdLang) "Jam Operasional" else "Opening Hours",
                    value = hours
                )
            }

            val address = details?.fullAddress?.takeIf { it.isNotBlank() }
                ?: place.subtitle.takeIf { it.isNotBlank() }
            if (address != null) {
                PlaceDetailFieldRow(
                    label = if (isIdLang) "Alamat" else "Address",
                    value = address
                )
            }

            val phone = details?.phone?.takeIf { it.isNotBlank() }
            if (phone != null) {
                PlaceDetailFieldRow(
                    label = if (isIdLang) "Telepon" else "Phone",
                    value = phone
                )
            }
        }

        // Compact shortcut to inspect user ratings / Google reviews externally
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(ObsidianColors.DarkGreyButton.copy(alpha = 0.78f))
                .clickable {
                    val encodedName = Uri.encode(place.name)
                    val geoUri = Uri.parse("geo:${place.lat},${place.lng}?q=${place.lat},${place.lng}($encodedName)")
                    val intent = Intent(Intent.ACTION_VIEW, geoUri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }
                }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            ExternalMapsVectorIcon(
                tint = ROUTE_BLUE,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isIdLang) "Lihat ulasan di Google Maps" else "View reviews in Google Maps",
                color = ObsidianColors.PureSilver,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PlaceDetailFieldRow(
    label: String,
    value: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(ObsidianColors.DarkGreyButton.copy(alpha = 0.52f))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = ObsidianColors.MutedSilver,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            color = ObsidianColors.PureSilver,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Normal
        )
    }
}

@Composable
private fun BoxScope.PreviewInteractiveMapCanvas(
    originLat: Double,
    originLng: Double,
    results: List<NavSearchPlace>,
    selectedPlace: NavSearchPlace?,
    previewRoute: NavRoutePreview?,
    fitRouteMode: Boolean,
    cameraFocusToken: Int,
    onSelectPlaceFromPin: (NavSearchPlace) -> Unit,
    onDismiss: () -> Unit,
    onToggleFitMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestResults by rememberUpdatedState(results)
    val latestOnSelectPin by rememberUpdatedState(onSelectPlaceFromPin)

    remember(context) {
        runCatching { MapLibre.getInstance(context.applicationContext) }
    }

    var mapLibreRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }

    val mapView = remember {
        val options = MapLibreMapOptions.createFromAttributes(context, null)
            .textureMode(true)
        MapView(context, options).apply {
            setBackgroundColor(AndroidColor.parseColor("#06070A"))
            runCatching { onCreate(null) }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        var started = false
        var resumed = false

        fun sync(fg: Boolean) {
            if (fg) {
                if (!started) {
                    runCatching { mapView.onStart() }
                    started = true
                }
                if (!resumed) {
                    runCatching { mapView.onResume() }
                    resumed = true
                }
            } else {
                if (resumed) {
                    runCatching { mapView.onPause() }
                    resumed = false
                }
                if (started) {
                    runCatching { mapView.onStop() }
                    started = false
                }
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START,
                Lifecycle.Event.ON_RESUME -> sync(true)
                Lifecycle.Event.ON_PAUSE -> {
                    if (resumed) {
                        runCatching { mapView.onPause() }
                        resumed = false
                    }
                }
                Lifecycle.Event.ON_STOP -> sync(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        sync(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            sync(false)
            runCatching { mapView.onDestroy() }
            mapLibreRef = null
            styleReady = false
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            mapLibreRef = map
            map.uiSettings.apply {
                isZoomGesturesEnabled = true
                isScrollGesturesEnabled = true
                isRotateGesturesEnabled = true
                isDoubleTapGesturesEnabled = true
                isQuickZoomGesturesEnabled = true
                isTiltGesturesEnabled = false
                isCompassEnabled = false
                isLogoEnabled = false
                isAttributionEnabled = false
            }
            map.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(originLat, originLng))
                        .zoom(14.5)
                        .tilt(0.0)
                        .bearing(0.0)
                        .build()
                )
            )
            map.addOnMapClickListener { latLng ->
                val screenPt = map.projection.toScreenLocation(latLng)
                val hitPad = 28f * context.resources.displayMetrics.density
                val hitRect = RectF(
                    screenPt.x - hitPad,
                    screenPt.y - hitPad,
                    screenPt.x + hitPad,
                    screenPt.y + hitPad
                )
                val hits = map.queryRenderedFeatures(hitRect, PREVIEW_IDLE_LAYER_ID)
                val bestFeature = hits.minByOrNull { feature ->
                    val pt = feature.geometry() as? Point ?: return@minByOrNull Double.MAX_VALUE
                    val pScreen = map.projection.toScreenLocation(LatLng(pt.latitude(), pt.longitude()))
                    hypot((pScreen.x - screenPt.x).toDouble(), (pScreen.y - screenPt.y).toDouble())
                }
                val idx = bestFeature?.getStringProperty("index")?.toIntOrNull()
                if (idx != null) {
                    latestResults.getOrNull(idx)?.let { place ->
                        latestOnSelectPin(place)
                        return@addOnMapClickListener true
                    }
                }
                false
            }
            map.setStyle(Style.Builder().fromJson(LIVE_MAP_OBSIDIAN_STYLE_JSON)) { style ->
                style.addImage(PREVIEW_ICON_ORIGIN, createOriginCarPinBitmap())
                style.addImage(PREVIEW_ICON_IDLE, createCandidatePinBitmap())
                style.addImage(PREVIEW_ICON_SELECTED, createSelectedPinBitmap())

                if (style.getSource(PREVIEW_ROUTE_SOURCE_ID) == null) {
                    style.addSource(GeoJsonSource(PREVIEW_ROUTE_SOURCE_ID))
                }
                if (style.getLayer(PREVIEW_ROUTE_CASING_LAYER_ID) == null) {
                    val casing = LineLayer(PREVIEW_ROUTE_CASING_LAYER_ID, PREVIEW_ROUTE_SOURCE_ID).withProperties(
                        PropertyFactory.lineColor("#1D4ED8"),
                        PropertyFactory.lineOpacity(0.55f),
                        PropertyFactory.lineBlur(3.0f),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                        PropertyFactory.lineWidth(
                            Expression.interpolate(
                                Expression.exponential(1.5f),
                                Expression.zoom(),
                                Expression.stop(10, 8f),
                                Expression.stop(15, 16f),
                                Expression.stop(18, 26f)
                            )
                        )
                    )
                    if (style.getLayer("road-label") != null) {
                        style.addLayerBelow(casing, "road-label")
                    } else {
                        style.addLayer(casing)
                    }
                }
                if (style.getLayer(PREVIEW_ROUTE_LINE_LAYER_ID) == null) {
                    val line = LineLayer(PREVIEW_ROUTE_LINE_LAYER_ID, PREVIEW_ROUTE_SOURCE_ID).withProperties(
                        PropertyFactory.lineColor("#38BDF8"),
                        PropertyFactory.lineOpacity(1.0f),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                        PropertyFactory.lineWidth(
                            Expression.interpolate(
                                Expression.exponential(1.5f),
                                Expression.zoom(),
                                Expression.stop(10, 3.2f),
                                Expression.stop(15, 7.5f),
                                Expression.stop(18, 13f)
                            )
                        )
                    )
                    if (style.getLayer("road-label") != null) {
                        style.addLayerBelow(line, "road-label")
                    } else {
                        style.addLayerAbove(line, PREVIEW_ROUTE_CASING_LAYER_ID)
                    }
                }

                if (style.getSource(PREVIEW_ORIGIN_SOURCE_ID) == null) {
                    style.addSource(GeoJsonSource(PREVIEW_ORIGIN_SOURCE_ID))
                }
                if (style.getLayer(PREVIEW_ORIGIN_LAYER_ID) == null) {
                    style.addLayer(
                        SymbolLayer(PREVIEW_ORIGIN_LAYER_ID, PREVIEW_ORIGIN_SOURCE_ID).withProperties(
                            PropertyFactory.iconImage(PREVIEW_ICON_ORIGIN),
                            PropertyFactory.iconSize(0.76f),
                            PropertyFactory.iconAllowOverlap(true),
                            PropertyFactory.iconIgnorePlacement(true)
                        )
                    )
                }

                if (style.getSource(PREVIEW_IDLE_SOURCE_ID) == null) {
                    style.addSource(GeoJsonSource(PREVIEW_IDLE_SOURCE_ID))
                }
                if (style.getLayer(PREVIEW_IDLE_LAYER_ID) == null) {
                    style.addLayer(
                        SymbolLayer(PREVIEW_IDLE_LAYER_ID, PREVIEW_IDLE_SOURCE_ID).withProperties(
                            PropertyFactory.iconImage(PREVIEW_ICON_IDLE),
                            PropertyFactory.iconSize(0.92f),
                            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                            PropertyFactory.iconAllowOverlap(true),
                            PropertyFactory.iconIgnorePlacement(true),
                            PropertyFactory.textField(Expression.get("label")),
                            PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
                            PropertyFactory.textSize(10.0f),
                            PropertyFactory.textColor("#CBD5E1"),
                            PropertyFactory.textHaloColor("#06070A"),
                            PropertyFactory.textHaloWidth(1.5f),
                            PropertyFactory.textOffset(arrayOf(0f, 0.45f)),
                            PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                            PropertyFactory.textOptional(true)
                        )
                    )
                }

                if (style.getSource(PREVIEW_SELECTED_SOURCE_ID) == null) {
                    style.addSource(GeoJsonSource(PREVIEW_SELECTED_SOURCE_ID))
                }
                if (style.getLayer(PREVIEW_SELECTED_LAYER_ID) == null) {
                    style.addLayerAbove(
                        SymbolLayer(PREVIEW_SELECTED_LAYER_ID, PREVIEW_SELECTED_SOURCE_ID).withProperties(
                            PropertyFactory.iconImage(PREVIEW_ICON_SELECTED),
                            PropertyFactory.iconSize(1.0f),
                            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                            PropertyFactory.iconAllowOverlap(true),
                            PropertyFactory.iconIgnorePlacement(true),
                            PropertyFactory.textField(Expression.get("label")),
                            PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
                            PropertyFactory.textSize(11f),
                            PropertyFactory.textColor("#E6ECF5"),
                            PropertyFactory.textHaloColor("#06070A"),
                            PropertyFactory.textHaloWidth(1.6f),
                            PropertyFactory.textOffset(arrayOf(0f, 0.55f)),
                            PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                            PropertyFactory.textOptional(false)
                        ),
                        PREVIEW_IDLE_LAYER_ID
                    )
                }
                styleReady = true
            }
        }
    }

    // Sync markers & preview route GeoJSON whenever results, selection, or route preview update
    LaunchedEffect(
        mapLibreRef,
        styleReady,
        originLat,
        originLng,
        results,
        selectedPlace,
        previewRoute
    ) {
        val style = mapLibreRef?.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect

        val originFeature = Feature.fromGeometry(Point.fromLngLat(originLng, originLat))
        style.getSourceAs<GeoJsonSource>(PREVIEW_ORIGIN_SOURCE_ID)
            ?.setGeoJson(FeatureCollection.fromFeatures(arrayOf(originFeature)))

        style.getSourceAs<GeoJsonSource>(PREVIEW_IDLE_SOURCE_ID)
            ?.setGeoJson(buildCandidatePinsGeoJson(results, selectedPlace))

        val sel = selectedPlace
        style.getSourceAs<GeoJsonSource>(PREVIEW_SELECTED_SOURCE_ID)
            ?.setGeoJson(
                if (sel != null) {
                    LiveMapNavigationEngine.buildDestGeoJson(sel.lat, sel.lng, sel.name)
                } else {
                    FeatureCollection.fromFeatures(emptyArray())
                }
            )

        val routePts = if (sel != null) previewRoute?.routePoints.orEmpty() else emptyList()
        style.getSourceAs<GeoJsonSource>(PREVIEW_ROUTE_SOURCE_ID)
            ?.setGeoJson(LiveMapNavigationEngine.buildRouteGeoJson(routePts))
    }

    // Smooth camera focus: fit route bounds, focus selected pin, or zoom out to show all candidate pins
    LaunchedEffect(mapLibreRef, styleReady, cameraFocusToken, fitRouteMode, results) {
        val map = mapLibreRef ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect

        val sel = selectedPlace
        val route = previewRoute
        if (fitRouteMode && sel != null && route != null && route.routePoints.size >= 2) {
            val boundsBuilder = LatLngBounds.Builder()
            boundsBuilder.include(LatLng(originLat, originLng))
            route.routePoints.forEach { pt -> boundsBuilder.include(LatLng(pt.lat, pt.lng)) }
            val bounds = runCatching { boundsBuilder.build() }.getOrNull()
            if (bounds != null) {
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 72, 72, 72, 130), 460)
            }
        } else if (sel != null) {
            map.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(sel.lat, sel.lng))
                        .zoom(16.0)
                        .tilt(0.0)
                        .bearing(0.0)
                        .build()
                ),
                420
            )
        } else if (results.isNotEmpty()) {
            val boundsBuilder = LatLngBounds.Builder()
            results.forEach { place -> boundsBuilder.include(LatLng(place.lat, place.lng)) }
            val includeOrigin = results.size == 1 || results.any { place ->
                abs(place.lat - originLat) < 0.45 && abs(place.lng - originLng) < 0.45
            }
            if (includeOrigin) {
                boundsBuilder.include(LatLng(originLat, originLng))
            }
            val bounds = runCatching { boundsBuilder.build() }.getOrNull()
            if (bounds != null && (bounds.latitudeSpan > 0.0005 || bounds.longitudeSpan > 0.0005)) {
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 72, 72, 72, 116), 460)
            } else {
                val target = bounds?.center ?: LatLng(results.first().lat, results.first().lng)
                map.animateCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder()
                            .target(target)
                            .zoom(14.8)
                            .tilt(0.0)
                            .bearing(0.0)
                            .build()
                    ),
                    420
                )
            }
        } else {
            map.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(originLat, originLng))
                        .zoom(14.5)
                        .tilt(0.0)
                        .bearing(0.0)
                        .build()
                ),
                360
            )
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier
    )

    // Floating monochrome controls at Top-Right of preview map: Close ×, Zoom +, Zoom −, Fit/Center ◎
    Column(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.End
    ) {
        MapOverlayControlButton(onClick = onDismiss) {
            CloseCrossVectorIcon(
                tint = ObsidianColors.PureSilver,
                modifier = Modifier.size(12.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        MapOverlayControlButton(
            onClick = {
                mapLibreRef?.animateCamera(CameraUpdateFactory.zoomIn(), 220)
            }
        ) {
            PlusVectorIcon(
                tint = ObsidianColors.PureSilver,
                modifier = Modifier.size(12.dp)
            )
        }
        MapOverlayControlButton(
            onClick = {
                mapLibreRef?.animateCamera(CameraUpdateFactory.zoomOut(), 220)
            }
        ) {
            MinusVectorIcon(
                tint = ObsidianColors.PureSilver,
                modifier = Modifier.size(12.dp)
            )
        }
        MapOverlayControlButton(onClick = onToggleFitMode) {
            TargetCenterVectorIcon(
                tint = if (fitRouteMode) ROUTE_BLUE else ObsidianColors.PureSilver,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun MapOverlayControlButton(
    onClick: () -> Unit,
    buttonSize: Dp = 32.dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(buttonSize)
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.90f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun HudIconActionBox(
    onClick: () -> Unit,
    boxSize: Dp = 28.dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(boxSize)
            .clip(RoundedCornerShape(7.dp))
            .background(ObsidianColors.DarkGreyButton)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun MagnifierVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.4.dp.toPx()
        drawCircle(
            color = tint,
            radius = w * 0.29f,
            center = Offset(w * 0.42f, h * 0.42f),
            style = Stroke(width = stroke)
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.63f, h * 0.63f),
            end = Offset(w * 0.88f, h * 0.88f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun CloseCrossVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()
        drawLine(tint, Offset(w * 0.16f, h * 0.16f), Offset(w * 0.84f, h * 0.84f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.84f, h * 0.16f), Offset(w * 0.16f, h * 0.84f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun PlusVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()
        drawLine(tint, Offset(w * 0.18f, h * 0.50f), Offset(w * 0.82f, h * 0.50f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.50f, h * 0.18f), Offset(w * 0.50f, h * 0.82f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun MinusVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()
        drawLine(tint, Offset(w * 0.18f, h * 0.50f), Offset(w * 0.82f, h * 0.50f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun TargetCenterVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.35.dp.toPx()
        drawCircle(
            color = tint,
            radius = w * 0.28f,
            center = Offset(w * 0.50f, h * 0.50f),
            style = Stroke(width = stroke)
        )
        drawCircle(
            color = tint,
            radius = w * 0.09f,
            center = Offset(w * 0.50f, h * 0.50f)
        )
        drawLine(tint, Offset(w * 0.50f, h * 0.08f), Offset(w * 0.50f, h * 0.22f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.50f, h * 0.78f), Offset(w * 0.50f, h * 0.92f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.08f, h * 0.50f), Offset(w * 0.22f, h * 0.50f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.78f, h * 0.50f), Offset(w * 0.92f, h * 0.50f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun NavGoArrowVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val arrow = Path().apply {
            moveTo(w * 0.88f, h * 0.14f)
            lineTo(w * 0.14f, h * 0.46f)
            lineTo(w * 0.48f, h * 0.54f)
            lineTo(w * 0.56f, h * 0.88f)
            close()
        }
        drawPath(arrow, tint)
    }
}

@Composable
private fun SimPlayPauseVectorIcon(
    isPlaying: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (isPlaying) {
            drawRect(tint, topLeft = Offset(w * 0.20f, h * 0.16f), size = Size(w * 0.22f, h * 0.68f))
            drawRect(tint, topLeft = Offset(w * 0.58f, h * 0.16f), size = Size(w * 0.22f, h * 0.68f))
        } else {
            val tri = Path().apply {
                moveTo(w * 0.24f, h * 0.14f)
                lineTo(w * 0.84f, h * 0.50f)
                lineTo(w * 0.24f, h * 0.86f)
                close()
            }
            drawPath(tri, tint)
        }
    }
}

@Composable
private fun ExternalMapsVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.35.dp.toPx()
        val boxPath = Path().apply {
            moveTo(w * 0.54f, h * 0.18f)
            lineTo(w * 0.20f, h * 0.18f)
            lineTo(w * 0.20f, h * 0.82f)
            lineTo(w * 0.82f, h * 0.82f)
            lineTo(w * 0.82f, h * 0.48f)
        }
        drawPath(boxPath, tint, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(tint, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.86f, h * 0.14f), stroke, StrokeCap.Round)
        val tip = Path().apply {
            moveTo(w * 0.64f, h * 0.14f)
            lineTo(w * 0.86f, h * 0.14f)
            lineTo(w * 0.86f, h * 0.36f)
        }
        drawPath(tip, tint, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun NavManeuverVectorIcon(
    maneuver: NavManeuverType,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 2.0.dp.toPx()
        val style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (maneuver) {
            NavManeuverType.STRAIGHT, NavManeuverType.DEPART -> {
                drawLine(tint, Offset(w * 0.50f, h * 0.84f), Offset(w * 0.50f, h * 0.18f), stroke, StrokeCap.Round)
                val head = Path().apply {
                    moveTo(w * 0.28f, h * 0.38f)
                    lineTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.72f, h * 0.38f)
                }
                drawPath(head, tint, style = style)
            }
            NavManeuverType.LEFT, NavManeuverType.SHARP_LEFT -> {
                val path = Path().apply {
                    moveTo(w * 0.66f, h * 0.84f)
                    lineTo(w * 0.66f, h * 0.38f)
                    lineTo(w * 0.24f, h * 0.38f)
                }
                drawPath(path, tint, style = style)
                val head = Path().apply {
                    moveTo(w * 0.38f, h * 0.22f)
                    lineTo(w * 0.20f, h * 0.38f)
                    lineTo(w * 0.38f, h * 0.54f)
                }
                drawPath(head, tint, style = style)
            }
            NavManeuverType.RIGHT, NavManeuverType.SHARP_RIGHT -> {
                val path = Path().apply {
                    moveTo(w * 0.34f, h * 0.84f)
                    lineTo(w * 0.34f, h * 0.38f)
                    lineTo(w * 0.76f, h * 0.38f)
                }
                drawPath(path, tint, style = style)
                val head = Path().apply {
                    moveTo(w * 0.62f, h * 0.22f)
                    lineTo(w * 0.80f, h * 0.38f)
                    lineTo(w * 0.62f, h * 0.54f)
                }
                drawPath(head, tint, style = style)
            }
            NavManeuverType.SLIGHT_LEFT -> {
                val path = Path().apply {
                    moveTo(w * 0.60f, h * 0.84f)
                    lineTo(w * 0.60f, h * 0.52f)
                    lineTo(w * 0.30f, h * 0.22f)
                }
                drawPath(path, tint, style = style)
                val head = Path().apply {
                    moveTo(w * 0.28f, h * 0.42f)
                    lineTo(w * 0.28f, h * 0.20f)
                    lineTo(w * 0.50f, h * 0.20f)
                }
                drawPath(head, tint, style = style)
            }
            NavManeuverType.SLIGHT_RIGHT -> {
                val path = Path().apply {
                    moveTo(w * 0.40f, h * 0.84f)
                    lineTo(w * 0.40f, h * 0.52f)
                    lineTo(w * 0.70f, h * 0.22f)
                }
                drawPath(path, tint, style = style)
                val head = Path().apply {
                    moveTo(w * 0.50f, h * 0.20f)
                    lineTo(w * 0.72f, h * 0.20f)
                    lineTo(w * 0.72f, h * 0.42f)
                }
                drawPath(head, tint, style = style)
            }
            NavManeuverType.UTURN -> {
                val path = Path().apply {
                    moveTo(w * 0.68f, h * 0.82f)
                    lineTo(w * 0.68f, h * 0.38f)
                    quadraticBezierTo(w * 0.68f, h * 0.18f, w * 0.50f, h * 0.18f)
                    quadraticBezierTo(w * 0.32f, h * 0.18f, w * 0.32f, h * 0.38f)
                    lineTo(w * 0.32f, h * 0.66f)
                }
                drawPath(path, tint, style = style)
                val head = Path().apply {
                    moveTo(w * 0.18f, h * 0.52f)
                    lineTo(w * 0.32f, h * 0.68f)
                    lineTo(w * 0.46f, h * 0.52f)
                }
                drawPath(head, tint, style = style)
            }
            NavManeuverType.ROUNDABOUT -> {
                drawCircle(
                    color = tint,
                    radius = w * 0.22f,
                    center = Offset(w * 0.50f, h * 0.48f),
                    style = style
                )
                drawLine(tint, Offset(w * 0.50f, h * 0.70f), Offset(w * 0.50f, h * 0.88f), stroke, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.26f), Offset(w * 0.50f, h * 0.12f), stroke, StrokeCap.Round)
            }
            NavManeuverType.ARRIVE -> {
                drawLine(tint, Offset(w * 0.30f, h * 0.16f), Offset(w * 0.30f, h * 0.84f), stroke, StrokeCap.Round)
                val flag = Path().apply {
                    moveTo(w * 0.30f, h * 0.18f)
                    lineTo(w * 0.80f, h * 0.32f)
                    lineTo(w * 0.30f, h * 0.48f)
                    close()
                }
                drawPath(flag, tint, style = style)
            }
        }
    }
}

@Composable
private fun GpsTargetVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val stroke = 1.4.dp.toPx()
        drawCircle(
            color = tint,
            radius = w * 0.28f,
            center = Offset(cx, cy),
            style = Stroke(width = stroke)
        )
        drawCircle(
            color = tint,
            radius = w * 0.08f,
            center = Offset(cx, cy)
        )
        drawLine(tint, Offset(cx, h * 0.06f), Offset(cx, h * 0.22f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(cx, h * 0.78f), Offset(cx, h * 0.94f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.06f, cy), Offset(w * 0.22f, cy), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.78f, cy), Offset(w * 0.94f, cy), stroke, StrokeCap.Round)
    }
}

@Composable
private fun ExpandMapVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.45.dp.toPx()
        val style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Top-right corner arrow pointing outward
        drawLine(tint, Offset(w * 0.56f, h * 0.44f), Offset(w * 0.86f, h * 0.14f), stroke, StrokeCap.Round)
        val tr = Path().apply {
            moveTo(w * 0.58f, h * 0.14f)
            lineTo(w * 0.86f, h * 0.14f)
            lineTo(w * 0.86f, h * 0.42f)
        }
        drawPath(tr, tint, style = style)
        // Bottom-left corner arrow pointing outward
        drawLine(tint, Offset(w * 0.44f, h * 0.56f), Offset(w * 0.14f, h * 0.86f), stroke, StrokeCap.Round)
        val bl = Path().apply {
            moveTo(w * 0.14f, h * 0.58f)
            lineTo(w * 0.14f, h * 0.86f)
            lineTo(w * 0.42f, h * 0.86f)
        }
        drawPath(bl, tint, style = style)
    }
}

@Composable
private fun CollapseMapVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.45.dp.toPx()
        val style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Top-right inward corner arrow
        drawLine(tint, Offset(w * 0.88f, h * 0.12f), Offset(w * 0.56f, h * 0.44f), stroke, StrokeCap.Round)
        val tr = Path().apply {
            moveTo(w * 0.56f, h * 0.18f)
            lineTo(w * 0.56f, h * 0.44f)
            lineTo(w * 0.82f, h * 0.44f)
        }
        drawPath(tr, tint, style = style)
        // Bottom-left inward corner arrow
        drawLine(tint, Offset(w * 0.12f, h * 0.88f), Offset(w * 0.44f, h * 0.56f), stroke, StrokeCap.Round)
        val bl = Path().apply {
            moveTo(w * 0.18f, h * 0.56f)
            lineTo(w * 0.44f, h * 0.56f)
            lineTo(w * 0.44f, h * 0.82f)
        }
        drawPath(bl, tint, style = style)
    }
}
