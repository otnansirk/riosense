package id.bangsadigital.riosense.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import id.bangsadigital.riosense.data.SimulatedMapDriveController
import id.bangsadigital.riosense.ui.theme.ObsidianColors
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import kotlin.math.cos
import kotlin.math.sin

// Default fallback road (Jl. M.H. Thamrin, Jakarta) before first GPS lock
private const val FALLBACK_LAT = -6.193125
private const val FALLBACK_LNG = 106.823214
private const val FALLBACK_BEARING = 0f

private val TESLA_OBSIDIAN_STYLE_JSON = """
{
  "version": 8,
  "name": "RioSense Tesla Obsidian",
  "sources": {
    "openmaptiles": {
      "type": "vector",
      "url": "https://tiles.openfreemap.org/planet"
    }
  },
  "glyphs": "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf",
  "layers": [
    {
      "id": "background",
      "type": "background",
      "paint": {
        "background-color": "#06070A"
      }
    },
    {
      "id": "landcover-park",
      "type": "fill",
      "source": "openmaptiles",
      "source-layer": "landcover",
      "paint": {
        "fill-color": "#0A0E0C",
        "fill-opacity": 0.65
      }
    },
    {
      "id": "park",
      "type": "fill",
      "source": "openmaptiles",
      "source-layer": "park",
      "paint": {
        "fill-color": "#0A0E0C",
        "fill-opacity": 0.65
      }
    },
    {
      "id": "water",
      "type": "fill",
      "source": "openmaptiles",
      "source-layer": "water",
      "paint": {
        "fill-color": "#0B1018"
      }
    },
    {
      "id": "waterway",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "waterway",
      "paint": {
        "line-color": "#0E1622",
        "line-width": ["interpolate", ["linear"], ["zoom"], 10, 1, 17, 6]
      }
    },
    {
      "id": "road-casing-minor",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "transportation",
      "filter": ["in", ["get", "class"], ["literal", ["minor", "service", "track", "tertiary"]]],
      "layout": {
        "line-cap": "round",
        "line-join": "round"
      },
      "paint": {
        "line-color": "#0A0D14",
        "line-width": ["interpolate", ["exponential", 1.5], ["zoom"], 12, 2.5, 16, 15, 19, 44, 21, 76]
      }
    },
    {
      "id": "road-casing-major",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "transportation",
      "filter": ["in", ["get", "class"], ["literal", ["secondary", "primary", "trunk", "motorway"]]],
      "layout": {
        "line-cap": "round",
        "line-join": "round"
      },
      "paint": {
        "line-color": "#0A0D14",
        "line-width": ["interpolate", ["exponential", 1.5], ["zoom"], 10, 3.5, 16, 26, 19, 68, 21, 118]
      }
    },
    {
      "id": "road-service",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "transportation",
      "filter": ["in", ["get", "class"], ["literal", ["service", "track"]]],
      "layout": {
        "line-cap": "round",
        "line-join": "round"
      },
      "paint": {
        "line-color": "#2A3242",
        "line-width": ["interpolate", ["exponential", 1.5], ["zoom"], 13, 1.5, 16, 8, 19, 24, 21, 42]
      }
    },
    {
      "id": "road-minor",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "transportation",
      "filter": ["==", ["get", "class"], "minor"],
      "layout": {
        "line-cap": "round",
        "line-join": "round"
      },
      "paint": {
        "line-color": "#333C4F",
        "line-width": ["interpolate", ["exponential", 1.5], ["zoom"], 12, 2.0, 16, 12, 19, 34, 21, 60]
      }
    },
    {
      "id": "road-tertiary",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "transportation",
      "filter": ["==", ["get", "class"], "tertiary"],
      "layout": {
        "line-cap": "round",
        "line-join": "round"
      },
      "paint": {
        "line-color": "#3C465E",
        "line-width": ["interpolate", ["exponential", 1.5], ["zoom"], 11, 2.2, 16, 15, 19, 40, 21, 70]
      }
    },
    {
      "id": "road-secondary",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "transportation",
      "filter": ["==", ["get", "class"], "secondary"],
      "layout": {
        "line-cap": "round",
        "line-join": "round"
      },
      "paint": {
        "line-color": "#45516B",
        "line-width": ["interpolate", ["exponential", 1.5], ["zoom"], 10, 2.5, 16, 18, 19, 46, 21, 82]
      }
    },
    {
      "id": "road-primary",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "transportation",
      "filter": ["==", ["get", "class"], "primary"],
      "layout": {
        "line-cap": "round",
        "line-join": "round"
      },
      "paint": {
        "line-color": "#505E7C",
        "line-width": ["interpolate", ["exponential", 1.5], ["zoom"], 10, 2.8, 16, 22, 19, 54, 21, 96]
      }
    },
    {
      "id": "road-trunk",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "transportation",
      "filter": ["==", ["get", "class"], "trunk"],
      "layout": {
        "line-cap": "round",
        "line-join": "round"
      },
      "paint": {
        "line-color": "#5B6A8B",
        "line-width": ["interpolate", ["exponential", 1.5], ["zoom"], 9, 3.0, 16, 25, 19, 62, 21, 108]
      }
    },
    {
      "id": "road-motorway",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "transportation",
      "filter": ["==", ["get", "class"], "motorway"],
      "layout": {
        "line-cap": "round",
        "line-join": "round"
      },
      "paint": {
        "line-color": "#66789E",
        "line-width": ["interpolate", ["exponential", 1.5], ["zoom"], 8, 3.5, 16, 28, 19, 70, 21, 122]
      }
    },
    {
      "id": "road-centerline-major",
      "type": "line",
      "source": "openmaptiles",
      "source-layer": "transportation",
      "minzoom": 15,
      "filter": ["in", ["get", "class"], ["literal", ["tertiary", "secondary", "primary", "trunk", "motorway"]]],
      "paint": {
        "line-color": "#94A4C4",
        "line-opacity": 0.42,
        "line-width": ["interpolate", ["linear"], ["zoom"], 15, 1.2, 19, 3.2, 21, 4.5],
        "line-dasharray": [3, 4]
      }
    },
    {
      "id": "building-3d",
      "type": "fill-extrusion",
      "source": "openmaptiles",
      "source-layer": "building",
      "minzoom": 14.5,
      "paint": {
        "fill-extrusion-color": "#151A24",
        "fill-extrusion-height": ["min", ["coalesce", ["get", "render_height"], 6], 45],
        "fill-extrusion-base": ["coalesce", ["get", "render_min_height"], 0],
        "fill-extrusion-opacity": 0.72
      }
    },
    {
      "id": "road-label",
      "type": "symbol",
      "source": "openmaptiles",
      "source-layer": "transportation_name",
      "minzoom": 14,
      "layout": {
        "symbol-placement": "line",
        "text-field": ["coalesce", ["get", "name:latin"], ["get", "name"]],
        "text-font": ["Noto Sans Regular"],
        "text-size": ["interpolate", ["linear"], ["zoom"], 14, 10, 18, 13],
        "text-max-angle": 35
      },
      "paint": {
        "text-color": "#7D88A0",
        "text-halo-color": "#06070A",
        "text-halo-width": 1.4
      }
    }
  ]
}
""".trimIndent()

/**
 * Full-bleed Tesla / Obsidian 3D monochrome vector road map backdrop rendered behind the 3D Kia Rio stage.
 * - Uses MapLibre GL Native (OpenGL ES, textureMode) + OpenFreeMap OpenMapTiles vector tiles (no API key or GMS).
 * - Automatically pauses rendering when swiped away from the Home page or backgrounded to save HU RAM/GPU.
 */
@Composable
fun LiveRoadMapBackdrop(
    latitude: Double?,
    longitude: Double?,
    bearingDeg: Float,
    hasBearing: Boolean,
    speedKmh: Int,
    isSimulatorMode: Boolean,
    isPageVisible: Boolean,
    isIdLang: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    remember(context) {
        runCatching { MapLibre.getInstance(context.applicationContext) }
    }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var mapLibreRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var hasSnappedInitialCamera by remember { mutableStateOf(false) }
    val simRoute by SimulatedMapDriveController.state.collectAsState()
    val usingSimRoute = isSimulatorMode &&
        simRoute.activePresetId != null &&
        simRoute.lat != null &&
        simRoute.lng != null

    LaunchedEffect(simRoute.activePresetId) {
        if (simRoute.activePresetId != null) {
            hasSnappedInitialCamera = false
        }
    }

    // Indoor simulator driving preview state (advances smoothly when Simulator Mode is moving without a chosen route)
    var simLat by remember { mutableDoubleStateOf(latitude ?: FALLBACK_LAT) }
    var simLng by remember { mutableDoubleStateOf(longitude ?: FALLBACK_LNG) }
    var simBearing by remember { mutableFloatStateOf(if (hasBearing) bearingDeg else FALLBACK_BEARING) }

    val latestSpeed by rememberUpdatedState(speedKmh)
    LaunchedEffect(isSimulatorMode, isPageVisible, usingSimRoute) {
        if (!isSimulatorMode || usingSimRoute) return@LaunchedEffect
        simLat = latitude ?: FALLBACK_LAT
        simLng = longitude ?: FALLBACK_LNG
        simBearing = if (hasBearing) bearingDeg else FALLBACK_BEARING
        while (isSimulatorMode && isPageVisible && !usingSimRoute) {
            delay(200L)
            val spd = latestSpeed
            if (spd > 0) {
                val meters = (spd / 3.6) * 0.2
                val rad = Math.toRadians(simBearing.toDouble())
                val dLat = (meters * cos(rad)) / 111_320.0
                val cosLat = cos(Math.toRadians(simLat)).coerceAtLeast(0.2)
                val dLng = (meters * sin(rad)) / (111_320.0 * cosLat)
                simLat += dLat
                simLng += dLng
            }
        }
    }

    val effectiveLat = when {
        usingSimRoute -> simRoute.lat ?: FALLBACK_LAT
        isSimulatorMode -> simLat
        else -> latitude ?: FALLBACK_LAT
    }
    val effectiveLng = when {
        usingSimRoute -> simRoute.lng ?: FALLBACK_LNG
        isSimulatorMode -> simLng
        else -> longitude ?: FALLBACK_LNG
    }
    val effectiveBearing = when {
        usingSimRoute -> simRoute.bearingDeg
        isSimulatorMode -> simBearing
        hasBearing -> bearingDeg
        else -> FALLBACK_BEARING
    }

    val mapView = remember {
        val options = MapLibreMapOptions.createFromAttributes(context, null)
            .textureMode(true)
        MapView(context, options).apply {
            setBackgroundColor(AndroidColor.parseColor("#06070A"))
            runCatching { onCreate(null) }
        }
    }

    var isResumed by remember { mutableStateOf(false) }
    var isStarted by remember { mutableStateOf(false) }

    fun syncMapVisibility(foreground: Boolean, pageVisible: Boolean) {
        val shouldRun = foreground && pageVisible
        if (shouldRun) {
            if (!isStarted) {
                runCatching { mapView.onStart() }
                isStarted = true
            }
            if (!isResumed) {
                runCatching { mapView.onResume() }
                isResumed = true
            }
        } else {
            if (isResumed) {
                runCatching { mapView.onPause() }
                isResumed = false
            }
            if (!foreground && isStarted) {
                runCatching { mapView.onStop() }
                isStarted = false
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            val active = event.targetState.isAtLeast(Lifecycle.State.RESUMED)
            when (event) {
                Lifecycle.Event.ON_START,
                Lifecycle.Event.ON_RESUME -> syncMapVisibility(foreground = true, pageVisible = isPageVisible)
                Lifecycle.Event.ON_PAUSE -> syncMapVisibility(foreground = false, pageVisible = isPageVisible)
                Lifecycle.Event.ON_STOP -> syncMapVisibility(foreground = false, pageVisible = false)
                else -> if (active) syncMapVisibility(foreground = true, pageVisible = isPageVisible)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        syncMapVisibility(
            foreground = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
            pageVisible = isPageVisible
        )
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (isResumed) {
                runCatching { mapView.onPause() }
                isResumed = false
            }
            if (isStarted) {
                runCatching { mapView.onStop() }
                isStarted = false
            }
            runCatching { mapView.onDestroy() }
            mapLibreRef = null
            styleReady = false
        }
    }

    LaunchedEffect(isPageVisible) {
        val fg = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        syncMapVisibility(foreground = fg, pageVisible = isPageVisible)
    }

    // Load dark Tesla-Obsidian style once MapLibreMap instance is ready
    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            mapLibreRef = map
            map.uiSettings.apply {
                setAllGesturesEnabled(false)
                isCompassEnabled = false
                isLogoEnabled = false
                isAttributionEnabled = false
                isQuickZoomGesturesEnabled = false
            }
            map.setStyle(Style.Builder().fromJson(TESLA_OBSIDIAN_STYLE_JSON)) {
                styleReady = true
            }
        }
    }

    // Speed-adaptive tilted 3D driving camera positioned so the car wheels sit over the GPS point
    LaunchedEffect(
        mapLibreRef,
        styleReady,
        isPageVisible,
        viewportSize,
        effectiveLat,
        effectiveLng,
        effectiveBearing,
        speedKmh,
        isSimulatorMode,
        usingSimRoute
    ) {
        val map = mapLibreRef ?: return@LaunchedEffect
        if (!styleReady || !isPageVisible || viewportSize.height <= 0) return@LaunchedEffect

        val zoom = when {
            speedKmh <= 15 -> 19.0
            speedKmh <= 55 -> 18.3
            else -> 17.5
        }
        val tilt = if (speedKmh <= 3) 54.0 else 57.0
        val topPaddingPx = (viewportSize.height * 0.30).coerceAtLeast(0.0)

        val camPos = CameraPosition.Builder()
            .target(LatLng(effectiveLat, effectiveLng))
            .zoom(zoom)
            .tilt(tilt)
            .bearing(effectiveBearing.toDouble())
            .padding(doubleArrayOf(0.0, topPaddingPx, 0.0, 0.0))
            .build()

        val update = CameraUpdateFactory.newCameraPosition(camPos)
        if (!hasSnappedInitialCamera) {
            map.moveCamera(update)
            hasSnappedInitialCamera = true
        } else {
            val durationMs = when {
                usingSimRoute -> 180
                isSimulatorMode -> 220
                else -> 850
            }
            map.easeCamera(update, durationMs)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF06070A))
            .onSizeChanged { viewportSize = it }
    ) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize()
        )

        // Focused center-stage vignettes: outer screen edges fade completely to solid obsidian black (#050608)
        // so the live 3D road map stays framed strictly around the car and road ahead.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Top fade to solid black behind TopObsidianBar & upper horizon
            drawRect(
                brush = Brush.verticalGradient(
                    0.00f to Color(0xFF050608),
                    0.14f to Color(0xFF050608),
                    0.25f to Color(0xFF050608).copy(alpha = 0.68f),
                    0.38f to Color.Transparent
                ),
                size = size
            )

            // Left edge fade to solid black behind speedometer/door panel
            drawRect(
                brush = Brush.horizontalGradient(
                    0.00f to Color(0xFF050608),
                    0.22f to Color(0xFF050608),
                    0.30f to Color(0xFF050608).copy(alpha = 0.60f),
                    0.39f to Color.Transparent
                ),
                size = size
            )

            // Right edge fade to solid black behind engine telemetry panel
            drawRect(
                brush = Brush.horizontalGradient(
                    0.61f to Color.Transparent,
                    0.70f to Color(0xFF050608).copy(alpha = 0.60f),
                    0.78f to Color(0xFF050608),
                    1.00f to Color(0xFF050608)
                ),
                size = size
            )

            // Bottom fade to solid black below the car / into dock area
            drawRect(
                brush = Brush.verticalGradient(
                    0.78f to Color.Transparent,
                    0.88f to Color(0xFF050608).copy(alpha = 0.78f),
                    0.95f to Color(0xFF050608),
                    1.00f to Color(0xFF050608)
                ),
                size = size
            )
        }

        if (usingSimRoute) {
            val pct = (simRoute.progressFraction * 100f).toInt().coerceIn(0, 100)
            val statusLabel = when {
                simRoute.arrivedAtDestination -> "Sampai di B"
                simRoute.isPlaying -> "$pct%"
                else -> "Siap di A"
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.84f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "SIM · ${simRoute.activeTitle} · $statusLabel",
                    color = if (simRoute.arrivedAtDestination) ObsidianColors.EmeraldNominal else ObsidianColors.PureSilver,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else if (latitude == null && !isSimulatorMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.84f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isIdLang) "Menunggu GPS..." else "Waiting for GPS...",
                    color = ObsidianColors.AmberCaution,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Text(
            text = "© OpenStreetMap",
            color = Color.White.copy(alpha = 0.35f),
            fontSize = 9.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 6.dp)
        )
    }
}
