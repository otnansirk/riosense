package id.bangsadigital.riosense.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared state holder for Night Blackout / Screen Off mode across RioSense and background overlays.
 * Keeps music, GPS trip tracking, OBD telemetry, and wake-word detection running while darkening the screen.
 */
object ScreenBlackoutController {
    private val _isScreenOff = MutableStateFlow(false)
    val isScreenOff: StateFlow<Boolean> = _isScreenOff.asStateFlow()

    fun turnOff() {
        _isScreenOff.value = true
    }

    fun turnOn() {
        _isScreenOff.value = false
    }

    fun toggle() {
        _isScreenOff.value = !_isScreenOff.value
    }
}

/**
 * Full-screen pure-black WindowManager curtain (`#000000`) with minimum window brightness (`0.01f`).
 * A single tap anywhere wakes the screen back to normal immediately.
 */
class ScreenBlackoutOverlay(
    private val context: Context,
    private val windowManager: WindowManager
) {
    private var curtainView: View? = null

    @SuppressLint("ClickableViewAccessibility")
    fun attach() {
        if (curtainView != null || !Settings.canDrawOverlays(context)) return

        val view = View(context).apply {
            setBackgroundColor(Color.BLACK)
            isClickable = true
            isFocusable = false
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> true
                    MotionEvent.ACTION_UP -> {
                        ScreenBlackoutController.turnOn()
                        true
                    }
                    else -> true
                }
            }
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        @Suppress("DEPRECATION")
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
            PixelFormat.OPAQUE
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            screenBrightness = 0.01f
        }

        runCatching {
            windowManager.addView(view, lp)
            curtainView = view
        }
    }

    fun detach() {
        curtainView?.let { v ->
            runCatching { windowManager.removeViewImmediate(v) }
        }
        curtainView = null
    }
}
