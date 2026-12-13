package id.bangsadigital.riosense.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserManager
import id.bangsadigital.riosense.MainActivity
import id.bangsadigital.riosense.data.RioSensePreferences
import id.bangsadigital.riosense.launcher.GlobalDockOverlayService

/**
 * BroadcastReceiver that automatically launches RioSense on boot (Auto-Up)
 * when the Android Head Unit powers on with ACC/Ignition.
 */
class BootUpReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON" ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            runCatching {
                val launchIntent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                context.startActivity(launchIntent)
            }
            if (isUserUnlocked(context)) {
                runCatching {
                    val settings = RioSensePreferences(context).loadLauncherSettings()
                    GlobalDockOverlayService.sync(context, settings)
                }
            }
        }
    }

    private fun isUserUnlocked(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return true
        return context.getSystemService(UserManager::class.java)?.isUserUnlocked != false
    }
}
