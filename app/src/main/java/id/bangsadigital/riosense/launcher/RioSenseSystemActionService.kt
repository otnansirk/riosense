package id.bangsadigital.riosense.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * Zero-overhead AccessibilityService used strictly to trigger system-level navigation
 * actions (such as opening Android's native Recent Apps switcher from the Global Dock).
 *
 * Does not inspect windows, intercept keystrokes, or log screen content (`canRetrieveWindowContent="false"`).
 */
class RioSenseSystemActionService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) {
            instance = null
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instance: RioSenseSystemActionService? = null

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            val enabled = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
            }.getOrNull().orEmpty()
            return enabled.split(':').any { entry ->
                entry.startsWith(context.packageName) && entry.contains("RioSenseSystemActionService")
            }
        }

        fun openRecents(): Boolean {
            val svc = instance ?: return false
            return runCatching { svc.performGlobalAction(GLOBAL_ACTION_RECENTS) }.getOrDefault(false)
        }

        fun openAccessibilitySettings(context: Context) {
            val candidates = listOf(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            for (intent in candidates) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent) }.isSuccess) return
            }
        }
    }
}
