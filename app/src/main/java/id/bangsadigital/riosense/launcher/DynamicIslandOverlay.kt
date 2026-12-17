package id.bangsadigital.riosense.launcher

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import id.bangsadigital.riosense.MainActivity
import id.bangsadigital.riosense.model.LAUNCHER_PAGE_HOME
import id.bangsadigital.riosense.ui.components.DynamicIsland
import id.bangsadigital.riosense.ui.components.IslandSignals
import id.bangsadigital.riosense.ui.i18n.LocalAppLanguage
import id.bangsadigital.riosense.ui.theme.RioSenseObsidianTheme
import id.bangsadigital.riosense.ui.theme.rememberHeadUnitScaledDensity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether a RioSense screen is visible; the global island hides then (RioSense shows its own). */
object RioSenseVisibility {
    private val _isVisible = MutableStateFlow(false)
    val isVisible: StateFlow<Boolean> = _isVisible.asStateFlow()
    fun set(visible: Boolean) {
        _isVisible.value = visible
    }
}

/** Temporarily hides the Global Dock while full-screen modals (Find Destination, Spotlight) or the IME keyboard are open inside RioSense. */
object RioSenseDockOverlayGuard {
    private val _isSuppressed = MutableStateFlow(false)
    val isSuppressed: StateFlow<Boolean> = _isSuppressed.asStateFlow()
    fun setSuppressed(suppressed: Boolean) {
        _isSuppressed.value = suppressed
    }
}

/**
 * Global "Dynamic Island" (vehicle alerts + music) drawn above other apps (Maps, Spotify, ...).
 * Hosted by [GlobalDockOverlayService]; reuses the same [DynamicIsland] composable as the in-app one.
 * The window wraps its content, so when no music is playing it collapses to nothing and never blocks touches.
 */
class DynamicIslandOverlay(
    private val context: Context,
    private val windowManager: WindowManager
) {
    private var view: ComposeView? = null
    private var owner: OverlayLifecycleOwner? = null
    private var params: WindowManager.LayoutParams? = null

    fun attach(topOffsetPx: Int) {
        if (view != null) {
            updateTopOffset(topOffsetPx)
            return
        }
        if (!Settings.canDrawOverlays(context)) return

        val lifecycleOwner = OverlayLifecycleOwner().also { it.start() }
        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val rioSenseVisible by RioSenseVisibility.isVisible.collectAsState()
                val suppressOverlays by ExternalProjectionGuard.suppressOverlays.collectAsState()
                val language by IslandSignals.language.collectAsState()
                val scaledDensity = rememberHeadUnitScaledDensity()
                CompositionLocalProvider(
                    LocalDensity provides scaledDensity,
                    LocalAppLanguage provides language
                ) {
                    RioSenseObsidianTheme {
                        // Padding gives the island shadow room inside the window
                        DynamicIsland(
                            enabled = !rioSenseVisible && !suppressOverlays,
                            reserveExpandedSpace = true,
                            showServiceReminders = false, // not urgent: never on top of Maps / Spotify
                            onOpenRioSense = { openRioSenseHome() },
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 20.dp)
                        )
                    }
                }
            }
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = topOffsetPx
        }
        runCatching {
            windowManager.addView(composeView, lp)
            view = composeView
            owner = lifecycleOwner
            params = lp
        }.onFailure { lifecycleOwner.stop() }
    }

    private fun updateTopOffset(topOffsetPx: Int) {
        val v = view ?: return
        val lp = params ?: return
        if (lp.y == topOffsetPx) return
        lp.y = topOffsetPx
        runCatching { windowManager.updateViewLayout(v, lp) }
    }

    private fun openRioSenseHome() {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_LAUNCHER_PAGE, LAUNCHER_PAGE_HOME)
        }
        runCatching { context.startActivity(intent) }
    }

    fun detach() {
        view?.let { v -> runCatching { windowManager.removeViewImmediate(v) } }
        owner?.stop()
        view = null
        owner = null
        params = null
    }
}

/** Minimal lifecycle + saved-state owner so a ComposeView can live inside a Service window. */
private class OverlayLifecycleOwner : SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    fun start() {
        savedStateController.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun stop() {
        if (registry.currentState == Lifecycle.State.DESTROYED) return
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    }
}
