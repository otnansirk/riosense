package id.bangsadigital.riosense.launcher

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks when an external phone projection app (ZLink, CarLink, TLink, AutoKit, etc.) is active
 * so RioSense immediately pauses background mic holding and detaches WindowManager overlays.
 */
object ExternalProjectionGuard {
    private val projectionKeywords = listOf(
        "zlink",
        "tlink",
        "carlink",
        "carplay",
        "carbit",
        "autokit",
        "phonemirror",
        "easyconn",
        "gearhead",
        "speedplay",
        "phonelink",
        "carletter",
        "gb.xxy.hr",
        "slink",
        "klink",
        "mirrorlink"
    )

    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    fun isProjectionApp(packageNameOrKey: String?): Boolean {
        val lower = packageNameOrKey?.lowercase() ?: return false
        return projectionKeywords.any { lower.contains(it) }
    }

    fun onAppLaunched(packageNameOrKey: String) {
        _active.value = isProjectionApp(packageNameOrKey)
    }

    fun onRioSenseVisible() {
        _active.value = false
    }

    fun syncFromForeground(foregroundPkg: String?) {
        if (!foregroundPkg.isNullOrBlank()) {
            _active.value = isProjectionApp(foregroundPkg)
        }
    }
}
