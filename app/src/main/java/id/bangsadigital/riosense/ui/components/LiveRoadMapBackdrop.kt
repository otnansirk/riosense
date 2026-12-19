package id.bangsadigital.riosense.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.GestureDetector
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import id.bangsadigital.riosense.data.AheadPoiAlert
import id.bangsadigital.riosense.data.AheadPoiSlots
import id.bangsadigital.riosense.data.LiveMapNavigationEngine
import id.bangsadigital.riosense.data.LiveMapPoiEngine
import id.bangsadigital.riosense.data.PoiRoadSide
import id.bangsadigital.riosense.data.SimulatedMapDriveController
import id.bangsadigital.riosense.model.MapPoiCategory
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
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.VectorSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Default fallback road (Jl. M.H. Thamrin, Jakarta) before first GPS lock
private const val FALLBACK_LAT = -6.193125
private const val FALLBACK_LNG = 106.823214
private const val FALLBACK_BEARING = 0f

private const val POI_SOURCE_ID = "riosense-poi-source"
private const val POI_LAYER_ID = "riosense-poi-layer"
private const val ROUTE_SOURCE_ID = "riosense-route-source"
private const val ROUTE_CASING_LAYER_ID = "riosense-route-casing-layer"
private const val ROUTE_LINE_LAYER_ID = "riosense-route-line-layer"
private const val ROUTE_DEST_SOURCE_ID = "riosense-route-dest-source"
private const val ROUTE_DEST_LAYER_ID = "riosense-route-dest-layer"
private const val ROUTE_DEST_ICON_ID = "riosense-route-dest-icon"
private const val CAR_PIN_SOURCE_ID = "riosense-car-pin-source"
private const val CAR_PIN_ARROW_LAYER_ID = "riosense-car-pin-arrow-layer"
private const val CAR_PIN_BADGE_LAYER_ID = "riosense-car-pin-badge-layer"
private const val CAR_PIN_ARROW_ICON_ID = "riosense-car-pin-arrow-icon"
private const val CAR_PIN_BADGE_ICON_ID = "riosense-car-pin-badge-icon"

private fun createPoiPinBitmap(category: MapPoiCategory): Bitmap {
    val size = 56
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val cx = size * 0.5f
    val cy = size * 0.5f
    val radius = size * 0.41f
    val steelRimColor = AndroidColor.parseColor("#8B97AD")
    val glyphSilverColor = AndroidColor.parseColor("#EEF2F8")

    // Soft outer drop halo
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(120, 0, 0, 0)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy + 1.5f, radius + 2.5f, haloPaint)

    // Obsidian circular fill
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(244, 15, 19, 27)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, radius, bgPaint)

    // Calm brushed-steel rim (no neon glare)
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = steelRimColor
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
    }
    canvas.drawCircle(cx, cy, radius - 1.0f, borderPaint)

    // Crisp monochrome vector icon inside the pin
    val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = glyphSilverColor
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val fillGlyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = glyphSilverColor
        style = Paint.Style.FILL
    }

    when (category) {
        MapPoiCategory.FUEL -> {
            // Minimalist fuel dispenser + nozzle hose
            canvas.drawRoundRect(RectF(cx - 8f, cy - 10f, cx + 4f, cy + 10f), 2.5f, 2.5f, glyphPaint)
            canvas.drawRect(cx - 5f, cy - 7f, cx + 1f, cy - 2f, fillGlyph)
            val hose = AndroidPath().apply {
                moveTo(cx + 4f, cy - 2f)
                lineTo(cx + 8.5f, cy - 2f)
                lineTo(cx + 8.5f, cy + 7f)
                lineTo(cx + 5.5f, cy + 7f)
            }
            canvas.drawPath(hose, glyphPaint)
        }
        MapPoiCategory.MINIMARKET -> {
            // Minimalist store front / basket
            canvas.drawRoundRect(RectF(cx - 9f, cy - 3f, cx + 9f, cy + 9f), 2f, 2f, glyphPaint)
            val awning = AndroidPath().apply {
                moveTo(cx - 11f, cy - 3f)
                lineTo(cx - 8f, cy - 9f)
                lineTo(cx + 8f, cy - 9f)
                lineTo(cx + 11f, cy - 3f)
                close()
            }
            canvas.drawPath(awning, glyphPaint)
            canvas.drawRect(RectF(cx - 2.5f, cy + 2f, cx + 2.5f, cy + 9f), fillGlyph)
        }
        MapPoiCategory.MOSQUE -> {
            // Minimalist dome + spire
            val dome = AndroidPath().apply {
                moveTo(cx - 9f, cy + 3f)
                quadTo(cx - 9f, cy - 6f, cx, cy - 8f)
                quadTo(cx + 9f, cy - 6f, cx + 9f, cy + 3f)
                close()
            }
            canvas.drawPath(dome, glyphPaint)
            canvas.drawLine(cx, cy - 8f, cx, cy - 12f, glyphPaint)
            canvas.drawLine(cx - 10f, cy + 8f, cx + 10f, cy + 8f, glyphPaint)
            canvas.drawLine(cx - 6f, cy + 3f, cx - 6f, cy + 8f, glyphPaint)
            canvas.drawLine(cx + 6f, cy + 3f, cx + 6f, cy + 8f, glyphPaint)
        }
        MapPoiCategory.REST_AREA -> {
            // Minimalist coffee cup + steam
            canvas.drawRoundRect(RectF(cx - 8f, cy - 3f, cx + 5f, cy + 9f), 3f, 3f, glyphPaint)
            canvas.drawArc(RectF(cx + 3.5f, cy - 1f, cx + 10f, cy + 5.5f), -90f, 180f, false, glyphPaint)
            canvas.drawLine(cx - 4f, cy - 7f, cx - 3f, cy - 11f, glyphPaint)
            canvas.drawLine(cx + 1f, cy - 7f, cx + 2f, cy - 11f, glyphPaint)
        }
        MapPoiCategory.WORKSHOP -> {
            // Minimalist wrench
            canvas.drawLine(cx - 7f, cy + 7f, cx + 4f, cy - 4f, glyphPaint)
            canvas.drawCircle(cx + 5.5f, cy - 5.5f, 4.2f, glyphPaint)
            canvas.drawCircle(cx - 7.5f, cy + 7.5f, 2.2f, fillGlyph)
        }
    }

    return bmp
}

internal fun createDestPinBitmap(): Bitmap {
    val size = 60
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val cx = size * 0.5f
    val cy = size * 0.5f
    val radius = size * 0.41f
    val steelRimColor = AndroidColor.parseColor("#7FA8D9")
    val glyphSilverColor = AndroidColor.parseColor("#E6ECF5")

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(145, 0, 0, 0)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy + 1.5f, radius + 3f, haloPaint)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(242, 13, 16, 23)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, radius, bgPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = steelRimColor
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
    }
    canvas.drawCircle(cx, cy, radius - 1.1f, borderPaint)

    val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = glyphSilverColor
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    // Minimalist monochrome destination flag
    canvas.drawLine(cx - 5.5f, cy - 10f, cx - 5.5f, cy + 10f, glyphPaint)
    val flag = AndroidPath().apply {
        moveTo(cx - 5.5f, cy - 9.5f)
        lineTo(cx + 8.5f, cy - 5.5f)
        lineTo(cx - 5.5f, cy - 0.5f)
        close()
    }
    canvas.drawPath(flag, glyphPaint)
    return bmp
}

private fun createCarBadgePinBitmap(context: Context): Bitmap {
    val w = 104
    val h = 132
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val cx = 52f
    val cy = 48f
    val r = 40f
    val tipY = 122f

    val angleRad = Math.toRadians(34.0)
    val cosA = cos(angleRad).toFloat()
    val sinA = sin(angleRad).toFloat()
    val rx = cx + r * cosA
    val ry = cy + r * sinA
    val lx = cx - r * cosA
    val ly = ry
    val t = 22f

    val teardrop = AndroidPath().apply {
        arcTo(RectF(cx - r, cy - r, cx + r, cy + r), 34f, -248f, true)
        cubicTo(lx + t * sinA, ly + t * cosA, cx - 9f, tipY - 14f, cx, tipY)
        cubicTo(cx + 9f, tipY - 14f, rx - t * sinA, ry + t * cosA, rx, ry)
        close()
    }

    // Soft elliptical ground contact shadow under the bottom tip
    val groundShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(155, 0, 0, 0)
        style = Paint.Style.FILL
    }
    canvas.drawOval(RectF(cx - 17f, tipY - 3f, cx + 17f, tipY + 6.5f), groundShadowPaint)

    // Subtle outer drop halo around the inverted teardrop silhouette
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(120, 0, 0, 0)
        style = Paint.Style.STROKE
        strokeWidth = 6f
        strokeJoin = Paint.Join.ROUND
    }
    canvas.drawPath(teardrop, haloPaint)

    // Deep Obsidian fill
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(246, 15, 19, 27)
        style = Paint.Style.FILL
    }
    canvas.drawPath(teardrop, bgPaint)

    val decoded = runCatching {
        context.assets.open("car_sequences/turntable_360/turntable_072.png").use { stream ->
            val opts = BitmapFactory.Options().apply {
                inSampleSize = 4
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeStream(stream, null, opts)
        }
    }.getOrNull()

    if (decoded != null) {
        val bw = decoded.width
        val bh = decoded.height
        val pixels = IntArray(bw * bh)
        decoded.getPixels(pixels, 0, bw, 0, 0, bw, bh)
        var minX = bw
        var minY = bh
        var maxX = -1
        var maxY = -1
        for (py in 0 until bh) {
            val rowOffset = py * bw
            for (px in 0 until bw) {
                val alpha = (pixels[rowOffset + px] ushr 24) and 0xFF
                if (alpha > 18) {
                    if (px < minX) minX = px
                    if (px > maxX) maxX = px
                    if (py < minY) minY = py
                    if (py > maxY) maxY = py
                }
            }
        }
        val srcRect = if (maxX >= minX && maxY >= minY) {
            Rect(minX, minY, maxX + 1, maxY + 1)
        } else {
            Rect(0, 0, bw, bh)
        }

        val clipPath = AndroidPath().apply {
            addCircle(cx, cy, 35.5f, AndroidPath.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)
        val trimAspect = srcRect.width().toFloat() / srcRect.height().coerceAtLeast(1).toFloat()
        val maxW = 66f
        val maxH = 58f
        val drawW: Float
        val drawH: Float
        if (maxW / maxH > trimAspect) {
            drawH = maxH
            drawW = drawH * trimAspect
        } else {
            drawW = maxW
            drawH = drawW / trimAspect
        }
        val destRect = RectF(
            cx - drawW * 0.5f,
            cy - drawH * 0.5f + 1f,
            cx + drawW * 0.5f,
            cy + drawH * 0.5f + 1f
        )
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(decoded, srcRect, destRect, bmpPaint)
        canvas.restore()
        decoded.recycle()
    }

    // Crisp brushed-steel inverted-teardrop rim
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#A8B5C9")
        style = Paint.Style.STROKE
        strokeWidth = 3.0f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    canvas.drawPath(teardrop, rimPaint)
    return bmp
}

private fun createCarHeadingArrowBitmap(): Bitmap {
    val size = 240
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val cx = 120f
    val cy = 132f

    // Strong luminous sky-blue glow projected ahead on the road plane
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx,
            cy - 26f,
            110f,
            intArrayOf(
                AndroidColor.argb(165, 56, 189, 248),
                AndroidColor.argb(72, 56, 189, 248),
                AndroidColor.TRANSPARENT
            ),
            floatArrayOf(0.0f, 0.50f, 1.0f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawCircle(cx, cy - 26f, 110f, glowPaint)

    // Bold GPS ground anchor beacon where the teardrop tip touches down
    val ringFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(125, 56, 189, 248)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 30f, ringFillPaint)
    val ringStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#7DD3FC")
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
    }
    canvas.drawCircle(cx, cy, 30f, ringStrokePaint)

    // Large, bold directional arrow pointing North (0°) ahead of center
    val arrowPath = AndroidPath().apply {
        moveTo(cx, 8f)
        lineTo(cx + 64f, 118f)
        lineTo(cx, 90f)
        lineTo(cx - 64f, 118f)
        close()
    }

    val outerGlowStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(125, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeWidth = 20f
        strokeJoin = Paint.Join.ROUND
    }
    canvas.drawPath(arrowPath, outerGlowStrokePaint)

    val casingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#06070A")
        style = Paint.Style.STROKE
        strokeWidth = 6.5f
        strokeJoin = Paint.Join.ROUND
    }
    canvas.drawPath(arrowPath, casingPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(
            cx,
            8f,
            cx,
            118f,
            intArrayOf(
                AndroidColor.parseColor("#F0F9FF"),
                AndroidColor.parseColor("#38BDF8"),
                AndroidColor.parseColor("#0284C7")
            ),
            floatArrayOf(0.0f, 0.45f, 1.0f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawPath(arrowPath, fillPaint)

    val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#BAE6FD")
        style = Paint.Style.STROKE
        strokeWidth = 3.6f
        strokeJoin = Paint.Join.ROUND
    }
    canvas.drawPath(arrowPath, innerBorderPaint)

    val spinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#F0F9FF")
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
        strokeCap = Paint.Cap.ROUND
    }
    canvas.drawLine(cx, 20f, cx, 78f, spinePaint)
    return bmp
}

internal val LIVE_MAP_OBSIDIAN_STYLE_JSON = """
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
    },
    {
      "id": "poi-source-keeper",
      "type": "circle",
      "source": "openmaptiles",
      "source-layer": "poi",
      "minzoom": 13,
      "paint": {
        "circle-radius": 0.1,
        "circle-opacity": 0.0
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
    enabledPoiCategories: Set<MapPoiCategory>,
    modifier: Modifier = Modifier,
    isExpanded: Boolean = false,
    expandProgress: Float = 0f,
    isUserExploring: Boolean = false,
    onUserExploringChange: (Boolean) -> Unit = {},
    zoomCommand: Pair<Long, Double>? = null,
    recenterTrigger: Long = 0L,
    onRequestCollapse: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestIsExpanded by rememberUpdatedState(isExpanded)
    val latestOnUserExploringChange by rememberUpdatedState(onUserExploringChange)
    val latestOnRequestCollapse by rememberUpdatedState(onRequestCollapse)

    remember(context) {
        runCatching { MapLibre.getInstance(context.applicationContext) }
    }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var mapLibreRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var hasSnappedInitialCamera by remember { mutableStateOf(false) }
    var aheadSlots by remember { mutableStateOf(AheadPoiSlots()) }
    val navState by LiveMapNavigationEngine.state.collectAsState()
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
        val doubleTapDetector = GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    if (latestIsExpanded) {
                        latestOnRequestCollapse()
                        return true
                    }
                    return false
                }
            }
        )
        mapView.setOnTouchListener { _, event ->
            if (latestIsExpanded) {
                doubleTapDetector.onTouchEvent(event)
            }
            false
        }
        mapView.getMapAsync { map ->
            mapLibreRef = map
            map.uiSettings.apply {
                setAllGesturesEnabled(false)
                isCompassEnabled = false
                isLogoEnabled = false
                isAttributionEnabled = false
                isQuickZoomGesturesEnabled = false
            }
            map.addOnCameraMoveStartedListener { reason ->
                if (latestIsExpanded && reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                    latestOnUserExploringChange(true)
                }
            }
            map.setStyle(Style.Builder().fromJson(LIVE_MAP_OBSIDIAN_STYLE_JSON)) { style ->
                MapPoiCategory.entries.forEach { category ->
                    style.addImage(LiveMapPoiEngine.iconIdFor(category), createPoiPinBitmap(category))
                }
                style.addImage(ROUTE_DEST_ICON_ID, createDestPinBitmap())
                if (style.getSource(ROUTE_SOURCE_ID) == null) {
                    style.addSource(GeoJsonSource(ROUTE_SOURCE_ID))
                }
                if (style.getLayer(ROUTE_CASING_LAYER_ID) == null) {
                    val casingLayer = LineLayer(ROUTE_CASING_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                        PropertyFactory.lineColor("#1D4ED8"),
                        PropertyFactory.lineOpacity(0.55f),
                        PropertyFactory.lineBlur(3.5f),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                        PropertyFactory.lineWidth(
                            Expression.interpolate(
                                Expression.exponential(1.5f),
                                Expression.zoom(),
                                Expression.stop(10, 10f),
                                Expression.stop(16, 26f),
                                Expression.stop(19, 44f),
                                Expression.stop(21, 66f)
                            )
                        )
                    )
                    if (style.getLayer("road-label") != null) {
                        style.addLayerBelow(casingLayer, "road-label")
                    } else {
                        style.addLayer(casingLayer)
                    }
                }
                if (style.getLayer(ROUTE_LINE_LAYER_ID) == null) {
                    val routeLayer = LineLayer(ROUTE_LINE_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                        PropertyFactory.lineColor("#38BDF8"),
                        PropertyFactory.lineOpacity(1.0f),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                        PropertyFactory.lineWidth(
                            Expression.interpolate(
                                Expression.exponential(1.5f),
                                Expression.zoom(),
                                Expression.stop(10, 5f),
                                Expression.stop(16, 13f),
                                Expression.stop(19, 22f),
                                Expression.stop(21, 34f)
                            )
                        )
                    )
                    if (style.getLayer("road-label") != null) {
                        style.addLayerBelow(routeLayer, "road-label")
                    } else {
                        style.addLayerAbove(routeLayer, ROUTE_CASING_LAYER_ID)
                    }
                }
                if (style.getSource(POI_SOURCE_ID) == null) {
                    style.addSource(GeoJsonSource(POI_SOURCE_ID))
                }
                if (style.getLayer(POI_LAYER_ID) == null) {
                    style.addLayer(
                        SymbolLayer(POI_LAYER_ID, POI_SOURCE_ID).withProperties(
                            PropertyFactory.iconImage(Expression.get("icon")),
                            PropertyFactory.iconSize(0.78f),
                            PropertyFactory.iconAllowOverlap(true),
                            PropertyFactory.iconIgnorePlacement(false),
                            PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
                            PropertyFactory.textField(Expression.get("label")),
                            PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
                            PropertyFactory.textSize(10.0f),
                            PropertyFactory.textColor("#E2E8F0"),
                            PropertyFactory.textHaloColor("#06070A"),
                            PropertyFactory.textHaloWidth(1.4f),
                            PropertyFactory.textOffset(arrayOf(0f, 1.55f)),
                            PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                            PropertyFactory.textOptional(true)
                        )
                    )
                }
                if (style.getSource(ROUTE_DEST_SOURCE_ID) == null) {
                    style.addSource(GeoJsonSource(ROUTE_DEST_SOURCE_ID))
                }
                if (style.getLayer(ROUTE_DEST_LAYER_ID) == null) {
                    val destLayer = SymbolLayer(ROUTE_DEST_LAYER_ID, ROUTE_DEST_SOURCE_ID).withProperties(
                        PropertyFactory.iconImage(ROUTE_DEST_ICON_ID),
                        PropertyFactory.iconSize(0.84f),
                        PropertyFactory.iconAllowOverlap(true),
                        PropertyFactory.iconIgnorePlacement(true),
                        PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
                        PropertyFactory.textField(Expression.get("label")),
                        PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
                        PropertyFactory.textSize(10.5f),
                        PropertyFactory.textColor("#E6ECF5"),
                        PropertyFactory.textHaloColor("#06070A"),
                        PropertyFactory.textHaloWidth(1.5f),
                        PropertyFactory.textOffset(arrayOf(0f, 1.65f)),
                        PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                        PropertyFactory.textOptional(true)
                    )
                    style.addLayerAbove(destLayer, POI_LAYER_ID)
                }
                style.addImage(CAR_PIN_ARROW_ICON_ID, createCarHeadingArrowBitmap())
                style.addImage(CAR_PIN_BADGE_ICON_ID, createCarBadgePinBitmap(context))
                if (style.getSource(CAR_PIN_SOURCE_ID) == null) {
                    style.addSource(GeoJsonSource(CAR_PIN_SOURCE_ID))
                }
                if (style.getLayer(CAR_PIN_ARROW_LAYER_ID) == null) {
                    style.addLayerAbove(
                        SymbolLayer(CAR_PIN_ARROW_LAYER_ID, CAR_PIN_SOURCE_ID).withProperties(
                            PropertyFactory.iconImage(CAR_PIN_ARROW_ICON_ID),
                            PropertyFactory.iconSize(1.14f),
                            PropertyFactory.iconRotate(Expression.get("bearing")),
                            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                            PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
                            PropertyFactory.iconAllowOverlap(true),
                            PropertyFactory.iconIgnorePlacement(true)
                        ),
                        ROUTE_DEST_LAYER_ID
                    )
                }
                if (style.getLayer(CAR_PIN_BADGE_LAYER_ID) == null) {
                    style.addLayerAbove(
                        SymbolLayer(CAR_PIN_BADGE_LAYER_ID, CAR_PIN_SOURCE_ID).withProperties(
                            PropertyFactory.iconImage(CAR_PIN_BADGE_ICON_ID),
                            PropertyFactory.iconSize(0.76f),
                            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
                            PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
                            PropertyFactory.iconAllowOverlap(true),
                            PropertyFactory.iconIgnorePlacement(true)
                        ),
                        CAR_PIN_ARROW_LAYER_ID
                    )
                }
                styleReady = true
            }
        }
    }

    LaunchedEffect(mapLibreRef, isExpanded) {
        val map = mapLibreRef ?: return@LaunchedEffect
        map.uiSettings.apply {
            isScrollGesturesEnabled = isExpanded
            isZoomGesturesEnabled = isExpanded
            isRotateGesturesEnabled = isExpanded
            isTiltGesturesEnabled = isExpanded
            isDoubleTapGesturesEnabled = false
            isQuickZoomGesturesEnabled = isExpanded
        }
    }

    LaunchedEffect(zoomCommand?.first, mapLibreRef, styleReady) {
        val cmd = zoomCommand ?: return@LaunchedEffect
        val map = mapLibreRef ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        latestOnUserExploringChange(true)
        val currentZoom = map.cameraPosition.zoom
        val targetZoom = (currentZoom + cmd.second).coerceIn(3.5, 20.5)
        map.easeCamera(CameraUpdateFactory.zoomTo(targetZoom), 240)
    }

    LaunchedEffect(recenterTrigger) {
        if (recenterTrigger > 0L) {
            latestOnUserExploringChange(false)
        }
    }

    // Speed-adaptive tilted 3D driving camera positioned so the car wheels sit over the GPS point
    val hasLiveMapBottomHud = navState.active || navState.isLoading
    var prevCameraExpanded by remember { mutableStateOf(isExpanded) }
    var prevCameraExploring by remember { mutableStateOf(isUserExploring) }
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
        usingSimRoute,
        hasLiveMapBottomHud,
        isExpanded,
        isUserExploring,
        recenterTrigger
    ) {
        val map = mapLibreRef ?: return@LaunchedEffect
        if (!styleReady || !isPageVisible || viewportSize.height <= 0) return@LaunchedEffect
        if (isExpanded && isUserExploring) {
            prevCameraExpanded = isExpanded
            prevCameraExploring = true
            return@LaunchedEffect
        }

        val transitioningMode = prevCameraExpanded != isExpanded || (prevCameraExploring && !isUserExploring)
        prevCameraExpanded = isExpanded
        prevCameraExploring = isUserExploring

        val zoom = if (isExpanded) {
            when {
                speedKmh <= 15 -> 18.2
                speedKmh <= 55 -> 17.5
                else -> 16.8
            }
        } else {
            when {
                speedKmh <= 15 -> 19.0
                speedKmh <= 55 -> 18.3
                else -> 17.5
            }
        }
        val tilt = if (isExpanded) 52.0 else if (speedKmh <= 3) 54.0 else 57.0
        val topPaddingPx = (viewportSize.height * if (hasLiveMapBottomHud) 0.27 else 0.30).coerceAtLeast(0.0)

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
                transitioningMode -> 420
                usingSimRoute -> 180
                isSimulatorMode -> 220
                else -> 850
            }
            map.easeCamera(update, durationMs)
        }
    }

    LaunchedEffect(
        mapLibreRef,
        styleReady,
        isExpanded,
        isUserExploring,
        effectiveLat,
        effectiveLng,
        effectiveBearing
    ) {
        val style = mapLibreRef?.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        val src = style.getSourceAs<GeoJsonSource>(CAR_PIN_SOURCE_ID) ?: return@LaunchedEffect
        if (isExpanded && isUserExploring) {
            val feat = Feature.fromGeometry(Point.fromLngLat(effectiveLng, effectiveLat)).apply {
                addNumberProperty("bearing", effectiveBearing.toDouble())
            }
            src.setGeoJson(FeatureCollection.fromFeatures(arrayOf(feat)))
        } else {
            src.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        }
    }

    // Track car progress along the active navigation route & sync illuminated GeoJSON ribbon + destination pin
    LaunchedEffect(navState.active, navState.isLoading, effectiveLat, effectiveLng, speedKmh) {
        if (navState.active && !navState.isLoading) {
            LiveMapNavigationEngine.updateCarPosition(effectiveLat, effectiveLng, speedKmh)
        }
    }

    LaunchedEffect(
        mapLibreRef,
        styleReady,
        navState.active,
        navState.remainingPoints,
        navState.destinationLat,
        navState.destinationLng,
        navState.destinationName
    ) {
        val style = mapLibreRef?.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        if (navState.active) {
            style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE_ID)
                ?.setGeoJson(LiveMapNavigationEngine.buildRouteGeoJson(navState.remainingPoints))
            style.getSourceAs<GeoJsonSource>(ROUTE_DEST_SOURCE_ID)
                ?.setGeoJson(
                    LiveMapNavigationEngine.buildDestGeoJson(
                        lat = navState.destinationLat,
                        lng = navState.destinationLng,
                        label = navState.destinationName
                    )
                )
        } else {
            style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE_ID)
                ?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            style.getSourceAs<GeoJsonSource>(ROUTE_DEST_SOURCE_ID)
                ?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        }
    }

    // Zero-network local POI scanner: reads decoded OpenMapTiles "poi" vector features, renders pins
    // onto GeoJsonSource, and populates sleek Left / Right "Ahead" floating pills.
    val latestLat by rememberUpdatedState(effectiveLat)
    val latestLng by rememberUpdatedState(effectiveLng)
    val latestBearing by rememberUpdatedState(effectiveBearing)
    val latestNavActive by rememberUpdatedState(navState.active)
    val latestRemainingPoints by rememberUpdatedState(navState.remainingPoints)
    LaunchedEffect(mapLibreRef, styleReady, isPageVisible, enabledPoiCategories) {
        val map = mapLibreRef ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect

        if (enabledPoiCategories.isEmpty()) {
            aheadSlots = AheadPoiSlots()
            map.style?.getSourceAs<GeoJsonSource>(POI_SOURCE_ID)
                ?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            return@LaunchedEffect
        }

        var lastPoiSignature: String? = null
        while (isPageVisible) {
            val style = map.style
            if (style != null) {
                val features = runCatching {
                    style.getSourceAs<VectorSource>("openmaptiles")
                        ?.querySourceFeatures(arrayOf("poi"), null)
                        .orEmpty()
                }.getOrDefault(emptyList())

                val pois = LiveMapPoiEngine.extractPoisFromFeatures(
                    features = features,
                    enabledCategories = enabledPoiCategories,
                    refLat = latestLat,
                    refLng = latestLng
                )
                val sig = pois.joinToString("|") { it.id }
                if (sig != lastPoiSignature) {
                    lastPoiSignature = sig
                    style.getSourceAs<GeoJsonSource>(POI_SOURCE_ID)
                        ?.setGeoJson(LiveMapPoiEngine.buildPoiGeoJson(pois))
                }
                aheadSlots = LiveMapPoiEngine.computeAheadPois(
                    pois = pois,
                    carLat = latestLat,
                    carLng = latestLng,
                    carBearingDeg = latestBearing,
                    routeAheadPoints = if (latestNavActive) latestRemainingPoints else emptyList()
                )
            }
            delay(450L)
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

        // Focused center-stage vignettes with animated mist-sweep when expanding to full map
        if (expandProgress < 0.995f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val p = expandProgress.coerceIn(0f, 1f)
                val curtainAlpha = (1f - p * 1.12f).coerceIn(0f, 1f)
                val edgeScale = (1f - 0.82f * p).coerceAtLeast(0.05f)
                val black = Color(0xFF050608)

                // Top fade sweeping up toward top edge
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to black.copy(alpha = curtainAlpha),
                        (0.14f * edgeScale) to black.copy(alpha = curtainAlpha),
                        (0.25f * edgeScale) to black.copy(alpha = 0.68f * curtainAlpha),
                        (0.38f * edgeScale) to Color.Transparent
                    ),
                    size = size
                )

                // Left edge fade sweeping toward left edge
                drawRect(
                    brush = Brush.horizontalGradient(
                        0.00f to black.copy(alpha = curtainAlpha),
                        (0.22f * edgeScale) to black.copy(alpha = curtainAlpha),
                        (0.30f * edgeScale) to black.copy(alpha = 0.60f * curtainAlpha),
                        (0.39f * edgeScale) to Color.Transparent
                    ),
                    size = size
                )

                // Right edge fade sweeping toward right edge
                drawRect(
                    brush = Brush.horizontalGradient(
                        (1f - 0.39f * edgeScale) to Color.Transparent,
                        (1f - 0.30f * edgeScale) to black.copy(alpha = 0.60f * curtainAlpha),
                        (1f - 0.22f * edgeScale) to black.copy(alpha = curtainAlpha),
                        1.00f to black.copy(alpha = curtainAlpha)
                    ),
                    size = size
                )

                // Bottom fade sweeping toward bottom edge
                drawRect(
                    brush = Brush.verticalGradient(
                        (1f - 0.22f * edgeScale) to Color.Transparent,
                        (1f - 0.12f * edgeScale) to black.copy(alpha = 0.78f * curtainAlpha),
                        (1f - 0.05f * edgeScale) to black.copy(alpha = curtainAlpha),
                        1.00f to black.copy(alpha = curtainAlpha)
                    ),
                    size = size
                )

                // Soft atmospheric mist wave sweeping outward across the stage
                if (p in 0.03f..0.95f) {
                    val mistAlpha = (sin(p * PI).toFloat() * 0.26f).coerceIn(0f, 0.26f)
                    val mistRadius = maxOf(w, h) * (0.28f + 0.85f * p)
                    val center = Offset(w * 0.5f, h * 0.5f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to Color.Transparent,
                            0.58f to Color(0xFF181E2B).copy(alpha = mistAlpha),
                            0.82f to Color(0xFF0B0E15).copy(alpha = mistAlpha * 0.7f),
                            1.0f to Color.Transparent,
                            center = center,
                            radius = mistRadius
                        ),
                        radius = mistRadius,
                        center = center
                    )
                }
            }
        }

        if (usingSimRoute && !navState.active) {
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
                    .clip(RoundedCornerShape(10.dp))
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
        } else if (latitude == null && !isSimulatorMode && !navState.active) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 42.dp)
                    .clip(RoundedCornerShape(10.dp))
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

        // Left / Right "Ahead" floating POI pills flanking the car at rear stoplamp level
        if (enabledPoiCategories.isNotEmpty() && !isUserExploring) {
            var lastLeft by remember { mutableStateOf<AheadPoiAlert?>(null) }
            var lastRight by remember { mutableStateOf<AheadPoiAlert?>(null) }
            if (aheadSlots.left != null) lastLeft = aheadSlots.left
            if (aheadSlots.right != null) lastRight = aheadSlots.right

            val poiRowBiasY by animateFloatAsState(
                targetValue = if (hasLiveMapBottomHud) 0.50f else 0.54f,
                animationSpec = tween(durationMillis = 260),
                label = "liveMapPoiRowBiasY"
            )

            Row(
                modifier = Modifier
                    .align(BiasAlignment(0f, poiRowBiasY))
                    .fillMaxWidth(0.52f)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = aheadSlots.left != null,
                        enter = fadeIn(tween(240)) + slideInHorizontally(tween(240)) { -it / 3 },
                        exit = fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { -it / 3 }
                    ) {
                        val alert = aheadSlots.left ?: lastLeft
                        if (alert != null) {
                            AheadPoiPill(alert = alert)
                        }
                    }
                }
                Spacer(modifier = Modifier.weight(0.95f))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = aheadSlots.right != null,
                        enter = fadeIn(tween(240)) + slideInHorizontally(tween(240)) { it / 3 },
                        exit = fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { it / 3 }
                    ) {
                        val alert = aheadSlots.right ?: lastRight
                        if (alert != null) {
                            AheadPoiPill(alert = alert)
                        }
                    }
                }
            }
        }

        Text(
            text = "© OpenStreetMap · Overture Maps",
            color = Color.White.copy(alpha = 0.35f),
            fontSize = 9.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 6.dp)
        )
    }
}

@Composable
private fun AheadPoiPill(
    alert: AheadPoiAlert,
    modifier: Modifier = Modifier
) {
    val arrow = when (alert.side) {
        PoiRoadSide.LEFT -> "↖"
        PoiRoadSide.RIGHT -> "↗"
        PoiRoadSide.AHEAD -> "↑"
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianColors.ObsidianPanel.copy(alpha = 0.88f))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PoiCategoryVectorIcon(
            category = alert.poi.category,
            tint = ObsidianColors.ChampagneAccent,
            modifier = Modifier.size(12.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = alert.poi.shortLabel,
            color = ObsidianColors.PureSilver,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "· ${alert.roundedMeters} m $arrow",
            color = ObsidianColors.ChampagneAccent,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun PoiCategoryVectorIcon(
    category: MapPoiCategory,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.25.dp.toPx()
        val strokeStyle = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (category) {
            MapPoiCategory.FUEL -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.14f, h * 0.12f),
                    size = Size(w * 0.46f, h * 0.76f),
                    cornerRadius = CornerRadius(w * 0.10f),
                    style = strokeStyle
                )
                drawRect(
                    color = tint,
                    topLeft = Offset(w * 0.24f, h * 0.24f),
                    size = Size(w * 0.26f, h * 0.22f)
                )
                val hose = Path().apply {
                    moveTo(w * 0.60f, h * 0.36f)
                    lineTo(w * 0.84f, h * 0.36f)
                    lineTo(w * 0.84f, h * 0.78f)
                    lineTo(w * 0.70f, h * 0.78f)
                }
                drawPath(path = hose, color = tint, style = strokeStyle)
            }
            MapPoiCategory.MINIMARKET -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.16f, h * 0.42f),
                    size = Size(w * 0.68f, h * 0.44f),
                    cornerRadius = CornerRadius(w * 0.08f),
                    style = strokeStyle
                )
                val awning = Path().apply {
                    moveTo(w * 0.08f, h * 0.42f)
                    lineTo(w * 0.20f, h * 0.16f)
                    lineTo(w * 0.80f, h * 0.16f)
                    lineTo(w * 0.92f, h * 0.42f)
                    close()
                }
                drawPath(path = awning, color = tint, style = strokeStyle)
                drawRect(
                    color = tint,
                    topLeft = Offset(w * 0.40f, h * 0.60f),
                    size = Size(w * 0.20f, h * 0.26f)
                )
            }
            MapPoiCategory.MOSQUE -> {
                val dome = Path().apply {
                    moveTo(w * 0.18f, h * 0.56f)
                    quadraticBezierTo(w * 0.18f, h * 0.24f, w * 0.50f, h * 0.18f)
                    quadraticBezierTo(w * 0.82f, h * 0.24f, w * 0.82f, h * 0.56f)
                    close()
                }
                drawPath(path = dome, color = tint, style = strokeStyle)
                drawLine(tint, Offset(w * 0.50f, h * 0.18f), Offset(w * 0.50f, h * 0.06f), stroke, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.14f, h * 0.84f), Offset(w * 0.86f, h * 0.84f), stroke, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.28f, h * 0.56f), Offset(w * 0.28f, h * 0.84f), stroke, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.72f, h * 0.56f), Offset(w * 0.72f, h * 0.84f), stroke, StrokeCap.Round)
            }
            MapPoiCategory.REST_AREA -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.16f, h * 0.36f),
                    size = Size(w * 0.52f, h * 0.50f),
                    cornerRadius = CornerRadius(w * 0.12f),
                    style = strokeStyle
                )
                drawArc(
                    color = tint,
                    startAngle = -90f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(w * 0.58f, h * 0.44f),
                    size = Size(w * 0.28f, h * 0.28f),
                    style = strokeStyle
                )
                drawLine(tint, Offset(w * 0.34f, h * 0.24f), Offset(w * 0.36f, h * 0.10f), stroke, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.52f, h * 0.24f), Offset(w * 0.54f, h * 0.10f), stroke, StrokeCap.Round)
            }
            MapPoiCategory.WORKSHOP -> {
                drawLine(tint, Offset(w * 0.18f, h * 0.82f), Offset(w * 0.62f, h * 0.38f), stroke * 1.15f, StrokeCap.Round)
                drawCircle(color = tint, radius = w * 0.17f, center = Offset(w * 0.72f, h * 0.28f), style = strokeStyle)
                drawCircle(color = tint, radius = w * 0.08f, center = Offset(w * 0.18f, h * 0.82f))
            }
        }
    }
}
