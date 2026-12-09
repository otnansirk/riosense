package id.bangsadigital.riosense.launcher

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import id.bangsadigital.riosense.MainActivity
import id.bangsadigital.riosense.ui.components.IslandSignals
import id.bangsadigital.riosense.ui.theme.computeHeadUnitUiScale
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Lightweight system-wide AssistiveTouch-style Floating Microphone button hosted by
 * [GlobalDockOverlayService]. Appears across all RioSense pages and third-party apps
 * (Maps, Spotify, etc.) when [VoiceButtonStyle.FLOATING] and Overlay permission are active.
 */
class FloatingMicOverlay(
    private val context: Context,
    private val windowManager: WindowManager
) {
    private companion object {
        const val PREFS_NAME = "riosense_floating_mic"
        const val KEY_EDGE_LEFT = "edge_left"
        const val KEY_Y_FRACTION = "y_fraction"
        const val DEFAULT_Y_FRACTION = 0.58f
    }

    private val density = context.resources.displayMetrics.density * computeHeadUnitUiScale(context)
    private val buttonSizePx = (52f * density).roundToInt()
    private val edgeMarginPx = (12f * density).roundToInt()

    private var micView: FloatingMicCanvasView? = null
    private var params: WindowManager.LayoutParams? = null
    private var snapAnimator: ValueAnimator? = null
    private var isListening = false

    fun attach() {
        if (micView != null) return
        if (!Settings.canDrawOverlays(context)) return

        val (screenW, screenH) = screenSizePx()
        val maxX = (screenW - buttonSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val maxY = (screenH - buttonSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val onLeft = prefs.getBoolean(KEY_EDGE_LEFT, false)
        val yFraction = prefs.getFloat(KEY_Y_FRACTION, DEFAULT_Y_FRACTION).coerceIn(0f, 1f)

        val startX = if (onLeft) edgeMarginPx else maxX
        val startY = (edgeMarginPx + (maxY - edgeMarginPx) * yFraction).roundToInt().coerceIn(edgeMarginPx, maxY)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val lp = WindowManager.LayoutParams(
            buttonSizePx,
            buttonSizePx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX
            y = startY
        }

        val view = FloatingMicCanvasView(context).apply {
            listening = isListening
        }

        runCatching {
            windowManager.addView(view, lp)
            micView = view
            params = lp
        }
    }

    fun detach() {
        snapAnimator?.cancel()
        snapAnimator = null
        micView?.let { v -> runCatching { windowManager.removeViewImmediate(v) } }
        micView = null
        params = null
    }

    fun setListening(listening: Boolean) {
        if (isListening == listening) return
        isListening = listening
        micView?.let { v ->
            v.listening = listening
            v.invalidate()
        }
    }

    fun repositionForDisplay() {
        val v = micView ?: return
        val lp = params ?: return
        snapAnimator?.cancel()
        val (screenW, screenH) = screenSizePx()
        val maxX = (screenW - buttonSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val maxY = (screenH - buttonSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val onLeft = prefs.getBoolean(KEY_EDGE_LEFT, false)
        val yFraction = prefs.getFloat(KEY_Y_FRACTION, DEFAULT_Y_FRACTION).coerceIn(0f, 1f)
        lp.x = if (onLeft) edgeMarginPx else maxX
        lp.y = (edgeMarginPx + (maxY - edgeMarginPx) * yFraction).roundToInt().coerceIn(edgeMarginPx, maxY)
        runCatching { windowManager.updateViewLayout(v, lp) }
    }

    private fun screenSizePx(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val pt = android.graphics.Point()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealSize(pt)
        return pt.x to pt.y
    }

    private fun triggerMicTap() {
        val toggle = IslandSignals.onToggleVoice
        if (toggle != null) {
            toggle.invoke()
            return
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_START_VOICE, true)
        }
        runCatching { context.startActivity(intent) }
    }

    private inner class FloatingMicCanvasView(context: Context) : View(context) {
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
        private val dp = resources.displayMetrics.density * computeHeadUnitUiScale(context)

        private val outerRadius = 15f * dp
        private val innerInset = 7f * dp
        private val innerRadius = 11f * dp

        private val outerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val outerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * dp
        }
        private val innerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.7f * dp
        }
        private val micPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * dp
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        private val outerRect = RectF()
        private val innerRect = RectF()
        private val micCapRect = RectF()
        private val micArcRect = RectF()

        var listening = false
        private var dragging = false
        private var downRawX = 0f
        private var downRawY = 0f
        private var startX = 0
        private var startY = 0
        private var maxX = edgeMarginPx
        private var maxY = edgeMarginPx

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val borderHalf = 0.5f * dp
            outerRect.set(borderHalf, borderHalf, w - borderHalf, h - borderHalf)

            val (topBg, botBg) = when {
                listening -> 0xD91A2B45.toInt() to 0xD90E1828.toInt()
                dragging -> 0xD42C3648.toInt() to 0xC2181F2B.toInt()
                else -> 0xB8252D3D.toInt() to 0xA6141923.toInt()
            }
            outerFillPaint.shader = LinearGradient(0f, 0f, 0f, h, topBg, botBg, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(outerRect, outerRadius, outerRadius, outerFillPaint)

            val (topRim, botRim) = if (listening) {
                0xE03B82F6.toInt() to 0x733B82F6.toInt()
            } else {
                0x57FFFFFF.toInt() to 0x24FFFFFF.toInt()
            }
            outerBorderPaint.shader = LinearGradient(0f, 0f, 0f, h, topRim, botRim, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(outerRect, outerRadius, outerRadius, outerBorderPaint)

            // Frosted inner glass square
            innerRect.set(innerInset, innerInset, w - innerInset, h - innerInset)
            innerFillPaint.shader = LinearGradient(
                0f,
                innerRect.top,
                0f,
                innerRect.bottom,
                if (listening) 0x2EFFFFFF else 0x26FFFFFF,
                0x0DFFFFFF,
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(innerRect, innerRadius, innerRadius, innerFillPaint)

            innerBorderPaint.color = if (listening) 0x8C3B82F6.toInt() else 0x2EFFFFFF
            canvas.drawRoundRect(innerRect, innerRadius, innerRadius, innerBorderPaint)

            // Centered 21.dp vector microphone matching MicrophoneVectorIcon
            val iconSize = 21f * dp
            val ix = (w - iconSize) * 0.5f
            val iy = (h - iconSize) * 0.5f
            micPaint.color = if (listening) 0xFF3B82F6.toInt() else 0xF0F1F5F9.toInt()

            val capW = iconSize * 0.38f
            val capH = iconSize * 0.50f
            val capLeft = ix + (iconSize - capW) * 0.5f
            micCapRect.set(capLeft, iy + iconSize * 0.08f, capLeft + capW, iy + iconSize * 0.08f + capH)
            canvas.drawRoundRect(micCapRect, capW * 0.5f, capW * 0.5f, micPaint)

            val arcW = iconSize * 0.68f
            val arcH = iconSize * 0.44f
            val arcLeft = ix + (iconSize - arcW) * 0.5f
            val arcTop = iy + iconSize * 0.28f
            micArcRect.set(arcLeft, arcTop, arcLeft + arcW, arcTop + arcH)
            canvas.drawArc(micArcRect, 0f, 180f, false, micPaint)

            val cx = ix + iconSize * 0.5f
            val stemBottom = iy + iconSize * 0.90f
            canvas.drawLine(cx, iy + iconSize * 0.72f, cx, stemBottom, micPaint)
            canvas.drawLine(ix + iconSize * 0.30f, stemBottom, ix + iconSize * 0.70f, stemBottom, micPaint)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val lp = params ?: return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    val (screenW, screenH) = screenSizePx()
                    maxX = (screenW - buttonSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
                    maxY = (screenH - buttonSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    dragging = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        dragging = true
                        invalidate()
                    }
                    if (dragging) {
                        lp.x = (startX + dx).roundToInt().coerceIn(edgeMarginPx, maxX)
                        lp.y = (startY + dy).roundToInt().coerceIn(edgeMarginPx, maxY)
                        runCatching { windowManager.updateViewLayout(this, lp) }
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val wasDragging = dragging
                    dragging = false
                    invalidate()
                    if (wasDragging) {
                        val midX = (edgeMarginPx + maxX) * 0.5f
                        val snapLeft = lp.x < midX
                        val targetX = if (snapLeft) edgeMarginPx else maxX
                        val yRange = (maxY - edgeMarginPx).coerceAtLeast(1)
                        val yFraction = ((lp.y - edgeMarginPx).toFloat() / yRange).coerceIn(0f, 1f)
                        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                            .edit()
                            .putBoolean(KEY_EDGE_LEFT, snapLeft)
                            .putFloat(KEY_Y_FRACTION, yFraction)
                            .apply()

                        snapAnimator = ValueAnimator.ofInt(lp.x, targetX).apply {
                            duration = 220L
                            interpolator = DecelerateInterpolator()
                            addUpdateListener { anim ->
                                val v = micView ?: return@addUpdateListener
                                lp.x = anim.animatedValue as Int
                                runCatching { windowManager.updateViewLayout(v, lp) }
                            }
                            start()
                        }
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        triggerMicTap()
                    }
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }
}
