package id.bangsadigital.riosense.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserManager
import id.bangsadigital.riosense.data.RioSensePreferences
import id.bangsadigital.riosense.launcher.GlobalDockOverlayService

/**
 * BroadcastReceiver that syncs RioSense's Global Dock overlay after the Android Head Unit
 * finishes booting or updating, without racing factory launcher/MCU initialization.
 */
class BootUpReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON" ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            if (isUserUnlocked(context)) {
                runCatching {
                    val settings = RioSensePreferences(context).loadLauncherSettings()
                    GlobalDockOverlayService.sync(context, settings)
                }
                // An app update is not a power-on: don't jump to home or start music.
                if (action != Intent.ACTION_MY_PACKAGE_REPLACED) {
                    val pending = goAsync()
                    StartupAutomation.onPowerOn(context, action) { pending.finish() }
                }
            }
        } else if (action in ACC_ON_ACTIONS && isUserUnlocked(context)) {
            // Vendor "ignition on" after the HU slept (no reboot): same as a boot.
            val pending = goAsync()
            StartupAutomation.onPowerOn(context, action) { pending.finish() }
        }
    }

    private companion object {
        val ACC_ON_ACTIONS = setOf(
            "com.xyauto.broadcast.ACC_ON",
            "com.ts.main.ACC_ON",
            "com.autochips.acc.on",
            "com.fyt.acc.on"
        )
    }

    private fun isUserUnlocked(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return true
        return context.getSystemService(UserManager::class.java)?.isUserUnlocked != false
    }
}
