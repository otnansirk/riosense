package id.bangsadigital.riosense.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ORIGINAL: untouched. OBSIDIAN: uniform graphite tile, logo keeps its brand colour (iOS-18 dark-icon style).
 * MONO: uniform graphite tile with a silver logo. ICON_PACK: a third-party icon pack the user installed.
 */
enum class IconStyle { ORIGINAL, OBSIDIAN, MONO, ICON_PACK }

/**
 * Restyles every app icon to match RioSense — no per-app assets needed.
 *
 * Every styled icon is one rounded-square graphite tile. The logo comes from:
 * 1. Android 13+ monochrome ("themed icon") layer when available — tinted with the brand colour (OBSIDIAN)
 *    or silver (MONO).
 * 2. Other adaptive icons (Android 8+): the foreground logo layer. OBSIDIAN keeps its colours; a plain white
 *    logo on a coloured background (e.g. Spotify) is tinted with that background's brand colour instead.
 * 3. Legacy icons: the whole icon, scaled into the tile.
 */
object IconStyler {

    private const val PREFS = "riosense_persistent_state"
    private const val KEY_STYLE = "launcher_icon_style"
    private const val KEY_ICON_PACK = "launcher_icon_pack"

    private const val TILE_TOP = 0xFF22262E.toInt()
    private const val TILE_BOTTOM = 0xFF15181D.toInt()
    private const val LOGO_SILVER = 0xFFC9D0DA.toInt()
    private const val CORNER_FRACTION = 0.28f

    // Fresh install keeps the apps' original icons; styling is opt-in
    private val _style = MutableStateFlow(IconStyle.ORIGINAL)
    val style: StateFlow<IconStyle> = _style.asStateFlow()

    private val _iconPack = MutableStateFlow<String?>(null)
    /** Package of the chosen icon pack (used when style == ICON_PACK). */
    val iconPack: StateFlow<String?> = _iconPack.asStateFlow()

    /** Part of the icon cache key, so switching style or pack never shows stale icons. */
    fun cacheTag(): String = if (_style.value == IconStyle.ICON_PACK) "PACK:${_iconPack.value}" else _style.value.name

    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_STYLE, null)
        _style.value = runCatching { IconStyle.valueOf(saved ?: IconStyle.ORIGINAL.name) }.getOrDefault(IconStyle.ORIGINAL)
        _iconPack.value = prefs.getString(KEY_ICON_PACK, null)
        // The chosen pack was uninstalled: fall back to original icons
        if (_style.value == IconStyle.ICON_PACK &&
            (_iconPack.value == null || IconPackManager.installedPacks(context).none { it.packageName == _iconPack.value })
        ) {
            _style.value = IconStyle.ORIGINAL
        }
    }

    fun setStyle(context: Context, value: IconStyle) {
        if (_style.value == value) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_STYLE, value.name).apply()
        if (value != IconStyle.ICON_PACK) IconPackManager.release() // free the pack mapping right away
        InstalledAppsRepository.clearIconCache()
        _style.value = value
    }

    /** Selects an installed icon pack and switches to the Icon Pack style. */
    fun setIconPack(context: Context, packPackage: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_ICON_PACK, packPackage)
            .putString(KEY_STYLE, IconStyle.ICON_PACK.name)
            .apply()
        IconPackManager.release()
        InstalledAppsRepository.clearIconCache()
        _iconPack.value = packPackage
        _style.value = IconStyle.ICON_PACK
    }

    /**
     * Renders the icon for app [appKey] ("pkg" or "pkg/cls") in [style]. For ICON_PACK the pack's own icon
     * is used; apps the pack doesn't cover get the pack's background plate (if any) or stay original.
     * Call off the main thread.
     */
    fun renderApp(context: Context, appKey: String, drawable: Drawable, sizePx: Int, style: IconStyle, pack: String? = _iconPack.value): Bitmap {
        if (style != IconStyle.ICON_PACK || pack == null) return render(drawable, sizePx, style)
        IconPackManager.drawableFor(context, pack, appKey)?.let { return render(it, sizePx, IconStyle.ORIGINAL) }
        val plate = IconPackManager.fallbackPlate(context, pack) ?: return render(drawable, sizePx, IconStyle.ORIGINAL)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        plate.first.setBounds(0, 0, sizePx, sizePx)
        plate.first.draw(canvas)
        val inset = ((sizePx * (1f - plate.second)) / 2f).toInt()
        drawable.setBounds(inset, inset, sizePx - inset, sizePx - inset)
        drawable.draw(canvas)
        return bitmap
    }

    /** Apps with a clear brand colour first, so Obsidian and Mono previews visibly differ. */
    private val PREVIEW_CANDIDATES = listOf(
        "com.spotify.music", "com.google.android.apps.youtube.music", "com.whatsapp", "com.waze",
        "org.telegram.messenger", "com.google.android.youtube", "com.google.android.apps.maps", "com.android.chrome"
    )

    /**
     * Sample icons for the "Icon style" picker: the SAME apps in every style, picked so the Obsidian and
     * Mono renders actually look different (apps that come out identical in both are skipped).
     * Call off the main thread.
     */
    fun previewSet(context: Context, sizePx: Int, count: Int = 2): Map<IconStyle, List<Bitmap>> {
        val pm = context.packageManager
        // Icon Pack preview: the chosen pack, else the first installed one (null = no pack installed)
        val previewPack = _iconPack.value?.takeIf { sel -> IconPackManager.installedPacks(context).any { it.packageName == sel } }
            ?: IconPackManager.installedPacks(context).firstOrNull()?.packageName
        val installed = PREVIEW_CANDIDATES.filter { pkg -> runCatching { pm.getApplicationInfo(pkg, 0) }.isSuccess }
        val others = runCatching {
            pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.packageName }
                .filter { it != context.packageName }
                .distinct()
        }.getOrDefault(emptyList())

        val picked = mutableListOf<Map<IconStyle, Bitmap>>()
        val sameLooking = mutableListOf<Map<IconStyle, Bitmap>>()
        for (pkg in (installed + others).distinct().take(24)) {
            if (picked.size >= count) break
            val icon = runCatching { pm.getApplicationIcon(pkg) }.getOrNull() ?: continue
            val renders = runCatching {
                IconStyle.entries.associateWith { style -> renderApp(context, pkg, icon, sizePx, style, previewPack) }
            }.getOrNull() ?: continue
            if (looksDifferent(renders.getValue(IconStyle.OBSIDIAN), renders.getValue(IconStyle.MONO))) picked += renders
            else sameLooking += renders
        }
        val chosen = (picked + sameLooking).take(count)
        return IconStyle.entries.associateWith { style -> chosen.map { it.getValue(style) } }
    }

    /** Coarse colour comparison of two renders (enough to tell "coloured logo" from "silver logo"). */
    private fun looksDifferent(a: Bitmap, b: Bitmap): Boolean {
        val step = (a.width / 8).coerceAtLeast(1)
        var diff = 0L
        var x = step / 2
        while (x < a.width) {
            var y = step / 2
            while (y < a.height) {
                val ca = a.getPixel(x, y); val cb = b.getPixel(x, y)
                diff += kotlin.math.abs(android.graphics.Color.red(ca) - android.graphics.Color.red(cb)) +
                    kotlin.math.abs(android.graphics.Color.green(ca) - android.graphics.Color.green(cb)) +
                    kotlin.math.abs(android.graphics.Color.blue(ca) - android.graphics.Color.blue(cb))
                y += step
            }
            x += step
        }
        return diff > 900
    }

    /** Draws [drawable] as a [sizePx] square bitmap in the given style. */
    fun render(drawable: Drawable, sizePx: Int, style: IconStyle): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (style == IconStyle.ORIGINAL) {
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            return bitmap
        }

        val s = sizePx.toFloat()
        // Graphite tile
        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, s, TILE_TOP, TILE_BOTTOM, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(RectF(0f, 0f, s, s), s * CORNER_FRACTION, s * CORNER_FRACTION, tilePaint)

        val adaptive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) drawable as? AdaptiveIconDrawable else null
        val monochrome = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) adaptive?.monochrome else null

        val mono = style == IconStyle.MONO
        // Brand colour = dominant colour of the adaptive background layer (Spotify green, ...)
        val brand = adaptive?.background?.let { brandColorOf(it) }

        when {
            monochrome != null -> {
                val tint = if (mono || brand == null) LOGO_SILVER else brand
                drawAdaptiveLayer(canvas, monochrome.mutate(), sizePx, PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN))
            }
            adaptive?.foreground != null -> {
                val fg = adaptive.foreground
                val filter = when {
                    mono -> silverFilter()
                    // White/neutral logo on a coloured background: paint the logo in the brand colour
                    brand != null && isNeutralLight(fg) -> PorterDuffColorFilter(brand, PorterDuff.Mode.SRC_IN)
                    // Already colourful logo: keep it, slightly muted for night driving
                    else -> mutedColorFilter()
                }
                drawAdaptiveLayer(canvas, fg.mutate(), sizePx, filter)
            }
            else -> {
                // Legacy icon: keep it inside the tile with some breathing room
                val inset = (s * 0.17f).toInt()
                val d = drawable.mutate()
                d.colorFilter = if (mono) silverFilter() else mutedColorFilter()
                d.setBounds(inset, inset, sizePx - inset, sizePx - inset)
                d.draw(canvas)
                d.colorFilter = null
            }
        }
        return bitmap
    }

    /**
     * Adaptive layers are 108 units with a 72-unit visible viewport, so the layer is drawn at 1.5x the
     * tile size, offset by a quarter, to show exactly the part the app designed to be visible.
     */
    private fun drawAdaptiveLayer(canvas: Canvas, layer: Drawable, sizePx: Int, filter: android.graphics.ColorFilter) {
        val extra = (sizePx * 0.25f).toInt()
        layer.colorFilter = filter
        layer.setBounds(-extra, -extra, sizePx + extra, sizePx + extra)
        canvas.save()
        canvas.clipRect(0, 0, sizePx, sizePx)
        layer.draw(canvas)
        canvas.restore()
        layer.colorFilter = null
    }

    /**
     * Dominant colour of a background layer, adjusted to read well on the graphite tile:
     * null when the background is neutral (white / grey / black) — then the logo keeps its own colours.
     */
    private fun brandColorOf(layer: Drawable): Int? = runCatching {
        val n = 12
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        layer.mutate().setBounds(0, 0, n, n)
        layer.draw(Canvas(bmp))
        var r = 0L; var g = 0L; var b = 0L; var count = 0L
        for (x in 0 until n) for (y in 0 until n) {
            val c = bmp.getPixel(x, y)
            if (android.graphics.Color.alpha(c) < 128) continue
            r += android.graphics.Color.red(c); g += android.graphics.Color.green(c); b += android.graphics.Color.blue(c); count++
        }
        bmp.recycle()
        if (count == 0L) return@runCatching null
        val hsv = FloatArray(3)
        android.graphics.Color.RGBToHSV((r / count).toInt(), (g / count).toInt(), (b / count).toInt(), hsv)
        if (hsv[1] < 0.22f) return@runCatching null // neutral background: no brand colour to borrow
        // Keep the hue; make sure it is bright enough on a dark tile but not neon
        hsv[1] = hsv[1].coerceIn(0.45f, 0.85f)
        hsv[2] = hsv[2].coerceIn(0.72f, 0.92f)
        android.graphics.Color.HSVToColor(hsv)
    }.getOrNull()

    /** True when a foreground layer is a plain white / light-grey logo (low saturation, light). */
    private fun isNeutralLight(layer: Drawable): Boolean = runCatching {
        val n = 16
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        layer.mutate().setBounds(0, 0, n, n)
        layer.draw(Canvas(bmp))
        val hsv = FloatArray(3)
        var sat = 0f; var value = 0f; var count = 0
        for (x in 0 until n) for (y in 0 until n) {
            val c = bmp.getPixel(x, y)
            if (android.graphics.Color.alpha(c) < 128) continue
            android.graphics.Color.colorToHSV(c, hsv)
            sat += hsv[1]; value += hsv[2]; count++
        }
        bmp.recycle()
        count > 0 && sat / count < 0.15f && value / count > 0.7f
    }.getOrDefault(false)

    /** Brand colours kept, saturation and brightness slightly lowered so they don't glare at night. */
    private fun mutedColorFilter(): ColorMatrixColorFilter {
        val matrix = ColorMatrix().apply { setSaturation(0.85f) }
        matrix.postConcat(
            ColorMatrix(
                floatArrayOf(
                    0.92f, 0f, 0f, 0f, 0f,
                    0f, 0.92f, 0f, 0f, 0f,
                    0f, 0f, 0.92f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        return ColorMatrixColorFilter(matrix)
    }

    /** Greyscale, lifted towards RioSense silver so dark logos stay visible on the graphite tile. */
    private fun silverFilter(): ColorMatrixColorFilter {
        val matrix = ColorMatrix().apply { setSaturation(0f) }
        val lift = ColorMatrix(
            floatArrayOf(
                0.7f, 0f, 0f, 0f, 70f,
                0f, 0.7f, 0f, 0f, 75f,
                0f, 0f, 0.7f, 0f, 85f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.postConcat(lift)
        return ColorMatrixColorFilter(matrix)
    }
}
