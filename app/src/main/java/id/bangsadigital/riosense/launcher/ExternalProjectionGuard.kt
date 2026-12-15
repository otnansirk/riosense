package id.bangsadigital.riosense.launcher

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks when an external phone projection app (ZLink, CarLink, TLink, AutoKit, etc.)
 * or a Head Unit Reverse / 360° camera activity is active in the foreground so RioSense
 * pauses background mic holding (during projection) and hides WindowManager overlays.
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

    private val cameraKeywords = listOf(
        "backcar",
        "reverse",
        "camera360",
        "360cam",
        "360camera",
        "avm",
        "carcamera",
        "panoramic",
        "surroundview",
        "com.syu.av"
    )

    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private val _cameraActive = MutableStateFlow(false)
    val cameraActive: StateFlow<Boolean> = _cameraActive.asStateFlow()

    private val _suppressOverlays = MutableStateFlow(false)
    val suppressOverlays: StateFlow<Boolean> = _suppressOverlays.asStateFlow()

    fun isProjectionApp(packageNameOrKey: String?): Boolean {
        val lower = packageNameOrKey?.lowercase() ?: return false
        return projectionKeywords.any { lower.contains(it) }
    }

    fun isCameraOrReverseApp(packageNameOrKey: String?): Boolean {
        val lower = packageNameOrKey?.lowercase() ?: return false
        return cameraKeywords.any { lower.contains(it) }
    }

    private fun updateState(projection: Boolean, camera: Boolean) {
        _active.value = projection
        _cameraActive.value = camera
        _suppressOverlays.value = projection || camera
    }

    fun onAppLaunched(packageNameOrKey: String) {
        updateState(
            projection = isProjectionApp(packageNameOrKey),
            camera = isCameraOrReverseApp(packageNameOrKey)
        )
    }

    fun onRioSenseVisible() {
        updateState(projection = false, camera = false)
    }

    fun syncFromForeground(foregroundPkg: String?) {
        if (!foregroundPkg.isNullOrBlank()) {
            updateState(
                projection = isProjectionApp(foregroundPkg),
                camera = isCameraOrReverseApp(foregroundPkg)
            )
        }
    }
}
